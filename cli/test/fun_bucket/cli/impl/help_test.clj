(ns fun-bucket.cli.impl.help-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.commands :as commands]
            [fun-bucket.cli.impl.help :as help]))

(deftest help
  (let [commands (commands/commands)]
    (testing "fb alone, or --help: every command, exit 0"
      (is (= 0 (:exit (help/help commands []))))
      (is (str/includes? (:text (help/help commands ["--help"])) "git commit")))
    (testing "an unknown command: the commands under the words that matched, exit 1"
      (let [{:keys [text exit]} (help/help commands ["git" "frobnicate"])]
        (is (= 1 exit))
        (is (str/includes? text "git add"))
        (is (not (str/includes? text "github api")))))
    (testing "a command's help"
      (let [{:keys [text exit]} (help/help commands ["git" "commit" "--help"])]
        (is (= 0 exit))
        (is (str/starts-with? text "fb git commit: Record the staged changes: git commit"))
        (is (str/includes? text "-m, --message"))))
    (testing "a command to run: no help"
      (is (nil? (help/help commands ["git" "add" "src"]))))))
