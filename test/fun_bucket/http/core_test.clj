(ns fun-bucket.http.core-test
  (:require [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.http.core :as base-http]
            [fun-bucket.-base.wait.core :as wait]
            [fun-bucket.http.core :as http]
            [schema-check :refer [misusing]]))

(defn- message [result] (-> result :errors first :message))

(defn- messages [result] (mapv :value (:logs result)))

(defn- answering
  "Runs (thunk) with the network answering `answers` in turn (a map, or an exception to throw); the requests made."
  [answers thunk]
  (let [left (atom answers)
        requests (atom [])]
    (with-redefs [base-http/send-request (fn [request]
                                           (swap! requests conj request)
                                           (let [answer (or (first @left) (last answers))]
                                             (swap! left rest)
                                             (if (instance? Throwable answer) (throw answer) answer)))
                  wait/pause! (fn [_] nil)]
      [(thunk) @requests])))

(deftest unknown-options
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"http/check" (misusing (fn [] (http/check :uri "x")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"http/wait" (misusing (fn [] (http/wait :url "x" :tries 3))))))

(deftest check
  (testing "any 2xx passes: the address and status; the request a plain GET with a timeout"
    (let [[result [request]] (answering [{:status 200 :body "<h1>Stoating</h1>"}]
                                        (fn [] (http/check :url "https://staging.stoating.com/")))]
      (is (= {:url "https://staging.stoating.com/" :status 200} (:value result)))
      (is (= ["GET https://staging.stoating.com/ -> 200"] (messages result)))
      (is (= [:get "https://staging.stoating.com/" 10000] [(:method request) (:uri request) (:timeout request)]))))
  (testing "a status outside 2xx fails"
    (is (= "GET https://x/ -> 502: expected 2xx"
           (message (first (answering [{:status 502 :body ""}] (fn [] (http/check :url "https://x/"))))))))
  (testing "an exact status, e.g. a redirect"
    (is (= 301 (:status (:value (first (answering [{:status 301}] (fn [] (http/check :url "http://x/" :status 301)))))))))
  (testing "the page must contain the text"
    (is (= "GET https://x/ -> 200: the page doesn't contain \"Stoating\""
           (message (first (answering [{:status 200 :body "nginx default"}]
                                      (fn [] (http/check :url "https://x/" :contains "Stoating"))))))))
  (testing "no answer (refused, TLS, timeout): a failure, never an exception"
    (is (= "GET https://x/ got no answer: PKIX path validation failed"
           (message (first (answering [(java.io.IOException. "PKIX path validation failed")]
                                      (fn [] (http/check :url "https://x/")))))))))

(deftest a-real-refused-connection
  (let [result (http/check :url "http://127.0.0.1:1/" :request-timeout-ms 2000)]
    (is (b/failed? result))
    (is (str/starts-with? (message result) "GET http://127.0.0.1:1/ got no answer: "))))

(deftest wait
  (testing "until it passes: failures and wrong pages are only \"not yet\""
    (let [[result requests] (answering [(java.net.ConnectException. "Connection refused")
                                        {:status 502 :body "Bad Gateway"}
                                        {:status 200 :body "starting"}
                                        {:status 200 :body "<h1>Stoating</h1>"}]
                                       (fn [] (http/wait :url "https://x/" :contains "Stoating" :interval-ms 0)))]
      (is (= {:url "https://x/" :status 200} (:value result)))
      (is (= 4 (count requests)))
      (is (str/starts-with? (last (messages result)) "https://x/ healthy: done after 4 tries, "))))
  (testing "time up: the last reason"
    (let [[result] (answering [{:status 502 :body ""}]
                              (fn [] (http/wait :url "https://x/" :timeout-ms 1 :interval-ms 0)))
          error-entry (first (:errors result))]
      (is (str/starts-with? (:message error-entry) "https://x/ healthy: still not done after "))
      (is (= "GET https://x/ -> 502: expected 2xx" (:last-error error-entry))))))
