(ns fun-bucket.git.impl.history-test
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.git.impl.changes :as changes]
            [fun-bucket.git.impl.history :as history]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.test-repos :as repos]))

(deftest commit
  (repos/with-repo {"a.txt" "a\n"}
    (fn [dir]
      (testing "nothing staged: git's own message"
        (is (re-find #"(?s)git commit exited with 1: .*nothing to commit"
                     (-> (history/commit {:message "x" :dir dir}) :errors first :message))))
      (testing "a commit with paragraphs and an author"
        (dirs/write-files! dir {"a.txt" "changed\n"})
        (changes/add {:all true :dir dir})
        (let [result (history/commit {:message ["Sync" "details"] :author "Ann <ann@example.com>" :dir dir})]
          (is (not (b/failed? result)))
          (is (re-find #"^\[main \w+\] Sync" (first (:value result))))
          (is (= "Sync\n\ndetails\nAnn" (str/trim (repos/sh! dir "log" "-1" "--format=%B%an")))))))))

(deftest commit-as-a-committer
  (repos/with-repo {"a.txt" "a\n"}
    (fn [dir]
      (testing "as \"Name <email>\" or {:name :email}; the repository's config unchanged"
        (dirs/write-files! dir {"a.txt" "b\n"})
        (changes/add {:all true :dir dir})
        (is (not (b/failed? (history/commit {:message "one" :committer "Bot <bot@example.com>" :dir dir}))))
        (is (= "Bot bot@example.com Bot" (str/trim (repos/sh! dir "log" "-1" "--format=%cn %ce %an"))))
        (dirs/write-files! dir {"a.txt" "c\n"})
        (changes/add {:all true :dir dir})
        (history/commit {:message "two" :committer {:name "Ann" :email "ann@example.com"} :dir dir})
        (is (= "Ann" (str/trim (repos/sh! dir "log" "-1" "--format=%cn"))))
        (is (= "Test" (str/trim (repos/sh! dir "config" "user.name")))))
      (testing "edge: a committer that is neither fails, before git runs"
        (is (re-find #":committer must be" (-> (history/commit {:message "x" :committer "nobody" :dir dir})
                                                :errors first :message)))))))

(deftest tag
  (repos/with-repo {}
    (fn [dir]
      (testing "a lightweight tag, and an annotated one"
        (is (not (b/failed? (history/tag {:name "v1" :dir dir}))))
        (history/tag {:name "v2" :message "Release 2" :dir dir})
        (is (= "tag" (str/trim (repos/sh! dir "cat-file" "-t" "v2"))))
        (is (= "commit" (str/trim (repos/sh! dir "cat-file" "-t" "v1")))))
      (testing "edge: no name, or one already there, fails"
        (is (b/failed? (misusing (fn [] (history/tag {:dir dir})))))
        (is (re-find #"already exists" (-> (history/tag {:name "v1" :dir dir}) :errors first :message)))))))

(deftest tag-as-a-committer
  (repos/with-repo {}
    (fn [dir]
      (testing "an annotated tag by them; the repository's config unchanged"
        (is (not (b/failed? (history/tag {:name "v1" :message "Release 1" :committer "Bot <bot@example.com>"
                                          :dir dir}))))
        (is (= "Bot <bot@example.com>"
               (str/trim (repos/sh! dir "for-each-ref" "--format=%(taggername) %(taggeremail)" "refs/tags/v1"))))
        (is (= "Test" (str/trim (repos/sh! dir "config" "user.name")))))
      (testing "edge: a committer that is neither fails, before git runs"
        (is (re-find #"git tag: :committer must be"
                     (-> (history/tag {:name "v2" :message "x" :committer "nobody" :dir dir}) :errors first :message)))
        (is (= "" (str/trim (repos/sh! dir "tag" "--list" "v2"))))))))

(deftest identity-of
  (is (= {:name "Ann Lee" :email "a@x.org"} (history/identity-of "Ann Lee <a@x.org>")))
  (is (= {:name "A" :email "a@x"} (history/identity-of {:name "A" :email "a@x" :other 1})))
  (is (nil? (history/identity-of "Ann")))
  (is (nil? (history/identity-of {:name "A"}))))

(deftest push
  (repos/with-remote {"a.txt" "a\n"}
    (fn [dir remote]
      (dirs/write-files! dir {"a.txt" "changed\n"})
      (changes/add {:all true :dir dir})
      (history/commit {:message "Change" :dir dir})
      (let [result (history/push {:remote "origin" :branch "main" :dir dir})]
        (testing "the remote gets the commit; git's stderr is logged"
          (is (not (b/failed? result)))
          (is (= (repos/sh! dir "rev-parse" "HEAD") (repos/sh! remote "rev-parse" "main")))
          (is (some (fn [entry] (str/includes? (:value entry) "main -> main")) (:logs result)))))
      (testing "nothing new: still a success"
        (is (not (b/failed? (history/push {:remote "origin" :branch "main" :dir dir})))))
      (testing "a remote that doesn't exist fails"
        (is (b/failed? (history/push {:remote "nowhere" :dir dir})))))))

(deftest message-args
  (is (= ["-m" "a"] (history/message-args "a")))
  (is (= ["-m" "a" "-m" "b"] (history/message-args ["a" "b"])))
  (is (= [] (history/message-args nil))))
