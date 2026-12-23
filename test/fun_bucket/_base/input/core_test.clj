(ns fun-bucket.-base.input.core-test
  (:require [clojure.test :refer [deftest is]]
            [fun-bucket.-base.input.core :as input]))

(deftest options
  (is (= {:a 1} (input/options "x/y" #{:a :b} [:a 1])))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"x/y" (input/options "x/y" #{:a} [:c 1]))))

(deftest environment
  (is (= (System/getenv "HOME") (input/environment "HOME")))
  (is (false? (:trace (meta #'input/environment)))))
