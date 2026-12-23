(ns fun-bucket.git.impl.changes-test
  (:require [clojure.test :refer [deftest is testing]]
            [fun-bucket.git.impl.changes :as changes]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.test-repos :as repos]))

(deftest add-and-diff
  (repos/with-repo {"README.md" "hello\n"}
    (fn [dir]
      (dirs/write-files! dir {"README.md" "hello again\n" "new.txt" "new\n"})
      (testing "what git add stages, git diff --staged shows"
        (is (= [] (:value (changes/diff {:staged true :name-only true :dir dir}))))
        (is (= ["$ git add -- README.md"] (mapv :value (:logs (changes/add {:paths ["README.md"] :dir dir})))))
        (is (= ["README.md"] (:value (changes/diff {:staged true :name-only true :dir dir})))))
      (testing ":all stages the rest"
        (changes/add {:all true :dir dir})
        (is (= ["M\tREADME.md" "A\tnew.txt"] (:value (changes/diff {:staged true :name-status true :dir dir})))))
      (testing "the patch, line by line"
        (is (some #{"+hello again"} (:value (changes/diff {:staged true :paths ["README.md"] :dir dir})))))
      (testing "--stat"
        (is (re-find #"2 files changed" (last (:value (changes/diff {:staged true :stat true :dir dir}))))))
      (testing "a path git doesn't know fails, with git's message"
        (is (re-find #"git add exited with 128: fatal: pathspec 'missing' did not match any files"
                     (-> (changes/add {:paths ["missing"] :dir dir}) :errors first :message)))))))

(deftest add-update
  (repos/with-repo {"tracked.txt" "a\n"}
    (fn [dir]
      (dirs/write-files! dir {"tracked.txt" "b\n" "untracked.txt" "c\n"})
      (changes/add {:update true :dir dir})
      (is (= ["tracked.txt"] (:value (changes/diff {:staged true :name-only true :dir dir})))))))
