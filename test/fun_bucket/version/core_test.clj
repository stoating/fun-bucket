(ns fun-bucket.version.core-test
  "The front door: options are checked, then handed to the parts."
  (:require [schema-check :refer [misusing]]
            [clojure.test :refer [deftest is]]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.version.core :as version]))

(deftest a-bump
  (dirs/with-dir {"build.clj" "(def version \"0.1.0\")"}
    (fn [dir]
      (let [files [{:path "build.clj" :before "(def version \"" :after "\")"}]]
        (is (= "0.2.0" (:value (version/check :version "0.2.0"))))
        (is (= ["build.clj"] (:value (version/write :version "0.2.0" :files files :dir dir))))
        (is (= [{:path "build.clj" :version "0.2.0"}] (:value (version/find-versions :files files :dir dir))))))))

(deftest unknown-options-are-misuse
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"version/check" (misusing (fn [] (version/check :v "1")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"version/write" (misusing (fn [] (version/write :version "1" :file [])))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"version/find-versions" (misusing (fn [] (version/find-versions :paths []))))))
