(ns lib-tests-test
  (:require [clojure.test :refer [deftest is]]
            [lib-tests]))

(deftest test-namespaces
  (let [found (set (lib-tests/test-namespaces "test"))]
    (is (contains? found 'fun-bucket.-base.program.core-test))
    (is (contains? found 'fun-bucket.git.core-test))))

(deftest file->ns
  (is (= 'fun-bucket.-base.secret.impl.reference-test
         (@#'lib-tests/file->ns "test/fun_bucket/_base/secret/impl/reference_test.clj"))))
