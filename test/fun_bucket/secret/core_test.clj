(ns fun-bucket.secret.core-test
  (:require [bucket :as b]
            [clojure.test :refer [deftest is]]
            [fun-bucket.helpers.secret-store :as store]
            [fun-bucket.secret.core :as secret]))

(deftest check
  (store/with-git-credentials ["https://ann:gh-s3cret@github.com"]
    (fn []
      (is (= {:found true :length 9} (:value (secret/check :reference "git-credential:github.com"))))
      (is (b/failed? (secret/check :reference "git-credential:example.com"))))))

(deftest sources
  (let [found (:value (secret/sources))]
    (is (= #{:env :git-credential :keyring :keychain :windows} (set (keys found))))
    (is (= {:program nil :installed true} (:env found)))
    (is (= {:program "git" :installed true} (:git-credential found)))
    (is (= "powershell.exe" (:program (:windows found))))))

(deftest source-entry
  (is (= [:x {:program "no-such-program-here" :installed false}]
         (@#'secret/source-entry [:x "no-such-program-here"]))))
