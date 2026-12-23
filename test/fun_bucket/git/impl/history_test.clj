(ns fun-bucket.git.impl.history-test
  (:require [bucket :as b]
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
