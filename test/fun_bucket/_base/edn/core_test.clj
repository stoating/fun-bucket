(ns fun-bucket.-base.edn.core-test
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.edn.core :as data]
            [fun-bucket.helpers.test-dirs :as dirs]))

(deftest read-edn
  (dirs/with-dir {"a.edn" "{:checks [{:id :x}]}" "bad.edn" "{:a"}
    (fn [dir]
      (testing "standard: the data"
        (is (= {:checks [{:id :x}]} (:value (data/read-edn {:path (str (io/file dir "a.edn"))})))))
      (testing "edge: not there, not EDN"
        (is (re-find #"no file at" (-> (data/read-edn {:path (str (io/file dir "no.edn"))}) :errors first :message)))
        (is (re-find #"not readable EDN" (-> (data/read-edn {:path (str (io/file dir "bad.edn"))}) :errors first :message)))
        (is (b/failed? (misusing (fn [] (data/read-edn {})))))))))
