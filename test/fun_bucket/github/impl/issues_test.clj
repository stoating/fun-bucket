(ns fun-bucket.github.impl.issues-test
  (:require [bucket.log.secret :as secret]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.fake-github :as fake]
            [fun-bucket.github.impl.issues :as issues]))

(deftest create
  (let [state (atom (fake/repository "o/r"))]
    (fake/with-github state
      (fn []
        (testing "the issue is sent with only what was given"
          (is (= 1 (:number (:value (issues/create {:repo "o/r" :title "Broken" :labels ["bug"]})))))
          (is (= {:title "Broken" :labels ["bug"]}
                 (-> @state :issues first (select-keys [:title :body :labels])))))))
  (testing "what's missing fails before anything is sent"
    (let [[result requests] (fake/answering {} (fn [_] {:status 201 :body "{}"})
                                            (fn [] (issues/create {:title " "})))]
      (is (= 3 (count (:errors result))))
      (is (empty? requests))))))

(deftest issue-body
  (is (= {:title "t"} (@#'issues/issue-body {:title "t" :labels []})))
  (is (= {:title "t" :body "b" :labels ["x"] :assignees ["ann"]}
         (@#'issues/issue-body {:title "t" :body "b" :labels '("x") :assignees ["ann"] :repo "o/r"}))))

(deftest opened
  (is (= {:number 3 :title "t" :state "open" :url "https://x/3"}
         (@#'issues/opened {:number 3 :title "t" :state "open" :html_url "https://x/3" :id 99}))))

(deftest problems
  (is (= [] (@#'issues/problems "o/r" "t" (secret/mark "token"))))
  (is (= ["github issue create: give the repository as owner/name (:repo, or GITHUB_REPOSITORY); got nope"]
         (@#'issues/problems "nope" "t" (secret/mark "token"))))
  (is (= ["github issue create: give a :title"] (@#'issues/problems "o/r" "" (secret/mark "token"))))
  (is (= ["github issue create: no token: set GITHUB_TOKEN, or read one with --credential-source source:key"]
         (@#'issues/problems "o/r" "t" nil))))
