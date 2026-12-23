(ns fun-bucket.git.impl.state-test
  (:require [bucket :as b]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.git.impl.state :as state]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.test-repos :as repos]))

(deftest head
  (repos/with-repo {"a.txt" "a\n"}
    (fn [dir]
      (is (= (str/trim (repos/sh! dir "rev-parse" "HEAD")) (:value (state/head {:dir dir})))))))

(deftest branch
  (repos/with-repo {}
    (fn [dir]
      (is (= "main" (:value (state/branch {:dir dir}))))
      (repos/sh! dir "checkout" "-q" "-b" "feature")
      (is (= "feature" (:value (state/branch {:dir dir})))))))

(deftest root
  (repos/with-repo {"sub/a.txt" "a\n"}
    (fn [dir]
      (testing "from a folder inside, the top"
        (is (= (.getCanonicalPath (io/file dir))
               (.getCanonicalPath (io/file (:value (state/root {:dir (str dir "/sub")}))))))))))

(deftest status
  (repos/with-repo {"a.txt" "a\n"}
    (fn [dir]
      (testing "clean: none"
        (is (= [] (:value (state/status {:dir dir})))))
      (testing "a change and a new file; without untracked files, only the change"
        (dirs/write-files! dir {"a.txt" "changed\n" "new.txt" "n\n"})
        (is (= [" M a.txt" "?? new.txt"] (:value (state/status {:dir dir}))))
        (is (= [" M a.txt"] (:value (state/status {:untracked-files "no" :dir dir}))))))))

(deftest tag-exists
  (repos/with-remote {"a.txt" "a\n"}
    (fn [dir _remote]
      (testing "not yet, here or there"
        (is (false? (:value (state/tag-exists {:name "v1" :dir dir}))))
        (is (false? (:value (state/tag-exists {:name "v1" :remote "origin" :dir dir})))))
      (testing "here once made, there once pushed"
        (repos/sh! dir "tag" "v1")
        (is (true? (:value (state/tag-exists {:name "v1" :dir dir}))))
        (is (false? (:value (state/tag-exists {:name "v1" :remote "origin" :dir dir}))))
        (repos/sh! dir "push" "-q" "origin" "v1")
        (is (true? (:value (state/tag-exists {:name "v1" :remote "origin" :dir dir})))))
      (testing "edge: a name that is a prefix of a tag is not that tag"
        (is (false? (:value (state/tag-exists {:name "v" :dir dir})))))
      (testing "edge: a remote that isn't there fails"
        (is (b/failed? (state/tag-exists {:name "v1" :remote "nowhere" :dir dir})))))))
