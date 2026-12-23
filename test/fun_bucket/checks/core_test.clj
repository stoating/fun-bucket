(ns fun-bucket.checks.core-test
  "The front door: options are checked, then handed to the parts."
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [fun-bucket.checks.core :as checks]))

(def git-version {:id :version :run ["git" "--version"]})

(deftest run-then-report
  (let [ran (checks/run :checks [git-version])]
    (is (not (b/failed? ran)))
    (is (true? (:value (checks/report :checks [git-version] :results (:value ran)))))
    (is (str/includes? (:value (checks/table :checks [git-version] :results (:value ran))) "| :version | passed |"))
    (is (= [git-version] (:value (checks/check :checks [git-version]))))))

(deftest unknown-options-are-misuse
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"checks/run" (misusing (fn [] (checks/run :check [])))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"checks/check" (misusing (fn [] (checks/check :ids [])))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"checks/table" (misusing (fn [] (checks/table :result {})))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"checks/report" (misusing (fn [] (checks/report :result {}))))))
