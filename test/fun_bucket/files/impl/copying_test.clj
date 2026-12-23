(ns fun-bucket.files.impl.copying-test
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.files.impl.copying :as copying]
            [fun-bucket.helpers.test-dirs :as dirs :refer [link!]]))

(defn- names [dir] (sort (.list (io/file dir))))

(deftest copy
  (dirs/with-dir {"plugin/a.md" "a" "plugin/evals/e.json" "e" "README.md" "r"}
    (fn [root]
      (dirs/with-dir {}
        (fn [into]
          (testing "standard: a folder (some of it left out) and a file, counted"
            (let [done (copying/copy {:copies [{:from "plugin" :to "." :exclude ["evals"]}
                                               {:from "README.md" :to "."}]
                                      :root root :into into})]
              (is (= [{:from "plugin" :to "." :files 1} {:from "README.md" :to "." :files 1}] (:value done)))
              (is (= ["README.md" "a.md"] (names into)))))
          (testing "standard: :from and :to for one copy"
            (copying/copy {:from "plugin/a.md" :to "docs/a.md" :root root :into into})
            (is (= "a" (slurp (io/file into "docs/a.md")))))
          (testing "standard: :dry-run checks and copies nothing"
            (is (not (b/failed? (copying/copy {:from "plugin" :to "dry" :root root :into into :dry-run true}))))
            (is (not (.exists (io/file into "dry")))))
          (testing "edge: a source not there, or holding a link, fails before anything is copied"
            (link! (io/file root "plugin/leak") (io/file root "README.md"))
            (let [failed (copying/copy {:copies [{:from "README.md" :to "again"} {:from "plugin" :to "p"} {:from "nowhere"}]
                                        :root root :into into})]
              (is (= 2 (count (:errors failed))))
              (is (re-find #"plugin holds links" (:message (first (:errors failed)))))
              (is (not (.exists (io/file into "again"))))))
          (testing "edge: an excluded link is fine"
            (is (not (b/failed? (copying/copy {:from "plugin" :to "p" :exclude ["leak"] :root root :into into})))))
          (testing "edge: nothing to copy"
            (is (b/failed? (copying/copy {:into into})))))))))

(deftest holds-here?
  (let [holds-here? @#'copying/holds-here?]
    (testing "the current folder and those around it hold it; others don't"
      (is (holds-here? "."))
      (is (holds-here? ".."))
      (dirs/with-dir {}
        (fn [dir] (is (not (holds-here? dir))))))))

(deftest empty-dir
  (dirs/with-dir {".git/HEAD" "x" "a/b.txt" "b" "c.txt" "c"}
    (fn [dir]
      (testing "standard: all but :keep deleted, the names removed as the value"
        (is (= ["a" "c.txt"] (:value (copying/empty-dir {:dir dir :keep [".git"]}))))
        (is (= [".git"] (names dir))))
      (testing "edge: not a folder, or none given"
        (is (b/failed? (copying/empty-dir {:dir (str dir "/nope")})))
        (is (b/failed? (misusing (fn [] (copying/empty-dir {})))))))))
