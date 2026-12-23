(ns fun-bucket.version.impl.repository-test
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.version.impl.repository :as repository]))

(defn- answering
  "Runs `thunk` with the repository answering `status`; [result urls asked]."
  [status thunk]
  (let [asked (atom [])]
    (with-redefs [http/send-request (fn [request]
                                      (swap! asked conj (:uri request))
                                      {:status status :body "<project/>"})]
      [(thunk) @asked])))

(deftest published
  (testing "its pom is there: true; asked at the Maven path"
    (let [[result asked] (answering 200 (fn [] (repository/published {:library "io.github.stoating/bucket"
                                                                       :version "0.2.0"})))]
      (is (true? (:value result)))
      (is (= ["https://repo.clojars.org/io/github/stoating/bucket/0.2.0/bucket-0.2.0.pom"] asked))))
  (testing "not there (404): false, not a failure"
    (let [[result] (answering 404 (fn [] (repository/published {:library "io.github.stoating/bucket"
                                                                 :version "9.9.9"})))]
      (is (not (b/failed? result)))
      (is (false? (:value result)))))
  (testing "another repository"
    (let [[_ asked] (answering 200 (fn [] (repository/published {:library "g.h/a" :version "1.0.0"
                                                                  :repository-url "https://repo.example/maven/"})))]
      (is (= ["https://repo.example/maven/g/h/a/1.0.0/a-1.0.0.pom"] asked))))
  (testing "edge: the repository fails otherwise (500): a failure, never a guess"
    (let [[result] (answering 500 (fn [] (repository/published {:library "g/a" :version "1.0.0"})))]
      (is (b/failed? result))))
  (testing "edge: a library that is not group/artifact fails before asking"
    (let [[result asked] (answering 200 (fn [] (repository/published {:library "bucket" :version "1.0.0"})))]
      (is (re-find #"group/artifact" (-> result :errors first :message)))
      (is (empty? asked)))
    (is (b/failed? (misusing (fn [] (repository/published {:version "1.0.0"})))))))
