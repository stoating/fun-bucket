(ns fun-bucket.git.core-test
  "The front door: options are checked, then handed to the parts (whose
   own tests are in git/)."
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.string :as str]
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
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/add" (misusing (fn [] (git/add :pths ["x"])))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/diff" (misusing (fn [] (git/diff :stagged true)))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/config" (misusing (fn [] (git/config :ky "x")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/commit" (misusing (fn [] (git/commit :mesage "x")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/push" (misusing (fn [] (git/push :forse true)))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/tag" (misusing (fn [] (git/tag :nam "v1")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/head" (misusing (fn [] (git/head :dri ".")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/status" (misusing (fn [] (git/status :untracked "no")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"git/tag-exists" (misusing (fn [] (git/tag-exists :tag "v1"))))))

(deftest a-release-commit
  (repos/with-remote {"a.txt" "a\n"}
    (fn [dir _remote]
      (dirs/write-files! dir {"a.txt" "1.0.0\n"})
      (git/add :all true :dir dir)
      (git/commit :message "Release 1.0.0" :committer "Bot <bot@example.com>" :dir dir)
      (git/tag :name "v1.0.0" :message "Release 1.0.0" :dir dir)
      (is (= "main" (:value (git/branch :dir dir))))
      (is (= [] (:value (git/status :dir dir))))
      (is (true? (:value (git/tag-exists :name "v1.0.0" :dir dir))))
      (is (= (:value (git/head :dir dir)) (str/trim (repos/sh! dir "rev-list" "-n1" "v1.0.0")))))))
