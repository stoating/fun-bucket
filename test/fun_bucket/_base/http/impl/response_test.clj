(ns fun-bucket.-base.http.impl.response-test
  (:require [bucket :as b]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.http.impl.response :as response]))

(deftest answered
  (testing "a success: the parsed body and one log line"
    (let [result (response/answered :get "/repos/o/r" {:status 200 :body "{\"full_name\": \"o/r\"}"})]
      (is (= {:full_name "o/r"} (:value result)))
      (is (= ["GET /repos/o/r -> 200"] (mapv :value (:logs result))))))
  (testing "an error status fails the bucket with GitHub's message"
    (let [result (response/answered :get "/repos/o/missing" {:status 404 :body "{\"message\": \"Not Found\"}"})]
      (is (b/failed? result))
      (is (= "GET /repos/o/missing -> 404: Not Found" (-> result :errors first :message)))
      (is (= 404 (-> result :errors first :status))))))

(deftest unanswered
  (is (= "GET /x got no answer: connection refused"
         (-> (response/unanswered :get "/x" (java.io.IOException. "connection refused"))
             :errors
             first
             :message))))

(deftest parse-body
  (is (nil? (response/parse-body "")))
  (is (= {:a 1} (response/parse-body "{\"a\":1}")))
  (is (= {:message "<html>oops</html>"} (response/parse-body "<html>oops</html>"))))

(deftest error-message
  (is (= "Bad" (@#'response/error-message {:message "Bad"})))
  (is (= "no message" (@#'response/error-message nil))))

(deftest request-line
  (is (= "PATCH /a -> 422" (response/request-line :patch "/a" 422))))

(deftest success?
  (is (@#'response/success? 201))
  (is (not (@#'response/success? 404))))
