(ns fun-bucket.github.core
  "GitHub's REST API as buckets (never the gh program). Options: see docs/github.md."
  (:require [bucket :as b]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.actions :as actions]
            [fun-bucket.github.impl.api :as api]
            [fun-bucket.github.impl.client :as client]
            [fun-bucket.github.impl.issues :as issues]
            [fun-bucket.github.impl.types :as types]))

(defn- token-reference
  {:malli/schema [:=> [:cat types/Access] [:maybe t/Reference]]} [options]
  (when-not (:token options)
    (or (:credential-source options)
        (input/environment "FB_CREDENTIAL_SOURCE"))))

(defn- with-token
  "Calls (f options) with :token read from :credential-source or FB_CREDENTIAL_SOURCE, when given."
  {:malli/schema [:=> [:cat types/Access t/AnyFn] t/Bucket]}
  [options f]
  (let [reference (token-reference options)
        options (dissoc options :credential-source)]
    (if reference
      (b/pass (secret/lookup reference)
              (fn [token] (f (assoc options :token token))))
      (f options))))

(defn request
  {:malli/schema [:=> [:cat t/Method :string (t/options types/RequestOptions)] t/Bucket]}
  [method path & args]
  (with-token (input/options "github/request" #{:token :credential-source :api-url :body :query} args)
    (partial client/request method path)))

(defn api
  {:malli/schema [:=> [:cat (t/options types/ApiOptions)] t/Bucket]}
  [& args]
  (with-token (input/options "github/api" #{:path :method :body :token :credential-source :api-url} args)
    api/call))

(defn create-issue
  {:malli/schema [:=> [:cat (t/options types/IssueOptions)] (t/bucket-of types/Issue)]}
  [& args]
  (with-token (input/options "github/create-issue"
                          #{:title :body :labels :assignees :repo :token :credential-source :api-url}
                          args)
    issues/create))

(defn set-output
  "Sets this step's outputs, for the workflow's later steps: :outputs (a map), or :name and :value."
  {:malli/schema [:=> [:cat (t/options types/OutputOptions)] (t/bucket-of [:maybe :string])]}
  [& args]
  (actions/set-output (input/options "github/set-output" #{:outputs :name :value} args)))

(defn add-summary
  "Adds Markdown :text to the run's summary page."
  {:malli/schema [:=> [:cat (t/options types/SummaryOptions)] (t/bucket-of [:maybe :string])]}
  [& args]
  (actions/add-summary (input/options "github/add-summary" #{:text} args)))

(defn run-info
  "Where this runs: the repository and commit; on GitHub Actions, the run, its address, workflow, job and runner."
  {:malli/schema [:=> [:cat (t/options [:map])] (t/bucket-of types/RunInfo)]}
  [& args]
  (actions/run-info (input/options "github/run-info" #{} args)))
