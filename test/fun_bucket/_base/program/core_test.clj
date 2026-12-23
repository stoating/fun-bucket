(ns fun-bucket.-base.program.core-test
  (:require [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.helpers.test-dirs :as dirs]))

(defn- messages [bucket]
  (mapv :value (:logs bucket)))

(deftest run
  (testing "stdout is the value, the command line is logged"
    (let [result (program/run ["git" "--version"] nil)]
      (is (not (b/failed? result)))
      (is (str/starts-with? (first (:value result)) "git version"))
      (is (= ["$ git --version"] (messages result)))))
  (testing "it runs in the directory given"
    (dirs/with-dir {"here.txt" ""}
      (fn [dir]
        (is (= ["here.txt"] (:value (program/run ["ls"] dir)))))))
  (testing "a non-zero exit fails the bucket, with what the program said"
    (let [result (program/run ["git" "no-such-command"] nil)
          error-entry (first (:errors result))]
      (is (b/failed? result))
      (is (str/starts-with? (:message error-entry) "git no-such-command exited with 1: git: 'no-such-command' is not a git command"))
      (is (= 1 (:exit error-entry)))))
  (testing "a program that isn't installed fails the bucket"
    (let [result (program/run ["no-such-program-here"] nil)]
      (is (b/failed? result))
      (is (str/starts-with? (-> result :errors first :message)
                            "no-such-program-here could not be run (is it installed and on PATH?)")))))

(deftest command-line
  (is (= "$ git commit -m \"two words\"" (program/command-line ["git" "commit" "-m" "two words"]))))

(deftest shell-word
  (is (= "plain" (@#'program/shell-word "plain")))
  (is (= "\"it's\"" (@#'program/shell-word "it's"))))

(deftest output-lines
  (is (= [] (program/output-lines "")))
  (is (= ["a" "b"] (program/output-lines "a\nb\n"))))

(deftest failure-message
  (is (= "git push exited with 1: rejected" (@#'program/failure-message ["git" "push"] 1 "" "rejected\n")))
  (is (= "git commit exited with 1: nothing to commit"
         (@#'program/failure-message ["git" "commit"] 1 "nothing to commit\n" "")))
  (is (= "git x exited with 2" (@#'program/failure-message ["git" "x"] 2 "" ""))))

(deftest log-lines
  (is (= ["a" "b"] (messages (@#'program/log-lines (b/grab nil) ["a" "b"])))))

(deftest flag
  (is (= ["--all"] (program/flag true "--all")))
  (is (nil? (program/flag nil "--all"))))

(deftest option
  (is (= ["--author" "A"] (program/option "--author" "A")))
  (is (nil? (program/option "--author" nil))))

(deftest after-dashes
  (is (nil? (program/after-dashes [])))
  (is (= ["--" "a" "-b"] (program/after-dashes ["a" "-b"]))))

(deftest installed?
  (is (program/installed? "git"))
  (is (not (program/installed? "no-such-program-here"))))
