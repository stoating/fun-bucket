(ns fun-bucket.github.impl.api-test
  (:require [bucket :as b]
            [cheshire.core :as json]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.fake-github :as fake]
            [fun-bucket.github.impl.api :as api]))

(deftest call
  (testing "method and body as text"
    (let [[result [sent]] (fake/answering {"GITHUB_TOKEN" "t"}
                                          (fn [_] {:status 201 :body "{\"number\": 7}"})
                                          (fn [] (api/call {:path "/repos/o/r/issues" :method "POST" :body "{\"title\": \"x\"}"})))]
      (is (= {:number 7} (:value result)))
      (is (= :post (:method sent)))
      (is (= {"title" "x"} (json/parse-string (:body sent))))))
  (testing "a body that isn't JSON fails before anything is sent"
    (let [[result requests] (fake/answering {} (fn [_] {:status 200 :body ""})
                                            (fn [] (api/call {:path "/x" :body "{nope"})))]
      (is (b/failed? result))
      (is (empty? requests))))
  (testing "one warning when there is no token"
    (let [[result] (fake/answering {} (fn [_] {:status 200 :body "{}"})
                                   (fn [] (api/call {:path "/x"})))]
      (is (= [:info :warning] (mapv :level (:logs result))))))
  (testing "a path is required"
    (is (b/failed? (api/call {}))))
  (testing "edge: a path naming another host is refused, the token isn't sent"
    (let [[result requests] (fake/answering {"GITHUB_TOKEN" "t0ken"}
                                            (fn [_] {:status 200 :body "{}"})
                                            (fn [] (api/call {:path "@attacker.example/x"})))]
      (is (b/failed? result))
      (is (empty? requests)))))
