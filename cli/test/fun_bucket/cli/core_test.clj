(ns fun-bucket.cli.core-test
  (:require [babashka.fs :as fs]
            [bucket :as b]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.core :as cli]
            [fun-bucket.helpers.fake-github :as fake]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.secret-store :as store]
            [fun-bucket.helpers.test-repos :as repos]))

(def lazy-command
  {:cmds ["lazy" "shout"]
   :fn 'fun-bucket.cli.lazy-tool/shout
   :doc "Shout a word"
   :args->opts [:word]
   :spec {:word {:desc "The word"}}
   :needs {:env ["LAZY_TOOL_TOKEN"]}})

(defn- error-messages [bucket]
  (mapv :message (:errors bucket)))

(deftest commands
  (testing "the groups, in the order of commands.edn, each word in front"
    (is (= [["git" "add"] ["git" "diff"] ["git" "config"] ["git" "commit"] ["git" "push"]
            ["github" "api"] ["github" "issue" "create"] ["secret" "check"] ["secret" "sources"]]
           (map :cmds (cli/commands)))))
  (testing "every row names a function, its words and a doc"
    (doseq [command (cli/commands)]
      (is (symbol? (:fn command)))
      (is (every? string? (:cmds command)))
      (is (string? (:doc command)))))
  (testing "no two commands share their words"
    (is (apply distinct? (map :cmds (cli/commands))))))

(deftest group-commands
  (is (= ["git" "add"]
         (->> (@#'cli/group-commands {:word "git" :commands "fun_bucket/cli/commands/git.edn"})
              first
              :cmds))))

(deftest read-resource
  (is (vector? (@#'cli/read-resource cli/commands-index)))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"fb: fun_bucket/cli/commands/missing.edn is not on the classpath"
                        (@#'cli/read-resource "fun_bucket/cli/commands/missing.edn"))))

(deftest find-command
  (let [commands [{:cmds ["git"]} {:cmds ["git" "add"]} {:cmds ["github" "api"]}]]
    (is (= ["git" "add"] (:cmds (cli/find-command commands ["git" "add" "x"]))))
    (is (= ["git"] (:cmds (cli/find-command commands ["git" "diff"]))))
    (is (nil? (cli/find-command commands ["gti" "add"])))))

(deftest leading-words
  (is (= ["git"] (@#'cli/leading-words ["git" "--file" "logs"]))))

(deftest help
  (let [commands (cli/commands)]
    (testing "fb alone, or --help: every command, exit 0"
      (is (= 0 (:exit (cli/help commands []))))
      (is (str/includes? (:text (cli/help commands ["--help"])) "git commit")))
    (testing "an unknown command: the commands under the words that matched, exit 1"
      (let [{:keys [text exit]} (cli/help commands ["git" "status"])]
        (is (= 1 exit))
        (is (str/includes? text "git add"))
        (is (not (str/includes? text "github api")))))
    (testing "a command's help"
      (let [{:keys [text exit]} (cli/help commands ["git" "commit" "--help"])]
        (is (= 0 exit))
        (is (str/starts-with? text "fb git commit: Record the staged changes: git commit"))
        (is (str/includes? text "-m, --message"))))
    (testing "a command to run: no help"
      (is (nil? (cli/help commands ["git" "add" "src"]))))))

(deftest parse
  (let [commands (cli/commands)
        command-of (fn [words] (cli/find-command commands words))]
    (testing "words after the command, aliases, repeated options"
      (is (= ["a" "b"] (:paths (:value (cli/parse (command-of ["git" "add"]) ["a" "b"])))))
      (is (true? (:all (:value (cli/parse (command-of ["git" "add"]) ["-A"])))))
      (is (= ["one" "two"] (:message (:value (cli/parse (command-of ["git" "commit"]) ["-m" "one" "-m" "two"])))))
      (is (= {:key "repo" :value "o/r"}
             (select-keys (:value (cli/parse (command-of ["git" "config"]) ["repo" "o/r"])) [:key :value])))
      (is (= {:remote "origin" :branch "main"}
             (select-keys (:value (cli/parse (command-of ["git" "push"]) ["origin" "main"])) [:remote :branch]))))
    (testing "fb's own options, with their defaults"
      (is (= {:file [:logs :errors] :stack-frames 5}
             (select-keys (:value (cli/parse (command-of ["git" "push"]) ["--file" "logs,errors"])) [:file :stack-frames]))))
    (testing "unknown options fail the bucket"
      (let [result (cli/parse (command-of ["git" "push"]) ["--forse"])]
        (is (b/failed? result))
        (is (str/starts-with? (first (error-messages result)) "fb git push: "))))))

(deftest args->opts
  (is (= [:paths :paths] (take 2 (@#'cli/args->opts {:args->opts {:rest :paths}}))))
  (is (= [:key :value] (@#'cli/args->opts {:args->opts [:key :value]}))))

(deftest tool-options
  (is (= {:dir "." :all true}
         (@#'cli/tool-options {:dir "." :all true :stdout [:logs] :stdout-format :text :paths nil}))))

(deftest check-needs
  (with-redefs [cli/environment (fn [name] (get {"SET" "x"} name))]
    (testing "everything there"
      (is (not (b/failed? (cli/check-needs {:env ["SET"] :programs ["bb"]})))))
    (testing "one error for each thing missing"
      (is (= ["UNSET is not set"
              "no-such-program-here is not installed (not found on PATH)"]
             (error-messages (cli/check-needs {:env ["SET" "UNSET"]
                                               :programs ["no-such-program-here"]})))))))

(deftest libraries-are-added-when-the-command-runs
  (dirs/with-dir {"src/added_later/core.clj" "(ns added-later.core) (defn answer [] 42)"
                  "deps.edn" "{:paths [\"src\"]}"}
    (fn [dir]
      (is (nil? (io/resource "added_later/core.clj")))
      (let [result (cli/check-needs {:deps {'local/added-later {:local/root dir}}})]
        (is (not (b/failed? result)))
        (is (= 42 ((requiring-resolve 'added-later.core/answer))))))))

(deftest tools-load-lazily
  (testing "a need is missing: the tool's namespace is never loaded"
    (with-redefs [cli/environment (constantly nil)]
      (let [[result] (cli/run [lazy-command] ["lazy" "shout" "hi"])]
        (is (= ["LAZY_TOOL_TOKEN is not set"] (error-messages result)))
        (is (nil? (find-ns 'fun-bucket.cli.lazy-tool))))))
  (testing "the needs are met: it is loaded and called"
    (with-redefs [cli/environment (constantly "token")]
      (let [[result] (cli/run [lazy-command] ["lazy" "shout" "hi"])]
        (is (= "HI" (:value result)))
        (is (some? (find-ns 'fun-bucket.cli.lazy-tool)))))))

(defn- fb
  "Run fb with `args`, as a bucket. Its needs see every environment
   variable as set."
  [args]
  (with-redefs [cli/environment (constantly "token")]
    (first (cli/run (cli/commands) args))))

(defn- run-shown
  "Run `args` with `commands` (default fb's): the bucket, and its log
   entries as fb prints them, through spill's :log-fn."
  ([args] (run-shown (cli/commands) args))
  ([commands args]
   (let [[bucket output] (with-redefs [cli/environment (constantly "token")]
                           (cli/run commands args))]
     [bucket ((:log-fn (cli/spill-options output)) (:logs bucket))])))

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
      (let [[result output] (cli/run (cli/commands) ["git" "diff" "--stat" "--dir" dir])
            printed (with-out-str (@#'cli/spill! result output))]
        (testing "the command run, then git's output as the value"
          (is (str/includes? printed "INFO    :$ git diff --stat"))
          (is (str/includes? printed "=== Bucket Value ===\n[\" README.md | 2 +-\"")))))))

(deftest known-words
  (let [commands [{:cmds ["git" "add"]} {:cmds ["github" "api"]}]]
    (is (= ["git"] (@#'cli/known-words commands ["git" "status" "--x"])))
    (is (= [] (@#'cli/known-words commands ["nope"])))))

(deftest github-issue-from-the-command-line
  (let [github (atom (fake/repository "o/r"))]
    (fake/with-github github
      (fn []
        (let [result (fb ["github" "issue" "create" "-R" "o/r" "-t" "Broken" "-b" "Details" "-l" "bug" "-l" "docs"])]
          (is (= 1 (:number (:value result))))
          (is (= {:title "Broken" :body "Details" :labels ["bug" "docs"]}
                 (-> @github :issues first (select-keys [:title :body :labels])))))))))

(deftest traced-vars
  (require 'fun-bucket.github.core 'fun-bucket.git.core)
  (let [traced (set (map str (cli/traced-vars :all 'fun-bucket.github.core/create-issue)))]
    (testing "all: the library's functions, private ones included"
      (is (contains? traced "#'fun-bucket.github.core/create-issue"))
      (is (contains? traced "#'fun-bucket.github.impl.issues/issue-body"))
      (is (contains? traced "#'fun-bucket.github.impl.client/request"))
      (is (contains? traced "#'fun-bucket.-base.http.core/send-request")))
    (testing "not the CLI's or the tests', nor those opting out, nor values"
      (is (not-any? (fn [name] (str/starts-with? name "#'fun-bucket.cli.core")) traced))
      (is (not-any? (fn [name] (str/starts-with? name "#'fun-bucket.helpers.fake-github")) traced))
      (is (not (contains? traced "#'fun-bucket.-base.input.core/environment")))
      (is (not (contains? traced "#'fun-bucket.-base.http.core/authorize")))
      (is (not (contains? traced "#'fun-bucket.github.impl.settings/default-api-url")))
      (is (not (contains? traced "#'fun-bucket.github.impl.client/headers")))))
  (let [steps (set (map str (cli/traced-vars :steps 'fun-bucket.git.core/config)))]
    (testing "steps: the public functions"
      (is (contains? steps "#'fun-bucket.git.core/config"))
      (is (contains? steps "#'fun-bucket.git.impl.settings/config"))
      (is (contains? steps "#'fun-bucket.-base.program.core/run")))
    (testing "steps: not private ones, nor those marked {:trace :detail}"
      (is (not (contains? steps "#'fun-bucket.git.impl.settings/get-setting")))
      (is (not (contains? steps "#'fun-bucket.-base.program.core/finished")))
      (is (not (contains? steps "#'fun-bucket.-base.program.core/flag")))
      (is (not (contains? steps "#'fun-bucket.-base.input.core/options"))))
    (is (= steps (set (map str (cli/traced-vars :calls 'fun-bucket.git.core/config)))))))

(deftest traced-namespaces
  (require 'fun-bucket.github.core 'fun-bucket.git.core)
  (is (= ['fun-bucket.-base.http.core 'fun-bucket.-base.http.impl.response 'fun-bucket.-base.input.core
          'fun-bucket.-base.secret.core 'fun-bucket.-base.secret.impl.reference
          'fun-bucket.-base.secret.impl.sources 'fun-bucket.-base.secret.impl.windows
          'fun-bucket.github.core 'fun-bucket.github.impl.api 'fun-bucket.github.impl.client
          'fun-bucket.github.impl.issues 'fun-bucket.github.impl.settings]
         (map ns-name (cli/traced-namespaces 'fun-bucket.github.core/create-issue))))
  (is (= ['fun-bucket.-base.input.core 'fun-bucket.-base.program.core 'fun-bucket.git.core
          'fun-bucket.git.impl.changes 'fun-bucket.git.impl.command 'fun-bucket.git.impl.history
          'fun-bucket.git.impl.settings]
         (map ns-name (cli/traced-namespaces 'fun-bucket.git.core/add)))))

(deftest in-library?
  (is (@#'cli/in-library? "fun-bucket" (the-ns 'fun-bucket.cli.core)))
  (is (not (@#'cli/in-library? "fun-bucket" (the-ns 'clojure.string)))))

(deftest library-requires
  (is (= #{'fun-bucket.-base.input.core 'fun-bucket.git.impl.changes 'fun-bucket.git.impl.history
           'fun-bucket.git.impl.settings}
         (set (map ns-name (@#'cli/library-requires "fun-bucket" (the-ns 'fun-bucket.git.core)))))))

(deftest library-root
  (is (= "fun-bucket" (@#'cli/library-root 'fun-bucket.git.core/add))))

(deftest traceable?
  (is (@#'cli/traceable? :steps #'cli/run))
  (is (not (@#'cli/traceable? :all #'cli/fb-spec)))
  (is (@#'cli/traceable? :all #'cli/traced-call))
  (is (not (@#'cli/traceable? :steps #'cli/traced-call))))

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
        (let [[created output] (cli/run (cli/commands) ["github" "issue" "create" "-R" "o/r" "-t" "x" "--trace"])
              printed (with-out-str (@#'cli/spill! created output)
                                    (@#'cli/spill! created (assoc output :stdout-format :json-lines)))]
          (is (= 1 (:number (:value created))))
          (is (= "test-token" (-> @github :requests first :token)))
          (is (str/includes? printed "--> fun-bucket.-base.http.core/send-request"))
          (is (str/includes? printed "<redacted>"))
          (is (not (str/includes? printed "test-token")))
          (is (not (str/includes? (pr-str created) "test-token"))))))))

(deftest no-trace-by-default
  (repos/with-repo {}
    (fn [dir]
      (is (= ["$ git config user.name Ann"]
             (map :value (shown ["git" "config" "user.name" "Ann" "--dir" dir])))))))

(deftest spill-options
  (testing "by default the logs, errors and value on screen as text, no files"
    (is (= {:stdout {:parts [:logs :errors :value] :format :text}
            :file {:parts [] :format :json-lines}}
           (-> (cli/spill-options {})
               (select-keys [:stdout :file])
               (update :file dissoc :path)))))
  (testing "what was given"
    (let [options (cli/spill-options {:stdout [] :file [:logs :traces] :file-format :otel
                                      :out-dir "out" :out-name "run" :timestamp false})]
      (is (= {:stdout {:parts [] :format :text} :file {:parts [:logs :traces] :format :otel}}
             (-> options
                 (select-keys [:stdout :file])
                 (update :file dissoc :path))))
      (is (= "out/run-logs.jsonl" ((get-in options [:file :path]) {:bucket {:id "x"} :part :logs :ext "jsonl"}))
          "--out-dir, --out-name and --no-timestamp name the files"))))

(deftest path-options
  (is (= {} (cli/path-options {})))
  (is (= {:dir "out" :name "run" :timestamp? false}
         (cli/path-options {:out-dir "out" :out-name "run" :timestamp false}))))

(deftest always-functions
  (testing "always a log function and an error function"
    (is (fn? (:log-fn (cli/spill-options {}))))
    (is (fn? (:error-fn (cli/spill-options {}))))))

(deftest log-fn
  (let [logs [{:kind :enter :fn "f" :depth 0 :level :info :value nil}
              {:kind :args :fn "f" :depth 1 :level :info :value [1 2]}
              {:kind :skip :fn "g" :depth 0 :level :warning :value "skipped pass g: the bucket has 1 error"}
              {:kind :exit :fn "f" :depth 0 :level :info :value nil}]
        messages (fn [log-fn] (map :value (log-fn logs)))]
    (testing "untraced or traced, never the skipped steps"
      (is (= ["--> f" "args: [1 2]" "<-- f"]
             (messages (cli/log-fn nil nil nil)))))
    (testing "--spacing sets the indent of text lines"
      (is (= [0 2 0] (map :indent ((cli/log-fn nil nil 2) logs))))
      (is (= [0 4 0] (map :indent ((cli/log-fn nil nil nil) logs)))))))

(deftest record-fn
  (let [entries [{:kind :args :fn "f" :depth 1 :value [1]}
                 {:kind :output :fn "f" :depth 1 :value "a line"}
                 {:kind :return :fn "f" :depth 1 :value 2}]
        kinds (fn [level] (map :kind (keep (cli/record-fn level) entries)))]
    (testing "steps and all: everything"
      (is (= [:args :output :return] (kinds :steps)))
      (is (= [:args :output :return] (kinds :all))))
    (testing "calls: no args or returns"
      (is (= [:output] (kinds :calls))))))

(deftest output-options-are-checked
  (let [command (cli/find-command (cli/commands) ["git" "diff"])]
    (is (= ["fb git diff: --file-format can't be xml; it takes ecs, json-lines, otel, text"]
           (error-messages (cli/parse command ["--file-format" "xml"]))))
    (is (= ["fb git diff: --stdout can't list lgos; it takes bucket, errors, id, logs, meta, name, traces, value or none"]
           (error-messages (cli/parse command ["--stdout" "lgos,errors"]))))
    (is (= {:stdout [] :file [:logs :errors]}
           (select-keys (:value (cli/parse command ["--stdout" "none" "--file" "logs, errors"])) [:stdout :file])))
    (is (= {:timestamp false :spacing 2}
           (select-keys (:value (cli/parse command ["--no-timestamp" "--spacing" "2"])) [:timestamp :spacing])))))

(deftest trace-level
  (is (= :steps (cli/trace-level {:trace true})))
  (is (= :calls (cli/trace-level {:trace "calls"})))
  (is (= :all (cli/trace-level {:trace "all" :file [:traces]})))
  (is (= :steps (cli/trace-level {:file [:logs :traces]})))
  (is (= :steps (cli/trace-level {:stdout [:traces]})))
  (is (nil? (cli/trace-level {:trace false :file [:traces]})))
  (is (nil? (cli/trace-level {:stdout [:logs]})))
  (is (nil? (cli/trace-level {}))))

(defn- thrown []
  (try
    (throw (ex-info "boom" {}))
    (catch Exception exception exception)))

(deftest stack-frames
  (let [failed (b/fail (b/grab nil) (thrown))
        printed (fn [stack-frames]
                  (with-out-str (@#'cli/spill! failed {:stack-frames stack-frames})))]
    (testing "a number cuts each stack trace, saying how many more"
      (is (re-find #"\.\.\. \d+ more frames" (printed 2))))
    (testing "all keeps every frame"
      (is (not (str/includes? (printed "all") "more frames"))))
    (testing "5 by default"
      (is (re-find #"\.\.\. \d+ more frames" (printed nil))))))

(deftest stack-frames-is-checked
  (let [command (cli/find-command (cli/commands) ["git" "diff"])]
    (is (= 5 (:stack-frames (:value (cli/parse command [])))))
    (is (= "all" (:stack-frames (:value (cli/parse command ["--stack-frames" "all"])))))
    (is (= ["fb git diff: --stack-frames can't be lots; it takes a number or all"]
           (error-messages (cli/parse command ["--stack-frames" "lots"]))))))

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
      (is (not-any? (fn [line] (str/includes? line "...+")) (returning-lines [long-text "--trace" "--trace-lines" "all"])))))
  (testing "a number cuts both args: and returning:"
    (is (= {:args {:max-lines 2} :return {:max-lines 2}} (cli/trace-limits :all 2)))
    (is (= {:max-lines 2 :max-depth 3} (:return (cli/trace-limits :steps 2))))
    (is (= {:max-lines nil :max-depth nil} (:return (cli/trace-limits :steps "all"))))
    (is (= (:steps cli/level-limits) (cli/trace-limits :steps nil)) "nil: the level's own"))
  (testing "it is checked"
    (let [command (cli/find-command (cli/commands) ["git" "diff"])]
      (is (= ["fb git diff: --trace-lines can't be 0; it takes a number or all"]
             (error-messages (cli/parse command ["--trace-lines" "0"])))))))

(deftest trace-levels-are-checked
  (let [command (cli/find-command (cli/commands) ["git" "diff"])]
    (is (= ["fb git diff: --trace can't be loud; it takes steps, calls or all"]
           (error-messages (cli/parse command ["--trace" "loud"]))))
    (is (= "calls" (:trace (:value (cli/parse command ["--trace" "calls"])))))
    (is (true? (:trace (:value (cli/parse command ["--trace" "--staged"])))))))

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
        (let [[result output] (cli/run (cli/commands) ["git" "config" "user.name" "--dir" dir "--stdout-format" (name format)])]
          (is (str/includes? (with-out-str (@#'cli/spill! result output)) expected) (name format)))))))

(deftest spans
  (repos/with-repo {}
    (fn [dir]
      (let [[result output] (cli/run (cli/commands) ["git" "config" "--list" "--dir" dir
                                                     "--stdout" "traces"])
            printed (with-out-str (@#'cli/spill! result output))]
        (testing "traces in --stdout turns tracing on and prints OTLP spans"
          (is (str/includes? printed "\"resourceSpans\""))
          (is (str/includes? printed "fun-bucket.git.impl.settings/config")))))))

(deftest files
  (repos/with-repo {}
    (fn [dir]
      (dirs/with-dir {}
        (fn [out-dir]
          (let [[result output] (cli/run (cli/commands) ["git" "config" "--list" "--dir" dir
                                                         "--stdout" "none" "--file" "logs,errors,value"
                                                         "--file-format" "otel" "--out-dir" out-dir
                                                         "--out-name" "run" "--no-timestamp"])]
            (with-out-str (@#'cli/spill! result output))
            (is (= #{"run-logs.jsonl" "run-value.edn"}
                   (set (map (fn [file] (.getName file))
                             (filter (fn [file] (.isFile file)) (file-seq (io/file out-dir)))))))))))))

(deftest fb-options-order
  (is (= (set (keys cli/fb-spec)) (set @#'cli/fb-options-order))))

(deftest secret-check
  (store/with-git-credentials ["https://ann:gh-s3cret@github.com"]
    (fn []
      (let [[found output] (cli/run (cli/commands) ["secret" "check" "git-credential:github.com"])
            [traced traced-output] (cli/run (cli/commands) ["secret" "check" "git-credential:github.com" "--trace"])
            printed (with-out-str (@#'cli/spill! found output)
                                  (@#'cli/spill! traced traced-output)
                                  (@#'cli/spill! traced (assoc traced-output :stdout-format :json-lines)))]
        (testing "found, without showing it"
          (is (= {:found true :length 9} (:value found))))
        (testing "traced: the calls show, the secret never does"
          (is (str/includes? printed "--> fun-bucket.-base.secret.impl.sources/from-git-credential"))
          (is (str/includes? printed "<redacted>"))
          (is (not (str/includes? printed "gh-s3cret")))))
      (is (= 1 (count (:errors (fb ["secret" "check" "git-credential:example.com"]))))))))

(deftest a-real-environment-variable-never-shows
  (let [home (System/getenv "HOME")
        [traced output] (cli/run (cli/commands) ["secret" "check" "env:HOME" "--trace"])
        printed (with-out-str (@#'cli/spill! traced output))]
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
              (let [[traced output] (cli/run (cli/commands) ["github" "issue" "create" "-R" "o/r" "-t" "y" "--trace"
                                                             "--credential-source" "git-credential:github.com"])
                    printed (with-out-str (@#'cli/spill! traced output))]
                (is (str/includes? printed ":credential-source \"git-credential:github.com\""))
                (is (not (str/includes? printed "from-store")))))))))))

(deftest secret-sources
  (let [result (fb ["secret" "sources"])]
    (is (not (b/failed? result)))
    (is (= "secret-tool" (-> result :value :keyring :program)))))
