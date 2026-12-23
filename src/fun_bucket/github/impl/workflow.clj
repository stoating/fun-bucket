(ns fun-bucket.github.impl.workflow
  "Which reusable workflow runs this job, and at which commit: from the job's OIDC token, as GitHub tells a called
   workflow no other way."
  (:require [bucket :as b]
            [bucket.log :as log]
            [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.actions :as actions]
            [fun-bucket.github.impl.types :as types]))

(def ^:private no-token
  (str "github/workflow-commit: no OIDC token here: run it on GitHub Actions, in a job allowed to write the "
       "id-token permission (a pull request from a fork never is)"))

(defn- id-token
  "A bucket of the job's OIDC token, marked: GitHub's answer to the runner's token request."
  {:malli/schema [:=> [:cat] t/Bucket]}
  []
  (let [url (input/environment "ACTIONS_ID_TOKEN_REQUEST_URL")
        request-token (some-> (input/environment "ACTIONS_ID_TOKEN_REQUEST_TOKEN") secret/mark)]
    (if-not (and url request-token)
      (b/fail (b/grab nil) no-token)
      (http/request :get url {:token request-token :label "the job's OIDC token" :secret-answer true}))))

(defn- claims
  "The claims of the OIDC token in `answer` ({:value token}, marked), decoded but not verified: it came from the
   runner itself. Holds the token unmarked: kept out of traces."
  {:trace false
   :malli/schema [:=> [:cat t/Secret] [:maybe :map]]}
  [answer]
  (when-let [payload (some-> (secret/reveal answer) :value (str/split #"\.") second)]
    (-> (.decode (java.util.Base64/getUrlDecoder) ^String payload)
        (String. "UTF-8")
        (json/parse-string true))))

(defn workflow-of
  "{:repository :workflow :ref :sha} from the token's job_workflow_ref (owner/name/path@ref) and
   job_workflow_sha; nil when they are not that."
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe :map]] [:maybe types/WorkflowCommit]]}
  [{:keys [job_workflow_ref job_workflow_sha]}]
  (let [[_ repository workflow ref] (some->> job_workflow_ref
                                             (re-matches #"([\w.-]+/[\w.-]+)/(\.github/workflows/[^@]+)@(.+)"))]
    (when (and repository (string? job_workflow_sha) (re-matches #"[0-9a-f]{40}" job_workflow_sha))
      {:repository repository :workflow workflow :ref ref :sha job_workflow_sha})))

(defn- with-outputs
  {:malli/schema [:=> [:cat types/WorkflowCommit] (t/bucket-of types/WorkflowCommit)]}
  [found]
  (-> (actions/set-output {:outputs (select-keys found [:repository :sha])})
      (b/pass (fn [_] (b/grab found)))))

(defn workflow-commit
  {:malli/schema [:=> [:cat types/WorkflowCommitOptions] (t/bucket-of types/WorkflowCommit)]}
  [{:keys [set-output]}]
  (-> (id-token)
      (b/pass (fn [answer]
                (if-let [found (workflow-of (claims answer))]
                  (cond-> (log/log (b/grab found) {:workflow (str (:repository found) "/" (:workflow found))
                                                   :sha (:sha found)})
                    set-output (b/pass with-outputs))
                  (b/fail (b/grab nil) (str "github/workflow-commit: the OIDC token names no reusable workflow "
                                            "and commit (job_workflow_ref, job_workflow_sha)")))))))
