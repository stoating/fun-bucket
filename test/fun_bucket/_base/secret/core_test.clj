(ns fun-bucket.-base.secret.core-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.secret.core :as subject]
            [fun-bucket.helpers.secret-store :as store]))

(deftest lookup
  (store/with-git-credentials ["https://ann:gh-s3cret@github.com"]
    (fn []
      (let [result (subject/lookup "git-credential:github.com")]
        (testing "the secret, marked; the log names the reference only"
          (is (= "gh-s3cret" (secret/reveal (:value result))))
          (is (= ["reading secret git-credential:github.com"] (mapv :value (:logs result))))
          (is (not (str/includes? (pr-str result) "gh-s3cret")))))))
  (testing "a bad reference fails"
    (is (b/failed? (subject/lookup "nope")))))
