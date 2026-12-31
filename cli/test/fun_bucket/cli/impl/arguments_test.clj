(ns fun-bucket.cli.impl.arguments-test
  (:require [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.arguments :as arguments]
            [fun-bucket.cli.impl.commands :as commands]))

(defn- error-messages [bucket]
  (mapv :message (:errors bucket)))

(defn- command-of [words]
  (commands/find-command (commands/commands) words))

(deftest parse
  (testing "words after the command, aliases, repeated options"
    (is (= ["a" "b"] (:paths (:value (arguments/parse (command-of ["git" "add"]) ["a" "b"])))))
    (is (true? (:all (:value (arguments/parse (command-of ["git" "add"]) ["-A"])))))
    (is (= ["one" "two"] (:message (:value (arguments/parse (command-of ["git" "commit"]) ["-m" "one" "-m" "two"])))))
    (is (= {:key "repo" :value "o/r"}
           (select-keys (:value (arguments/parse (command-of ["git" "config"]) ["repo" "o/r"])) [:key :value])))
    (is (= {:remote "origin" :branch "main"}
           (select-keys (:value (arguments/parse (command-of ["git" "push"]) ["origin" "main"])) [:remote :branch]))))
  (testing "words after -- are words, never options (:after-dashes)"
    (is (= {:host "fra1-01" :port 2222 :command ["ls" "-la" "--" "/srv"]}
           (select-keys (:value (arguments/parse (command-of ["ssh" "run"])
                                                 ["fra1-01" "-p" "2222" "--" "ls" "-la" "--" "/srv"]))
                        [:host :port :command]))))
  (testing "{:first [...] :rest k}: the first words, then the rest"
    (is (= {:host "h" :dest "/srv/r" :sources ["a.jar" "conf/"] :delete true}
           (select-keys (:value (arguments/parse (command-of ["ssh" "rsync"]) ["h" "/srv/r" "a.jar" "conf/" "--delete"]))
                        [:host :dest :sources :delete]))))
  (testing "fb's own options, with their defaults"
    (is (= {:file [:logs :errors] :stack-frames 5}
           (select-keys (:value (arguments/parse (command-of ["git" "push"]) ["--file" "logs,errors"])) [:file :stack-frames]))))
  (testing "unknown options fail the bucket"
    (let [result (arguments/parse (command-of ["git" "push"]) ["--forse"])]
      (is (b/failed? result))
      (is (str/starts-with? (first (error-messages result)) "fb git push: ")))))

(deftest args->opts
  (is (= [:paths :paths] (take 2 (@#'arguments/args->opts {:args->opts {:rest :paths}}))))
  (is (= [:key :value] (@#'arguments/args->opts {:args->opts [:key :value]}))))

(deftest output-options-are-checked
  (let [command (command-of ["git" "diff"])]
    (is (= ["fb git diff: --file-format can't be xml; it takes ecs, json-lines, otel, text"]
           (error-messages (arguments/parse command ["--file-format" "xml"]))))
    (is (= ["fb git diff: --stdout can't list lgos; it takes bucket, errors, id, logs, meta, name, traces, value or none"]
           (error-messages (arguments/parse command ["--stdout" "lgos,errors"]))))
    (is (= {:stdout [] :file [:logs :errors]}
           (select-keys (:value (arguments/parse command ["--stdout" "none" "--file" "logs, errors"])) [:stdout :file])))
    (is (= {:timestamp false :spacing 2}
           (select-keys (:value (arguments/parse command ["--no-timestamp" "--spacing" "2"])) [:timestamp :spacing])))))

(deftest stack-frames-is-checked
  (let [command (command-of ["git" "diff"])]
    (is (= 5 (:stack-frames (:value (arguments/parse command [])))))
    (is (= "all" (:stack-frames (:value (arguments/parse command ["--stack-frames" "all"])))))
    (is (= ["fb git diff: --stack-frames can't be lots; it takes a number or all"]
           (error-messages (arguments/parse command ["--stack-frames" "lots"]))))))

(deftest trace-lines-is-checked
  (is (= ["fb git diff: --trace-lines can't be 0; it takes a number or all"]
         (error-messages (arguments/parse (command-of ["git" "diff"]) ["--trace-lines" "0"])))))

(deftest trace-levels-are-checked
  (let [command (command-of ["git" "diff"])]
    (is (= ["fb git diff: --trace can't be loud; it takes steps, calls or all"]
           (error-messages (arguments/parse command ["--trace" "loud"]))))
    (is (= "calls" (:trace (:value (arguments/parse command ["--trace" "calls"])))))
    (is (true? (:trace (:value (arguments/parse command ["--trace" "--staged"])))))))
