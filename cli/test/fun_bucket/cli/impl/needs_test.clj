(ns fun-bucket.cli.impl.needs-test
  (:require [bucket :as b]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.needs :as needs]
            [fun-bucket.helpers.test-dirs :as dirs]))

(defn- error-messages [bucket]
  (mapv :message (:errors bucket)))

(deftest check-needs
  (with-redefs [needs/environment (fn [name] (get {"SET" "x"} name))]
    (testing "everything there"
      (is (not (b/failed? (needs/check-needs {:env ["SET"] :programs ["bb"]})))))
    (testing "one error for each thing missing"
      (is (= ["UNSET is not set"
              "no-such-program-here is not installed (not found on PATH)"]
             (error-messages (needs/check-needs {:env ["SET" "UNSET"]
                                                 :programs ["no-such-program-here"]})))))))

(deftest libraries-are-added-when-the-command-runs
  (dirs/with-dir {"src/added_later/core.clj" "(ns added-later.core) (defn answer [] 42)"
                  "deps.edn" "{:paths [\"src\"]}"}
    (fn [dir]
      (is (nil? (io/resource "added_later/core.clj")))
      (let [result (needs/check-needs {:deps {'local/added-later {:local/root dir}}})]
        (is (not (b/failed? result)))
        (is (= 42 ((requiring-resolve 'added-later.core/answer))))))))
