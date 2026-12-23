(ns fun-bucket.git.core-test
  "The front door: options are checked, then handed to the parts (whose
   own tests are in git/)."
  (:require [bucket :as b]
            [clojure.test :refer [deftest is]]
            [fun-bucket.git.core :as git]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.test-repos :as repos]))

(deftest a-whole-change
  (repos/with-remote {"a.txt" "a\n"}
    (fn [dir remote]
      (dirs/write-files! dir {"a.txt" "changed\n"})
      (let [result (-> (git/add :all true :dir dir)
                       (b/pass (fn [_] (git/commit :message "Change" :dir dir)))
                       (b/pass (fn [_] (git/push :remote "origin" :branch "main" :dir dir))))]
        (is (not (b/failed? result)))
        (is (= (repos/sh! dir "rev-parse" "HEAD") (repos/sh! remote "rev-parse" "main")))
        (is (= "Test" (:value (git/config :key "user.name" :dir dir))))))))

(deftest outside-a-repository
  (dirs/with-dir {}
    (fn [dir]
      (is (re-find #"(?i)not a git repository" (-> (git/diff :dir dir) :errors first :message))))))

(deftest unknown-options-are-misuse
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/add" (git/add :pths ["x"])))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/diff" (git/diff :stagged true)))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/config" (git/config :ky "x")))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/commit" (git/commit :mesage "x")))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/push" (git/push :forse true))))
