(ns fun-bucket.github.impl.actions-test
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.github.impl.actions :as actions]
            [fun-bucket.helpers.test-dirs :as dirs]))

(defn- with-env
  [env f]
  (with-redefs [input/environment (fn [name] (get env name))]
    (f)))

(deftest output-text
  (testing "each value between delimiters, newlines kept"
    (let [text (actions/output-text {:a "1" :b "x\ny=2"})]
      (is (re-find #"(?s)^a<<(fb_[\w-]+)\n1\n\1\nb<<(fb_[\w-]+)\nx\ny=2\n\2\n$" text)))))

(deftest set-output
  (dirs/with-dir {}
    (fn [dir]
      (let [file (str (io/file dir "output"))]
        (with-env {"GITHUB_OUTPUT" file}
          (fn []
            (testing "a map, or a name and value, appended to GITHUB_OUTPUT"
              (is (not (b/failed? (actions/set-output {:outputs {:context "{}"}}))))
              (actions/set-output {:name "tag" :value "v1"})
              (is (re-find #"(?s)context<<.*\n\{\}\n.*tag<<.*\nv1\n" (slurp file))))
            (testing "edge: nothing to set, or a bad name, fails"
              (is (b/failed? (actions/set-output {})))
              (is (re-find #"output names" (-> (actions/set-output {:name "a b" :value "x"}) :errors first :message))))))
        (testing "edge: not on GitHub Actions, nothing written, said in the log"
          (with-env {}
            (fn []
              (let [result (actions/set-output {:name "a" :value "1"})]
                (is (not (b/failed? result)))
                (is (re-find #"GITHUB_OUTPUT is not set" (str (:value (first (:logs result))))))))))))))

(deftest add-summary
  (dirs/with-dir {}
    (fn [dir]
      (let [file (str (io/file dir "summary"))]
        (with-env {"GITHUB_STEP_SUMMARY" file}
          (fn []
            (actions/add-summary {:text "## Done"})
            (actions/add-summary {:text "more"})
            (is (= "## Done\nmore\n" (slurp file)))
            (is (b/failed? (misusing (fn [] (actions/add-summary {})))))))))))

(deftest run-info
  (testing "on GitHub Actions: the run and its address"
    (with-env {"GITHUB_SHA" "abcdef123456" "GITHUB_REPOSITORY" "o/r" "GITHUB_RUN_ID" "9"
               "GITHUB_SERVER_URL" "https://github.com" "GITHUB_JOB" "check"}
      (fn []
        (let [info (:value (actions/run-info {}))]
          (is (= {:repository "o/r" :sha "abcdef123456" :short-sha "abcdef1" :run-id "9" :job "check"
                  :url "https://github.com/o/r/actions/runs/9"}
                 (select-keys info [:repository :sha :short-sha :run-id :job :url])))))))
  (testing "here: local, the commit checked out"
    (with-env {}
      (fn []
        (let [info (:value (actions/run-info {}))]
          (is (= "local" (:repository info)))
          (is (re-matches #"[0-9a-f]{40}" (str/trim (:sha info)))))))))
