(ns fun-bucket.files.core-test
  "The front door: options are checked, then handed to the parts."
  (:require [schema-check :refer [misusing]]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is]]
            [fun-bucket.files.core :as files]
            [fun-bucket.helpers.test-dirs :as dirs]))

(deftest a-copy-into-an-emptied-folder
  (dirs/with-dir {"src/a.txt" "a"}
    (fn [root]
      (dirs/with-dir {".git/HEAD" "x" "old.txt" "o"}
        (fn [target]
          (files/empty-dir :dir target :keep [".git"])
          (files/copy :from "src" :to "." :root root :into target)
          (is (= [".git" "a.txt"] (sort (.list (io/file target)))))
          (is (= ["src"] (:value (files/check-paths :paths ["src"] :root root :exist true)))))))))

(deftest unknown-options-are-misuse
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"files/copy" (misusing (fn [] (files/copy :form "a")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"files/empty-dir" (misusing (fn [] (files/empty-dir :folder "a")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"files/check-paths" (misusing (fn [] (files/check-paths :path "a")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"files/read-edn" (misusing (fn [] (files/read-edn :file "a"))))))
