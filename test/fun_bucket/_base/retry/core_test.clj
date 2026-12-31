(ns fun-bucket.-base.retry.core-test
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.retry.core :as retry]
            [fun-bucket.-base.wait.core :as wait]))

(defn- flaky
  "Fails the first `failures` calls (each logged), then gives its args."
  [failures]
  (let [calls (atom 0)]
    (fn [& args]
      (let [n (swap! calls inc)]
        (if (<= n failures)
          (b/fail (log/info (b/grab nil) (str "call " n)) (str "boom " n))
          (log/info (b/grab (vec args)) (str "call " n)))))))

(defn ^{:fun-bucket/once true} make-droplet [& _] (b/grab :made))

(defn ^{:fun-bucket/once :unless-get} call-api [& _] (b/grab :called))

(defn- messages [bucket] (mapv :value (:logs bucket)))

(deftest retrying
  (with-redefs [wait/pause! (fn [_] nil)]
    (testing "fails twice, then works: every try's logs, a line before each retry"
      (let [result (retry/retrying (flaky 2) [:a 1] {:times 3 :interval-ms 0})]
        (is (= [:a 1] (:value result)))
        (is (= ["call 1" "try 1 of 4 failed (boom 1); trying again"
                "call 2" "try 2 of 4 failed (boom 2); trying again"
                "call 3"]
               (messages result)))))
    (testing "out of tries: the last try's error"
      (let [result (retry/retrying (flaky 5) [] {:times 1})]
        (is (= ["boom 2"] (mapv :message (:errors result))))))
    (testing "times 0: just once"
      (is (= ["boom 1"] (mapv :message (:errors (retry/retrying (flaky 1) [] {:times 0}))))))
    (testing "it pauses between tries"
      (let [pauses (atom [])]
        (with-redefs [wait/pause! (fn [ms] (swap! pauses conj ms) nil)]
          (retry/retrying (flaky 2) [] {:times 3 :interval-ms 7}))
        (is (= [7 7] @pauses))))))

(deftest once
  (testing "a function marked once is refused, and never called"
    (is (= "fun-bucket.-base.retry.core-test/make-droplet runs once: retrying it could do it twice"
           (-> (retry/retrying #'make-droplet [:name "x"] {:times 2}) :errors first :message))))
  (testing ":unless-get: a GET is retried, anything else refused"
    (is (= :called (:value (retry/retrying #'call-api [:path "/x"] {:times 2}))))
    (is (= :called (:value (retry/retrying #'call-api [{:path "/x" :method "get"}] {:times 2}))))
    (is (= "fun-bucket.-base.retry.core-test/call-api with method POST runs once: retrying it could do it twice (only a GET is retried)"
           (retry/refusal #'call-api [:path "/x" :method "POST"]))))
  (testing "a plain fn, or a var without the mark, is retried"
    (is (nil? (retry/refusal (flaky 0) [])))
    (is (nil? (retry/refusal #'flaky [])))))
