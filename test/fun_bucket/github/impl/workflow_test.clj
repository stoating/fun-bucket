(ns fun-bucket.github.impl.workflow-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.github.impl.workflow :as workflow]
            [fun-bucket.helpers.test-dirs :as dirs]))

(def sha "e98ae39fb75912600d53c9a20179ed5232ba6eef")

(def claims
  {:job_workflow_ref "stoating/flow-bucket/.github/workflows/checks.yml@refs/heads/main"
   :job_workflow_sha sha
   :repository "stoating/bucket"})

(defn- jwt
  [payload]
  (let [encode (fn [data] (.encodeToString (.withoutPadding (java.util.Base64/getUrlEncoder))
                                           (.getBytes ^String (json/generate-string data) "UTF-8")))]
    (str (encode {:alg "RS256"}) "." (encode payload) ".c2lnbmF0dXJl")))

(defn- on-runner
  "Runs `thunk` as on a runner whose token request answers `status` and `body` (the token's claims, or text);
   [result requests]."
  [env status body thunk]
  (let [requests (atom [])]
    (with-redefs [input/environment (fn [name] (get (merge {"ACTIONS_ID_TOKEN_REQUEST_URL" "https://token.example/?x=1"
                                                            "ACTIONS_ID_TOKEN_REQUEST_TOKEN" "request-t0ken"}
                                                           env)
                                                    name))
                  http/send-request (fn [request]
                                      (swap! requests conj request)
                                      {:status status
                                       :body (cond-> (if (map? body) (json/generate-string {:value (jwt body)}) body)
                                               (:secret-answer request) secret/mark)})]
      [(thunk) @requests])))

(deftest workflow-commit
  (testing "the reusable workflow and its commit, from the token's claims"
    (let [[result [request]] (on-runner {} 200 claims (fn [] (workflow/workflow-commit {})))]
      (is (= {:repository "stoating/flow-bucket" :workflow ".github/workflows/checks.yml" :ref "refs/heads/main"
              :sha sha}
             (:value result)))
      (testing "asked with the request token, marked; the answer secret"
        (is (= "https://token.example/?x=1" (:uri request)))
        (is (= "request-t0ken" (secret/reveal (:token request))))
        (is (:secret-answer request)))
      (testing "the log names the call and what was found, never a token"
        (is (some (fn [entry] (= "GET the job's OIDC token -> 200" (:value entry))) (:logs result)))
        (is (not (re-find #"request-t0ken|eyJ" (pr-str result)))))))
  (testing "with :set-output, the step outputs repository and sha too"
    (dirs/with-dir {}
      (fn [dir]
        (let [file (str (io/file dir "output"))
              [result] (on-runner {"GITHUB_OUTPUT" file} 200 claims
                                  (fn [] (workflow/workflow-commit {:set-output true})))]
          (is (= sha (:sha (:value result))))
          (is (re-find (re-pattern (str "(?s)repository<<.*\nstoating/flow-bucket\n.*sha<<.*\n" sha "\n"))
                       (slurp file)))))))
  (testing "edge: no permission (no request URL): fails, says what to grant, asks nothing"
    (let [[result requests] (on-runner {"ACTIONS_ID_TOKEN_REQUEST_URL" nil} 200 claims
                                       (fn [] (workflow/workflow-commit {})))]
      (is (re-find #"write the id-token permission" (-> result :errors first :message)))
      (is (empty? requests))))
  (testing "edge: GitHub refuses the token: fails with its message"
    (let [[result] (on-runner {} 403 "{\"message\": \"no\"}" (fn [] (workflow/workflow-commit {})))]
      (is (= "GET the job's OIDC token -> 403: no" (-> result :errors first :message)))))
  (testing "edge: a token of no reusable workflow (a job of the caller's own) fails"
    (let [[result] (on-runner {} 200 {:repository "o/r"} (fn [] (workflow/workflow-commit {})))]
      (is (b/failed? result))
      (is (str/includes? (-> result :errors first :message) "names no reusable workflow")))))

(deftest workflow-of
  (is (= {:repository "o/r" :workflow ".github/workflows/a.yml" :ref "v1" :sha sha}
         (workflow/workflow-of {:job_workflow_ref "o/r/.github/workflows/a.yml@v1" :job_workflow_sha sha})))
  (is (nil? (workflow/workflow-of {:job_workflow_ref "o/r/.github/workflows/a.yml@v1" :job_workflow_sha "abc"})))
  (is (nil? (workflow/workflow-of {:job_workflow_ref "o/r@v1" :job_workflow_sha sha})))
  (is (nil? (workflow/workflow-of nil))))

(deftest claims-are-out-of-traces
  (is (false? (:trace (meta #'workflow/claims)))))
