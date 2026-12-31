(ns fun-bucket.-base.program.core-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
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

(deftest run-with-options
  (testing ":env is set over the inherited environment, a marked value revealed only to the program"
    (let [result (program/run ["sh" "-c" "test -n \"$PATH\" && echo \"$FB_ONE $(echo \"$FB_TWO\" | rev)\""] nil
                              {:env {"FB_ONE" "one" "FB_TWO" (secret/mark "s3cr3t")}})]
      (is (= ["one t3rc3s"] (:value result)))
      (is (not (str/includes? (pr-str result) "s3cr3t")))))
  (testing "a nil :env value removes the variable"
    (is (= ["unset"] (:value (program/run ["sh" "-c" "echo ${HOME:-unset}"] nil {:env {"HOME" nil}})))))
  (testing ":in is the program's stdin"
    (is (= ["a" "b"] (:value (program/run ["cat"] nil {:in "a\nb\n"}))))
    (is (= ["hidden"] (:value (program/run ["cat"] nil {:in (secret/mark "hidden")})))))
  (testing "no :in: stdin is closed, so a reading program doesn't wait"
    (is (= [] (:value (program/run ["cat"] nil {:timeout-ms 5000})))))
  (testing "a program over :timeout-ms is stopped and fails the bucket, what it printed kept"
    (let [started (System/nanoTime)
          result (program/run ["sh" "-c" "echo before; sleep 10"] nil {:timeout-ms 200})
          error-entry (first (:errors result))]
      (is (b/failed? result))
      (is (< (/ (- (System/nanoTime) started) 1e9) 5))
      (is (= "sh -c timed out after 200 ms and was stopped" (:message error-entry)))
      (is (:timeout error-entry))
      (is (= "before\n" (:out error-entry)))))
  (testing ":stream prints each line to stderr as well, and still collects it"
    (let [printed (java.io.StringWriter.)
          result (binding [*err* printed]
                   (program/run ["sh" "-c" "echo out; echo err >&2"] nil {:stream true}))]
      (is (= ["out"] (:value result)))
      (is (= ["$ sh -c \"echo out; echo err >&2\"" "err"] (messages result)))
      (is (= #{"out" "err"} (set (str/split-lines (str printed)))))))
  (testing ":plain strips escape codes from what is kept; the stream keeps them"
    (let [printed (java.io.StringWriter.)
          coloured "printf '\\033[38;5;51mINFO\\033[0m done\\n'; printf '\\033]0;title\\007err\\n' >&2"
          result (binding [*err* printed]
                   (program/run ["sh" "-c" coloured] nil {:plain true :stream true}))]
      (is (= ["INFO done"] (:value result)))
      (is (= "err" (second (messages result))))
      (is (str/includes? (str printed) "\u001B[38;5;51m"))))
  (testing "without :plain they are kept"
    (is (= ["\u001B[1mbold\u001B[0m"] (:value (program/run ["sh" "-c" "printf '\\033[1mbold\\033[0m\\n'"] nil)))))
  (testing "without :stream nothing is printed"
    (let [printed (java.io.StringWriter.)]
      (binding [*err* printed] (program/run ["echo" "quiet"] nil))
      (is (= "" (str printed))))))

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
