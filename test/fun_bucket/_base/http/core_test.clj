(ns fun-bucket.-base.http.core-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.http.core :as http]))

(defn- answering [response thunk]
  (let [sent (atom nil)]
    (with-redefs [http/send-request (fn [request] (reset! sent request) response)]
      [(thunk) @sent])))

(deftest request
  (let [[result sent] (answering {:status 200 :body "{\"ok\": true}"}
                                 (fn [] (http/request :post "https://api.example/x"
                                                      {:label "/x" :headers {"Accept" "json"} :body {:a 1}
                                                       :query {"page" 2} :token (secret/mark "t0ken")})))]
    (testing "the answer, parsed; the label in the log"
      (is (= {:ok true} (:value result)))
      (is (= ["POST /x -> 200"] (mapv :value (:logs result)))))
    (testing "address, headers, JSON body, query; the token marked, not in a header"
      (is (= "https://api.example/x" (:uri sent)))
      (is (= {"Accept" "json" "Content-Type" "application/json"} (:headers sent)))
      (is (= {"a" 1} (json/parse-string (:body sent))))
      (is (= {"page" 2} (:query-params sent)))
      (is (= "t0ken" (secret/reveal (:token sent))))
      (is (not (re-find #"t0ken" (pr-str sent))))))
  (testing "no answer: a failed bucket, nothing thrown"
    (with-redefs [http/send-request (fn [_] (throw (java.io.IOException. "refused")))]
      (is (= "GET https://h/x got no answer: refused"
             (-> (http/request :get "https://h/x" {}) :errors first :message))))))

(deftest secret-answer
  (testing "sent marked by send-request; the value marked; the log only the call"
    (let [[result sent] (answering {:status 200 :body (secret/mark "{\"value\": \"s3cret\"}")}
                                   (fn [] (http/request :get "https://h/t" {:label "the token" :secret-answer true})))]
      (is (true? (:secret-answer sent)))
      (is (secret/secret? (:value result)))
      (is (= {:value "s3cret"} (secret/reveal (:value result))))
      (is (= ["GET the token -> 200"] (mapv :value (:logs result))))
      (is (not (re-find #"s3cret" (pr-str result))))))
  (testing "a refusal fails with its message"
    (let [[result] (answering {:status 403 :body (secret/mark "{\"message\": \"denied\"}")}
                              (fn [] (http/request :get "https://h/t" {:label "the token" :secret-answer true})))]
      (is (= "GET the token -> 403: denied" (-> result :errors first :message)))))
  (testing "an answer that is not JSON fails, without showing it"
    (let [[result] (answering {:status 200 :body (secret/mark "s3cret")}
                              (fn [] (http/request :get "https://h/t" {:label "the token" :secret-answer true})))]
      (is (b/failed? result))
      (is (not (re-find #"s3cret" (pr-str result)))))))

(deftest authorize
  (is (= {:method :get :uri "https://h/x" :headers {"Accept" "x" "Authorization" "Bearer t"}}
         (@#'http/authorize {:method :get :uri "https://h/x" :headers {"Accept" "x"} :token (secret/mark "t")})))
  (is (= {:method :get :uri "https://h/x" :headers {}} (@#'http/authorize {:method :get :uri "https://h/x" :headers {}})))
  (is (false? (:trace (meta #'http/authorize)))))

(deftest json-text
  (is (nil? (:value (http/json-text nil))))
  (is (= {:a 1} (:value (http/json-text "{\"a\": 1}"))))
  (is (b/failed? (http/json-text "{nope"))))
