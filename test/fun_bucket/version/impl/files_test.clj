(ns fun-bucket.version.impl.files-test
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.version.impl.files :as files]))

(def build-file "(def version \"0.1.0\")\n")
(def readme "[x/lib \"0.1.0\"]\n{:mvn/version \"0.1.0\"}\n")

(def markers
  [{:path "build.clj" :before "(def version \"" :after "\")"}
   {:path "README.md" :before "[x/lib \"" :after "\"]"}
   {:path "README.md" :before "{:mvn/version \"" :after "\"}"}])

(deftest check
  (testing "standard: x.y.z, and a pre-release"
    (is (= "0.2.0" (:value (files/check {:version "0.2.0"}))))
    (is (= "1.0.0-rc.1" (:value (files/check {:version "1.0.0-rc.1"})))))
  (testing "edge: two parts, a v, words, nothing"
    (is (b/failed? (files/check {:version "0.2"})))
    (is (b/failed? (files/check {:version "v0.2.0"})))
    (is (b/failed? (files/check {:version "0.2.0 && rm"})))
    (is (re-find #"not a version: nil" (-> (misusing (fn [] (files/check {}))) :errors first :message)))))

(deftest find-versions
  (dirs/with-dir {"build.clj" build-file "README.md" readme}
    (fn [dir]
      (testing "standard: each marker's version"
        (is (= [{:path "build.clj" :version "0.1.0"} {:path "README.md" :version "0.1.0"}
                {:path "README.md" :version "0.1.0"}]
               (:value (files/find-versions {:files markers :dir dir})))))
      (testing "edge: no version where it says, a file not there, a bad marker"
        (is (= ["README.md: no version between \"<\" and \">\""]
               (map :message (:errors (files/find-versions {:files [{:path "README.md" :before "<" :after ">"}] :dir dir})))))
        (is (re-find #"there is no gone.clj" (-> (files/find-versions {:files [{:path "gone.clj" :before "a" :after "b"}] :dir dir})
                                                  :errors first :message)))
        (is (re-find #":before \(not blank\)" (-> (misusing (fn [] (files/find-versions {:files [{:path "build.clj" :before ""}] :dir dir})))
                                                   :errors first :message)))
        (is (b/failed? (files/find-versions {:files [] :dir dir})))))))

(deftest write
  (dirs/with-dir {"build.clj" build-file "README.md" readme}
    (fn [dir]
      (testing "standard: every marker set, the files that changed as the value, each logged"
        (let [done (files/write {:version "0.2.0" :files markers :dir dir})]
          (is (= ["build.clj" "README.md"] (:value done)))
          (is (= "[x/lib \"0.2.0\"]\n{:mvn/version \"0.2.0\"}\n" (slurp (io/file dir "README.md"))))
          (is (= {:file "build.clj" :was "0.1.0" :now "0.2.0"} (:value (first (:logs done)))))))
      (testing "standard: already at the version, nothing changes"
        (is (= [] (:value (files/write {:version "0.2.0" :files markers :dir dir})))))
      (testing "edge: one marker missing changes no file"
        (let [failed (files/write {:version "0.3.0" :dir dir
                                   :files (conj markers {:path "build.clj" :before "nope" :after "!"})})]
          (is (b/failed? failed))
          (is (= build-file (.replace (slurp (io/file dir "build.clj")) "0.2.0" "0.1.0")))))
      (testing "edge: not a version"
        (is (b/failed? (files/write {:version "next" :files markers :dir dir})))))))
