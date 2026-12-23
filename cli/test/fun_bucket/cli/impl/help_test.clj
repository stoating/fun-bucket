(ns fun-bucket.cli.impl.help-test
  (:require [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.commands :as commands]
            [fun-bucket.cli.impl.help :as help]
            [fun-bucket.cli.impl.needs :as needs]))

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
        (is (str/includes? text "-m, --message"))
        (testing "an option without :desc: its type's :description"
          (is (str/includes? text "Replace the last commit")))
        (testing "a row's :desc goes over it"
          (is (str/includes? text "The message; give it again for more paragraphs")))))
    (testing "a command to run: no help"
      (is (nil? (help/help commands ["git" "add" "src"]))))))

(deftest described-spec
  (testing "standard: every option of every command is described, by its row or its type"
    (doseq [command (commands/commands)
            [k option] (help/described-spec command)]
      (is (string? (:desc option)) (str (commands/command-name command) " --" (name k) " has a description"))))
  (testing "edge: a function without a type: the row's spec as it is"
    (is (= {:word {}} (help/described-spec {:fn 'fun-bucket.cli.viewed-tool/count-words :spec {:word {}}}))))
  (testing "edge: its libraries can't be added: never loaded, the row's spec as it is"
    (let [command {:fn 'fun-bucket.cli.never-loaded/f :spec {:x {}} :needs {:deps {'no/such-lib {:mvn/version "0"}}}}]
      (with-redefs [needs/check-needs (fn [_] (b/fail (b/grab nil) "no"))]
        (is (= {:x {}} (help/described-spec command)))
        (is (nil? (find-ns 'fun-bucket.cli.never-loaded)))))))
