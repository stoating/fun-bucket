(ns fun-bucket.git.impl.command-test
  (:require [clojure.test :refer [deftest is]]
            [fun-bucket.git.impl.command :as command]
            [fun-bucket.helpers.test-dirs :as dirs]))

(deftest run
  (dirs/with-dir {}
    (fn [dir]
      (is (= ["$ git --version"] (mapv :value (:logs (command/run dir ["--version"] nil))))))))
