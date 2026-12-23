(ns fun-bucket.cli.impl.options-test
  (:require [clojure.test :refer [deftest is]]
            [fun-bucket.cli.impl.options :as options]))

(deftest fb-options-order
  (is (= (set (keys options/fb-spec)) (set options/fb-options-order))))

(deftest output-options
  (is (= {:stdout [:logs] :stdout-format :text}
         (options/output-options {:dir "." :stdout [:logs] :stdout-format :text}))))

(deftest tool-options
  (is (= {:dir "." :all true}
         (options/tool-options {:dir "." :all true :stdout [:logs] :stdout-format :text :paths nil}))))
