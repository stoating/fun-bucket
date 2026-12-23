(ns fun-bucket.-base.path.core-test
  (:require [bucket :as b]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.path.core :as paths]
            [fun-bucket.helpers.test-dirs :as dirs :refer [link!]]))

(deftest relative-path?
  (is (paths/relative-path? "docs/a.md"))
  (is (paths/relative-path? "."))
  (is (not (paths/relative-path? "/etc/passwd")))
  (is (not (paths/relative-path? "../x")))
  (is (not (paths/relative-path? "a/../../x")))
  (is (not (paths/relative-path? "")))
  (is (not (paths/relative-path? nil))))

(deftest excluded?
  (is (paths/excluded? ["skills/evals"] "skills/evals"))
  (is (paths/excluded? ["skills/evals/"] "skills/evals/e.json"))
  (is (not (paths/excluded? ["skills/evals"] "skills/evals-old/e.json")))
  (is (not (paths/excluded? nil "a"))))

(deftest file-tree
  (dirs/with-dir {"a/b.txt" "b" "a/c/d.txt" "d"}
    (fn [dir]
      (is (= ["a/b.txt" "a/c/d.txt"]
             (map (partial paths/relative dir) (paths/file-tree (io/file dir "a"))))))))

(deftest check-paths
  (dirs/with-dir {"a.txt" "a"}
    (fn [dir]
      (dirs/with-dir {"secret.txt" "s"}
        (fn [outside]
          (link! (io/file dir "link.txt") (io/file outside "secret.txt"))
          (link! (io/file dir "out") outside)
          (testing "standard: paths inside, there"
            (is (= ["a.txt"] (:value (paths/check-paths {:paths ["a.txt"] :root dir :exist true})))))
          (testing "standard: a path not there is fine without :exist"
            (is (not (b/failed? (paths/check-paths {:paths ["new.txt"] :root dir})))))
          (testing "edge: each problem an error"
            (is (= [(str "\"/abs\" is not a path inside " dir " (relative, without ..)")
                    "link.txt is a link"
                    (str "out/secret.txt leads out of " dir " through a link")
                    (str "there is no new.txt in " dir)]
                   (map :message (:errors (paths/check-paths {:paths ["/abs" "link.txt" "out/secret.txt" "new.txt"]
                                                              :root dir :exist true})))))))))))
