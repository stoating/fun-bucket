(ns fun-bucket.github.impl.client-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.fake-github :as fake]
            [fun-bucket.github.impl.client :as client]))

(deftest request
  (testing "sent with the token, answered as a bucket"
    (let [[result [sent]] (fake/answering {"GITHUB_TOKEN" "t0ken"}
                                          (fn [_] {:status 200 :body "{\"full_name\": \"o/r\"}"})
                                          (fn [] (client/request :get "/repos/o/r" {})))]
      (is (= {:full_name "o/r"} (:value result)))
      (is (= "t0ken" (secret/reveal (:token sent))))))
  (testing "no answer at all fails the bucket, nothing is thrown"
    (let [[result] (fake/answering {}
                                   (fn [_] (throw (java.io.IOException. "connection refused")))
                                   (fn [] (client/request :get "/x" {})))]
      (is (b/failed? result))))
  (testing "without a token: sent anyway"
    (let [[result [sent]] (fake/answering {} (fn [_] {:status 200 :body "{}"})
                                          (fn [] (client/request :get "/x" {})))]
      (is (nil? (:token sent)))
      (is (not (b/failed? result))))))

(deftest warn-when-anonymous
  (fake/answering {} (fn [_] nil)
                  (fn []
                    (is (= [] (:logs (client/warn-when-anonymous (b/grab 1) {:token "t"}))))
                    (is (= :warning (-> (client/warn-when-anonymous (b/grab 1) {}) :logs first :level))))))
