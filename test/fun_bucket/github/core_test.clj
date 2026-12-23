(ns fun-bucket.github.core-test
  "The front door: options are checked, then handed to the parts (whose
   own tests are in github/)."
  (:require [schema-check :refer [misusing]]
            [bucket :as b]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.fake-github :as fake]
            [fun-bucket.github.core :as github]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.helpers.secret-store :as store]))

(deftest request
  (let [[result] (fake/answering {} (fn [_] {:status 200 :body "{\"a\": 1}"})
                                 (fn [] (github/request :get "/x" :query {"q" "1"})))]
    (is (= {:a 1} (:value result)))))

(deftest api
  (let [[result] (fake/answering {"GITHUB_TOKEN" "t"} (fn [_] {:status 200 :body "{}"})
                                 (fn [] (github/api :path "/x")))]
    (is (= {} (:value result)))))

(deftest create-issue
  (let [state (atom (fake/repository "o/r"))]
    (fake/with-github state
      (fn []
        (testing "opens the issue and says where"
          (let [result (github/create-issue :repo "o/r" :title "Broken" :body "Details" :labels ["bug"])]
            (is (= {:number 1 :title "Broken" :state "open" :url "https://github.example/o/r/issues/1"}
                   (:value result)))
            (is (= ["POST /repos/o/r/issues -> 201"
                    "opened issue #1: https://github.example/o/r/issues/1"]
                   (mapv :value (:logs result))))))
        (testing "the next one gets the next number"
          (is (= 2 (:number (:value (github/create-issue :repo "o/r" :title "Again"))))))))))

(deftest unknown-options-are-misuse
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"github/request" (misusing (fn [] (github/request :get "/x" :tokn "t")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"github/api" (misusing (fn [] (github/api :pth "/x")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"github/create-issue" (misusing (fn [] (github/create-issue :titel "x")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"github/set-output" (misusing (fn [] (github/set-output :output {})))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"github/add-summary" (misusing (fn [] (github/add-summary :body "x")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"github/run-info" (misusing (fn [] (github/run-info :repo "x"))))))

(deftest credential-source
  (let [state (atom (fake/repository "o/r"))]
    (fake/with-github state
      (fn []
        (store/with-git-credentials ["https://ann:from-store@github.com"]
          (fn []
            (testing ":credential-source reads the token from its source, over GITHUB_TOKEN"
              (github/create-issue :repo "o/r" :title "x" :credential-source "git-credential:github.com")
              (is (= "from-store" (-> @state :requests last :token))))
            (testing "FB_CREDENTIAL_SOURCE does the same for every call"
              (with-redefs [input/environment (fn [name] (get {"FB_CREDENTIAL_SOURCE" "git-credential:github.com"
                                                                  "GITHUB_API_URL" fake/api-url}
                                                                 name))]
                (github/create-issue :repo "o/r" :title "y")
                (is (= "from-store" (-> @state :requests last :token)))))
            (testing "a source without the secret fails before anything is sent"
              (let [sent (count (:requests @state))
                    result (github/create-issue :repo "o/r" :title "z" :credential-source "git-credential:example.com")]
                (is (b/failed? result))
                (is (= sent (count (:requests @state))))))))))))
