(ns fun-bucket.-base.wait.core-test
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.wait.core :as wait]))

(defn- counting
  "An attempt that gives 1, 2, 3, ... (each logged), failing on the tries in `failing`."
  [failing]
  (let [tries (atom 0)]
    (fn []
      (let [n (swap! tries inc)]
        (if (contains? failing n)
          (b/fail (log/info (b/grab nil) (str "try " n)) (str "not yet " n))
          (log/info (b/grab n) (str "try " n)))))))

(defn- messages [bucket] (mapv :value (:logs bucket)))

(deftest until
  (testing "until done: the last attempt's value and logs, and how long"
    (let [result (wait/until (counting #{}) (fn [n] (= 3 n)) {:what "three" :timeout-ms 5000 :interval-ms 0})]
      (is (= 3 (:value result)))
      (is (= "try 3" (first (messages result))))
      (is (str/starts-with? (second (messages result)) "three: done after 3 tries, "))))
  (testing "done at once"
    (is (str/includes? (second (messages (wait/until (counting #{}) some? {:what "x" :timeout-ms 5000})))
                       "done after 1 try, ")))
  (testing "a failed attempt ends it"
    (let [result (wait/until (counting #{1}) (fn [n] (= 3 n)) {:what "x" :timeout-ms 5000 :interval-ms 0})]
      (is (= "not yet 1" (-> result :errors first :message)))))
  (testing "with :retry-failures it goes on"
    (is (= 3 (:value (wait/until (counting #{1 2}) (fn [n] (= 3 n))
                                 {:what "x" :timeout-ms 5000 :interval-ms 0 :retry-failures true})))))
  (testing "time up: a timeout error, with the last attempt's error"
    (let [result (wait/until (fn [] (b/fail (b/grab nil) "not yet")) (fn [_] false)
                             {:what "never" :timeout-ms 1 :interval-ms 0 :retry-failures true})
          error-entry (first (:errors result))]
      (is (b/failed? result))
      (is (= 1 (count (:errors result))))
      (is (str/starts-with? (:message error-entry) "never: still not done after "))
      (is (str/ends-with? (:message error-entry) "; last: not yet"))
      (is (:timeout error-entry))))
  (testing "it pauses between attempts"
    (let [pauses (atom [])]
      (with-redefs [wait/pause! (fn [ms] (swap! pauses conj ms) nil)]
        (wait/until (counting #{}) (fn [n] (= 3 n)) {:what "x" :timeout-ms 5000 :interval-ms 7}))
      (is (= [7 7] @pauses)))))
