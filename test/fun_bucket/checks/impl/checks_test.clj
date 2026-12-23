(ns fun-bucket.checks.impl.checks-test
  "The checks tool's parts: which run (plan), running them, reporting them."
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.checks.impl.plan :as plan]
            [fun-bucket.checks.impl.report :as report]
            [fun-bucket.checks.impl.running :as running]
            [fun-bucket.helpers.test-dirs :as dirs]))

(def passing {:id :version :name "git version" :run ["git" "--version"]})
(def failing {:id :broken :run ["git" "no-such-command"]})
(def missing {:id :missing :run ["no-such-program-for-fun-bucket"]})

(defn- messages [bucket] (map :message (:errors bucket)))

(deftest chosen
  (testing "standard: all, or those of :only (keywords or text)"
    (is (= [:version :broken] (mapv :id (:value (plan/chosen {:checks [passing failing]})))))
    (is (= [:broken] (mapv :id (:value (plan/chosen {:checks [passing failing] :only ["broken"]})))))
    (is (= [:broken] (mapv :id (:value (plan/chosen {:checks [passing failing] :only [":broken"]}))))))
  (testing "standard: from an EDN :file"
    (dirs/with-dir {"checks.edn" (pr-str {:checks [passing]})}
      (fn [dir]
        (is (= [:version] (mapv :id (:value (plan/chosen {:file (str (io/file dir "checks.edn"))}))))))))
  (testing "edge: an unknown id, checks that can't run, repeated ids"
    (is (= ["no check :nope"] (messages (plan/chosen {:checks [passing] :only [:nope]}))))
    (is (b/failed? (misusing (fn [] (plan/chosen {:checks 3})))))
    (is (re-find #":run must be" (first (messages (misusing (fn [] (plan/chosen {:checks [{:id :x :run "true"}]})))))))
    (is (re-find #"more than once" (first (messages (plan/chosen {:checks [passing passing]})))))))

(deftest outcome
  (testing "standard: passed, with its last line"
    (is (= {:status :passed :exit 0 :seconds 1.0 :said "b"} (running/outcome (b/grab ["a" "b" ""]) 1.0))))
  (testing "edge: failed, with its exit, last line and output"
    (let [failed (b/fail (b/grab nil) {:message "x exited with 1" :exit 1 :out "a\nb\n" :err "c\n"})]
      (is (= {:status :failed :exit 1 :seconds 1.0 :said "c" :output ["a" "b" "c"]} (running/outcome failed 1.0))))))

(deftest run-check
  (testing "standard: a passing check's result, logged"
    (let [ran (running/run-check passing)]
      (is (= :passed (:status (:value ran))))
      (is (= ["git" "--version"] (:command (:value ran))))))
  (testing "edge: a failing one keeps its result, and fails"
    (let [ran (running/run-check failing)]
      (is (= :failed (:status (:value ran))))
      (is (re-find #"check :broken failed" (first (messages ran)))))))

(deftest run
  (testing "standard: every check runs, even after one failed; the results stay the value"
    (let [ran (running/run {:checks [failing passing missing]})]
      (is (b/failed? ran))
      (is (= {:broken :failed :version :passed :missing :failed} (update-vals (:value ran) :status)))
      (is (= 2 (count (:errors ran))))
      (is (= {:ran 3 :failed [:broken :missing]} (:value (last (:logs ran))))))))

(def results {:version {:status :passed :exit 0 :seconds 1.0 :said "git version 2"
                        :command ["git" "--version"] :started "2026-12-22T10:00:00Z"}
              :broken {:status :failed :exit 1 :seconds 0.5 :said "no | such"
                       :command ["git" "no-such-command"] :started "2026-12-22T10:00:01Z"}})

(deftest table
  (is (= (str "| check | result | time | last line |\n|---|---|---|---|\n"
              "| git version | passed | 1.0s | git version 2 |\n"
              "| :broken | failed | 0.5s | no \\| such |\n"
              "| :missing | skipped |  |  |")
         (:value (report/table {:checks [passing failing missing] :results results :only [:version :broken]})))))

(deftest report
  (testing "standard: all passed or skipped"
    (let [done (report/report {:checks [passing missing] :results results :only [:version]})]
      (is (true? (:value done)))
      (is (= 2 (count (:logs done))))))
  (testing "edge: one failed, one didn't run"
    (let [done (report/report {:checks [passing failing missing] :results results})]
      (is (false? (:value done)))
      (is (= ["check :broken failed" "check :missing did not run"] (messages done))))))
