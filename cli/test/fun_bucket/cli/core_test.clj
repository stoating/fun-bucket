(ns fun-bucket.cli.core-test
  (:require [babashka.fs :as fs]
            [bucket :as b]
            [bucket.log.secret]
            [cheshire.core]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.http.core]
            [fun-bucket.-base.wait.core]
            [fun-bucket.cli.core :as cli]
            [fun-bucket.cli.impl.commands :as commands]
            [fun-bucket.cli.impl.needs :as needs]
            [fun-bucket.cli.impl.output :as output]
            [fun-bucket.helpers.fake-digitalocean :as fake-do]
            [fun-bucket.helpers.fake-github :as fake]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.secret-store :as store]
            [fun-bucket.helpers.test-repos :as repos]
            [fun-bucket.helpers.test-sshd :as sshd]))

(def lazy-command
  {:cmds ["lazy" "shout"]
   :fn 'fun-bucket.cli.lazy-tool/shout
   :doc "Shout a word"
   :args->opts [:word]
   :spec {:word {:desc "The word"}}
   :needs {:env ["LAZY_TOOL_TOKEN"]}})

(defn- error-messages [bucket]
  (mapv :message (:errors bucket)))

(deftest tools-load-lazily
  (testing "a need is missing: the tool's namespace is never loaded"
    (with-redefs [needs/environment (constantly nil)]
      (let [[result] (cli/run [lazy-command] ["lazy" "shout" "hi"])]
        (is (= ["LAZY_TOOL_TOKEN is not set"] (error-messages result)))
        (is (nil? (find-ns 'fun-bucket.cli.lazy-tool))))))
  (testing "the needs are met: it is loaded and called"
    (with-redefs [needs/environment (constantly "token")]
      (let [[result] (cli/run [lazy-command] ["lazy" "shout" "hi"])]
        (is (= "HI" (:value result)))
        (is (some? (find-ns 'fun-bucket.cli.lazy-tool)))))))

(defn- fb
  "Run fb with `args`, as a bucket. Its needs see every environment
   variable as set."
  [args]
  (with-redefs [needs/environment (constantly "token")]
    (first (cli/run (commands/commands) args))))

(defn- run-shown
  "Run `args` with `commands` (default fb's): the bucket, and its log
   entries as fb prints them, through spill's :log-fn."
  ([args] (run-shown (commands/commands) args))
  ([commands args]
   (let [[bucket output] (with-redefs [needs/environment (constantly "token")]
                           (cli/run commands args))]
     [bucket ((:log-fn (output/spill-options output)) (:logs bucket))])))

(defn- shown
  "The log entries of running `args` as fb prints them."
  ([args] (second (run-shown args)))
  ([commands args] (second (run-shown commands args))))

(deftest git-from-the-command-line
  (repos/with-remote {"README.md" "hello\n"}
    (fn [dir remote]
      (dirs/write-files! dir {"README.md" "hello again\n" "new.txt" "new\n"})
      (is (not (b/failed? (fb ["git" "config" "user.name" "Ann" "--dir" dir]))))
      (is (= "Ann" (:value (fb ["git" "config" "user.name" "--dir" dir]))))
      (is (not (b/failed? (fb ["git" "add" "-A" "--dir" dir]))))
      (is (= ["M\tREADME.md" "A\tnew.txt"] (:value (fb ["git" "diff" "--staged" "--name-status" "--dir" dir]))))
      (is (not (b/failed? (fb ["git" "commit" "-m" "Sync" "-m" "details" "--dir" dir]))))
      (is (not (b/failed? (fb ["git" "push" "origin" "main" "--dir" dir]))))
      (is (= "Sync\n\ndetails" (str/trim (repos/sh! remote "log" "-1" "--format=%B" "main")))))))

(deftest git-needs-git
  (with-redefs [fs/which (constantly nil)]
    (is (= ["git is not installed (not found on PATH)"]
           (error-messages (fb ["git" "diff"]))))))

(deftest spilled-output
  (repos/with-repo {"README.md" "hello\n"}
    (fn [dir]
      (dirs/write-files! dir {"README.md" "changed\n"})
      (let [[result output] (cli/run (commands/commands) ["git" "diff" "--stat" "--dir" dir])
            printed (with-out-str (output/spill! result output))]
        (testing "the command run, then git's output as the value"
          (is (str/includes? printed "INFO    :$ git diff --stat"))
          (is (str/includes? printed "=== Bucket Value ===\n[\" README.md | 2 +-\"")))))))

(deftest github-issue-from-the-command-line
  (let [github (atom (fake/repository "o/r"))]
    (fake/with-github github
      (fn []
        (let [result (fb ["github" "issue" "create" "-R" "o/r" "-t" "Broken" "-b" "Details" "-l" "bug" "-l" "docs"])]
          (is (= 1 (:number (:value result))))
          (is (= {:title "Broken" :body "Details" :labels ["bug" "docs"]}
                 (-> @github :issues first (select-keys [:title :body :labels])))))))))

(deftest tracing-git
  (repos/with-repo {"README.md" "hello\n"}
    (fn [dir]
      (dirs/write-files! dir {"README.md" "changed\n"})
      (let [[traced entries] (run-shown ["git" "add" "README.md" "--dir" dir "--trace"])
            messages (map :value entries)]
        (testing "a traced run does what an untraced one does"
          (is (not (b/failed? traced)))
          (is (= ["README.md"] (:value (fb ["git" "diff" "--staged" "--name-only" "--dir" dir])))))
        (testing "arrows in and out, arguments and returns, nested"
          (is (= "--> fun-bucket.git.core/add" (first messages)))
          (is (some (fn [entry] (and (= "--> fun-bucket.git.impl.changes/add" (:value entry))
                                     (pos? (:depth entry))))
                    entries))
          (is (some (fn [entry] (and (= "--> fun-bucket.-base.program.core/run" (:value entry))
                                     (pos? (:depth entry))))
                    entries))
          (is (some (fn [entry] (and (str/starts-with? (:value entry) "args: [[\"git\" \"add\"")
                                     (pos? (:depth entry))))
                    entries))
          (is (some (fn [message] (str/starts-with? message "returning: ")) messages))
          (is (some #{"<-- fun-bucket.git.core/add"} messages)))
        (testing "the command's own logs, inside the call that wrote them"
          (is (some (fn [entry] (and (= "$ git add -- README.md" (:value entry))
                                     (pos? (:depth entry))))
                    entries))
          (is (= "<-- fun-bucket.git.core/add" (last messages))))))))

(deftest tracing-keeps-the-token-hidden
  (let [github (atom (fake/repository "o/r"))]
    (fake/with-github github
      (fn []
        (let [[created output] (cli/run (commands/commands) ["github" "issue" "create" "-R" "o/r" "-t" "x" "--trace"])
              printed (with-out-str (output/spill! created output)
                                    (output/spill! created (assoc output :stdout-format :json-lines)))]
          (is (= 1 (:number (:value created))))
          (is (= "test-token" (-> @github :requests first :token)))
          (is (str/includes? printed "--> fun-bucket.-base.http.core/send-request"))
          (is (str/includes? printed "<redacted>"))
          (is (not (str/includes? printed "test-token")))
          (is (not (str/includes? (pr-str created) "test-token"))))))))

(deftest tracing-keeps-the-oidc-token-hidden
  (let [claims (cheshire.core/generate-string
                {:job_workflow_ref "o/flows/.github/workflows/checks.yml@refs/heads/main"
                 :job_workflow_sha "e98ae39fb75912600d53c9a20179ed5232ba6eef"})
        token (str "eyJhbGciOiJSUzI1NiJ9."
                   (.encodeToString (.withoutPadding (java.util.Base64/getUrlEncoder)) (.getBytes claims "UTF-8"))
                   ".c2lnbmF0dXJl")]
    (fake/answering {"ACTIONS_ID_TOKEN_REQUEST_URL" "https://token.example/"
                     "ACTIONS_ID_TOKEN_REQUEST_TOKEN" "request-t0ken"}
                    (fn [request]
                      {:status 200
                       :body (cond-> (cheshire.core/generate-string {:value token})
                               (:secret-answer request) bucket.log.secret/mark)})
                    (fn []
                      (let [[found output] (cli/run (commands/commands) ["github" "workflow-commit" "--trace" "all"])
                            printed (with-out-str (output/spill! found output)
                                                  (output/spill! found (assoc output :stdout-format :json-lines)))]
                        (is (= "e98ae39fb75912600d53c9a20179ed5232ba6eef" (:sha (:value found))))
                        (is (str/includes? printed "--> fun-bucket.-base.http.core/send-request"))
                        (doseq [hidden ["request-t0ken" token "eyJ" "c2lnbmF0dXJl"]]
                          (is (not (str/includes? printed hidden)) hidden)
                          (is (not (str/includes? (pr-str found) hidden)) hidden)))))))

(deftest no-trace-by-default
  (repos/with-repo {}
    (fn [dir]
      (is (= ["$ git config user.name Ann"]
             (map :value (shown ["git" "config" "user.name" "Ann" "--dir" dir])))))))

(def viewed-command
  {:cmds ["viewed" "count"]
   :fn 'fun-bucket.cli.viewed-tool/count-words
   :doc "Count words"
   :args->opts [:text]
   :spec {:text {:desc "The text"}}})

(defn- returning-lines [args]
  (->> (shown [viewed-command] (into ["viewed" "count"] args))
       (map :value)
       (filter (fn [message] (str/starts-with? message "returning: ")))))

(deftest trace-return-views
  (let [lines (returning-lines ["a b" "--trace"])]
    (testing "a function's view of the value is what its returning: line shows"
      (is (some #{"returning: [\"A\" \"B\"]"} lines)))
    (testing "a view that throws says so, the run goes on"
      (is (some #{"returning: <could not be logged: ExceptionInfo>"} lines)))
    (testing "functions without one show their return: the value of the bucket they return"
      (is (some #{"returning: 3"} lines)))))

(deftest trace-lines
  (let [long-text (str/join " " (repeat 12 "a-longer-word"))]
    (testing "by default steps cuts a return to 4 lines"
      (is (some (fn [line] (str/includes? line "...+")) (returning-lines [long-text "--trace"]))))
    (testing "all cuts none"
      (is (not-any? (fn [line] (str/includes? line "...+")) (returning-lines [long-text "--trace" "--trace-lines" "all"]))))))

(deftest tracing-levels
  (repos/with-repo {}
    (fn [dir]
      (let [messages (fn [level-args]
                       (->> (shown (into ["git" "config" "user.name" "Ann" "--dir" dir] level-args))
                            (map :value)))
            steps (messages ["--trace"])
            calls (messages ["--trace" "calls"])
            all (messages ["--trace" "all"])]
        (testing "steps: the public calls, args and returns, no helpers"
          (is (some #{"--> fun-bucket.-base.program.core/run"} steps))
          (is (not-any? #{"--> fun-bucket.-base.program.core/flag"} steps))
          (is (some (fn [message] (str/starts-with? message "args: ")) steps))
          (is (some (fn [message] (str/starts-with? message "returning: ")) steps)))
        (testing "steps: a result only handed up is a note"
          (is (some #{"returning: (passing previous result)"} steps)))
        (testing "calls: the same calls, no args or returns"
          (is (= (filter (fn [message] (str/starts-with? message "-->")) steps)
                 (filter (fn [message] (str/starts-with? message "-->")) calls)))
          (is (not-any? (fn [message] (str/starts-with? message "returning: ")) calls))
          (is (not-any? (fn [message] (str/starts-with? message "args: ")) calls)))
        (testing "all: the helpers too"
          (is (some #{"--> fun-bucket.-base.program.core/flag"} all))
          (is (some #{"--> fun-bucket.-base.program.core/finished"} all)))
        (testing "each has the command's own log, and ends leaving the command"
          (is (every? (fn [messages] (some #{"$ git config user.name Ann"} messages)) [steps calls all]))
          (is (= "<-- fun-bucket.git.core/config" (last steps) (last calls) (last all))))))))

(deftest every-format
  (repos/with-repo {}
    (fn [dir]
      (repos/sh! dir "config" "user.name" "Ann")
      (doseq [[format expected] [[:text "INFO    :$ git config --get user.name"]
                                 [:json-lines "\"message\":\"$ git config --get user.name\""]
                                 [:ecs "\"ecs.version\""]
                                 [:otel "\"resourceLogs\""]]]
        (let [[result output] (cli/run (commands/commands) ["git" "config" "user.name" "--dir" dir "--stdout-format" (name format)])]
          (is (str/includes? (with-out-str (output/spill! result output)) expected) (name format)))))))

(deftest spans
  (repos/with-repo {}
    (fn [dir]
      (let [[result output] (cli/run (commands/commands) ["git" "config" "--list" "--dir" dir
                                                     "--stdout" "traces"])
            printed (with-out-str (output/spill! result output))]
        (testing "traces in --stdout turns tracing on and prints OTLP spans"
          (is (str/includes? printed "\"resourceSpans\""))
          (is (str/includes? printed "fun-bucket.git.impl.settings/config")))))))

(deftest files
  (repos/with-repo {}
    (fn [dir]
      (dirs/with-dir {}
        (fn [out-dir]
          (let [[result output] (cli/run (commands/commands) ["git" "config" "--list" "--dir" dir
                                                         "--stdout" "none" "--file" "logs,errors,value"
                                                         "--file-format" "otel" "--out-dir" out-dir
                                                         "--out-name" "run" "--no-timestamp"])]
            (with-out-str (output/spill! result output))
            (is (= #{"run-logs.jsonl" "run-value.edn"}
                   (set (map (fn [file] (.getName file))
                             (filter (fn [file] (.isFile file)) (file-seq (io/file out-dir)))))))))))))

(deftest secret-check
  (store/with-git-credentials ["https://ann:gh-s3cret@github.com"]
    (fn []
      (let [[found output] (cli/run (commands/commands) ["secret" "check" "git-credential:github.com"])
            [traced traced-output] (cli/run (commands/commands) ["secret" "check" "git-credential:github.com" "--trace"])
            printed (with-out-str (output/spill! found output)
                                  (output/spill! traced traced-output)
                                  (output/spill! traced (assoc traced-output :stdout-format :json-lines)))]
        (testing "found, without showing it"
          (is (= {:found true :length 9} (:value found))))
        (testing "traced: the calls show, the secret never does"
          (is (str/includes? printed "--> fun-bucket.-base.secret.impl.sources/from-git-credential"))
          (is (str/includes? printed "<redacted>"))
          (is (not (str/includes? printed "gh-s3cret")))))
      (is (= 1 (count (:errors (fb ["secret" "check" "git-credential:example.com"]))))))))

(deftest a-real-environment-variable-never-shows
  (let [home (System/getenv "HOME")
        [traced output] (cli/run (commands/commands) ["secret" "check" "env:HOME" "--trace"])
        printed (with-out-str (output/spill! traced output))]
    (is (= (count home) (:length (:value traced))))
    (is (not (str/includes? printed home)))))

(deftest credential-source-on-the-command-line
  (let [github (atom (fake/repository "o/r"))]
    (fake/with-github github
      (fn []
        (store/with-git-credentials ["https://ann:from-store@github.com"]
          (fn []
            (is (= 1 (:number (:value (fb ["github" "issue" "create" "-R" "o/r" "-t" "x"
                                           "--credential-source" "git-credential:github.com"])))))
            (is (= "from-store" (-> @github :requests last :token)))
            (testing "traced, the source is shown and the token is not"
              (let [[traced output] (cli/run (commands/commands) ["github" "issue" "create" "-R" "o/r" "-t" "y" "--trace"
                                                             "--credential-source" "git-credential:github.com"])
                    printed (with-out-str (output/spill! traced output))]
                (is (str/includes? printed ":credential-source \"git-credential:github.com\""))
                (is (not (str/includes? printed "from-store")))))))))))

(deftest ssh-from-the-command-line
  (sshd/with-sshd
    (fn [{:keys [port host-key identity]}]
      (let [reach ["ssh" "run" "127.0.0.1" "-p" (str port) "-i" identity "--host-key" host-key]
            ran (fb (into reach ["--" "echo" "hi" "-n"]))
            [traced output] (cli/run (commands/commands) (into reach ["--trace" "all" "--" "echo" "traced"]))
            printed (with-out-str (output/spill! traced output))]
        (is (= ["hi -n"] (:value ran)) (pr-str (:errors ran)))
        (is (= ["traced"] (:value traced)))
        (is (str/includes? printed "fun-bucket.-base.ssh.core/ssh-options"))))))

(deftest digitalocean-from-the-command-line
  (let [cloud (atom (fake-do/account {}))]
    (fake-do/with-digitalocean cloud
      (fn []
        (let [created (fb ["digitalocean" "droplet" "create" "fra1-02" "--region" "fra1" "--size" "s-1vcpu-2gb"
                           "--image" "ubuntu-24-04-x64" "--ssh-keys" "500" "--tags" "nixos"])
              [listed output] (cli/run (commands/commands) ["digitalocean" "droplet" "list" "--tag" "nixos" "--trace"])
              printed (with-out-str (output/spill! listed output))]
          (is (= "fra1-02" (:name (:value created))) (pr-str (:errors created)))
          (is (= [500] (-> @cloud :requests first :body :ssh_keys)))
          (is (= ["fra1-02"] (map :name (:value listed))))
          (is (str/includes? printed "fun-bucket.digitalocean.impl.client/request"))
          (is (not (str/includes? printed fake-do/token))))))))

(deftest retry-from-the-command-line
  (testing "--retry tries again while it fails; every try is logged"
    (let [answers (atom [{:status 502 :body ""} {:status 502 :body ""} {:status 200 :body "ok"}])]
      (with-redefs [fun-bucket.-base.http.core/send-request (fn [_] (let [a (first @answers)] (swap! answers rest) a))
                    fun-bucket.-base.wait.core/pause! (fn [_] nil)]
        (let [result (fb ["http" "check" "https://x/" "--retry" "3" "--retry-interval-ms" "0"])]
          (is (= 200 (:status (:value result))) (pr-str (:errors result)))
          (is (= ["GET https://x/ -> 502" "try 1 of 4 failed (GET https://x/ -> 502: expected 2xx); trying again"
                  "GET https://x/ -> 502" "try 2 of 4 failed (GET https://x/ -> 502: expected 2xx); trying again"
                  "GET https://x/ -> 200"]
                 (mapv :value (:logs result))))))))
  (testing "a command that must run once refuses --retry, before it runs"
    (let [cloud (atom (fake-do/account {}))]
      (fake-do/with-digitalocean cloud
        (fn []
          (let [result (fb ["digitalocean" "droplet" "create" "x" "--region" "fra1" "--size" "s" "--image" "i"
                            "--retry" "2"])]
            (is (= ["fb digitalocean droplet create: --retry refused: fun-bucket.digitalocean.core/droplet-create runs once: retrying it could do it twice"]
                   (error-messages result)))
            (is (empty? (:requests @cloud))))
          (testing "an api GET may be retried, a POST not"
            (is (not (b/failed? (fb ["digitalocean" "api" "/v2/account" "--retry" "1"]))))
            (is (b/failed? (fb ["digitalocean" "api" "/v2/droplets" "--method" "POST" "--retry" "1"]))))))))
  (testing "without --retry, once"
    (let [calls (atom 0)]
      (with-redefs [fun-bucket.-base.http.core/send-request (fn [_] (swap! calls inc) {:status 502 :body ""})]
        (fb ["http" "check" "https://x/"])
        (is (= 1 @calls))))))

(deftest secret-sources
  (let [result (fb ["secret" "sources"])]
    (is (not (b/failed? result)))
    (is (= "secret-tool" (-> result :value :keyring :program)))))
