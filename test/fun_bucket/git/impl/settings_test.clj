(ns fun-bucket.git.impl.settings-test
  (:require [bucket :as b]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.git.impl.settings :as settings]
            [fun-bucket.helpers.test-repos :as repos]))

(deftest config
  (repos/with-repo {}
    (fn [dir]
      (testing "set, get, list, unset"
        (is (not (b/failed? (settings/config {:key "fb.example" :value "one two" :dir dir}))))
        (is (= "one two" (:value (settings/config {:key "fb.example" :dir dir}))))
        (is (= "one two" (get (:value (settings/config {:list true :dir dir})) "fb.example")))
        (settings/config {:key "fb.example" :unset true :dir dir})
        (is (= "git config: fb.example is not set"
               (-> (settings/config {:key "fb.example" :dir dir}) :errors first :message))))
      (testing "a key is needed"
        (is (b/failed? (settings/config {:dir dir})))))))

(deftest settings-map
  (is (= {"a.b" "1" "c" "x=y"} (settings/settings-map ["a.b=0" "a.b=1" "c=x=y"]))))

(deftest unset-exit?
  (is (settings/unset-exit? {:kind :reported :message "x" :exit 1}))
  (is (not (settings/unset-exit? {:kind :reported :message "x" :exit 128}))))
