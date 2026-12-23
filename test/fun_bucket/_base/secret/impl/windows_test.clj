(ns fun-bucket.-base.secret.impl.windows-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [fun-bucket.-base.secret.impl.windows :as windows]))

(deftest script
  (let [script (windows/script "it's")]
    (is (str/includes? script "[FunBucketCredential]::Read('it''s')"))
    (is (str/includes? script "CredRead(string target"))
    (is (str/ends-with? script "[Console]::Out.Write($secret)\n"))))
