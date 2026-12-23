(ns fun-bucket.-base.types.core-test
  (:require [clojure.test :refer [deftest is testing]]
            [bucket.log.secret]
            [fun-bucket.-base.types.core :as t]
            [malli.core :as m]
            [schema-check :as schema-check]))

(deftest file?
  (testing "standard: a java.io.File is one, its path is not"
    (is (true? (t/file? (java.io.File. "x"))))
    (is (false? (t/file? "x")))))

(deftest options
  (testing "standard: keyword pairs or the map alone"
    (let [schema [:cat (t/options [:map [:dir {:optional true} t/Dir]])]]
      (is (m/validate schema [:dir "x"]))
      (is (m/validate schema [{:dir "x"}]))
      (is (m/validate schema []))
      (is (not (m/validate schema [:dir 1])))
      (is (not (m/validate schema [:dri "x"])))))
  (testing "edge: a front door with no options takes nothing, or an empty map"
    (let [schema [:cat (t/options [:map])]]
      (is (m/validate schema []))
      (is (m/validate schema [{}]))
      (is (not (m/validate schema [:x 1]))))))

(deftest option-descriptions
  (testing "standard: the :description of each option a front door takes, by key"
    (is (= {:dir "The folder"}
           (t/option-descriptions [:=> [:cat (t/options [:map [:dir {:optional true :description "The folder"} t/Dir]
                                                             [:all {:optional true} t/Flag]])]
                                   t/Bucket]))))
  (testing "standard: after its positional arguments"
    (is (= {:body "The body"}
           (t/option-descriptions [:=> [:cat t/Method :string (t/options [:map [:body {:description "The body"} :any]])]
                                   t/Bucket]))))
  (testing "edge: no options"
    (is (= {} (t/option-descriptions [:=> [:cat (t/options [:map])] t/Bucket])))))

(deftest bucket-of
  (testing "standard: a bucket holding the type, or nil once failed"
    (is (m/validate (t/bucket-of :int) {:id "1" :meta {} :value nil :logs [] :errors []}))
    (is (not (m/validate (t/bucket-of :int) {:id "1" :meta {} :value "x" :logs [] :errors []})))))

(deftest secret
  (testing "standard: a marked value is a Secret; a token is one or plain text"
    (is (m/validate t/Secret (bucket.log.secret/mark "x")))
    (is (not (m/validate t/Secret "x")))
    (is (m/validate t/Token "x"))))

(deftest every-function-is-typed
  (testing "standard: every function of fun-bucket carries a :malli/schema"
    (let [namespaces (schema-check/source-namespaces)]
      (apply require namespaces)
      (doseq [a-namespace namespaces
              v (vals (ns-interns a-namespace))
              :when (fn? @v)]
        (is (:malli/schema (meta v)) (str v " has a :malli/schema"))))))
