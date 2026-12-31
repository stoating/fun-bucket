(ns fun-bucket.github.core
  "GitHub's REST API as buckets (never the gh program). The command line: docs/github.md."
  (:require [bucket :as b]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.actions :as actions]
            [fun-bucket.github.impl.api :as api]
            [fun-bucket.github.impl.client :as client]
            [fun-bucket.github.impl.issues :as issues]
            [fun-bucket.github.impl.types :as types]
            [fun-bucket.github.impl.workflow :as workflow]))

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
  "Calls GitHub's REST API: `method` (:get, :post, ...) on `path`; the answer, parsed from JSON.

   Arguments:
   - method  Method
   - path    :string

   Options:
   - :token              The token (default: GITHUB_TOKEN)
   - :credential-source  Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)
   - :api-url            The API's address (default: GITHUB_API_URL, else https://api.github.com)
   - :body               The request body, sent as JSON
   - :query              The query string's parameters

   Returns: a bucket

   Types:
   ```clojure
   ;; RequestOptions
   [:map
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]
    [:body {:optional true} :any]
    [:query {:optional true} [:maybe [:map-of [:or :keyword :string] :any]]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Method
   :keyword

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat t/Method :string (t/options types/RequestOptions)] t/Bucket]}
  [method path & args]
  (with-token (input/options "github/request" #{:token :credential-source :api-url :body :query} args)
    (partial client/request method path)))

(defn api
  "Calls any GitHub REST API path, the body given as JSON text; the answer, parsed from JSON.

   Options:
   - :path               The path after the API's address, e.g. /repos/owner/name
   - :method             GET (default), POST, PATCH, PUT or DELETE
   - :body               The request body, as JSON text
   - :token              The token (default: GITHUB_TOKEN)
   - :credential-source  Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)
   - :api-url            The API's address (default: GITHUB_API_URL, else https://api.github.com)

   Returns: a bucket

   Types:
   ```clojure
   ;; ApiOptions
   [:map
    [:path {:optional true} [:maybe :string]]
    [:method {:optional true} [:maybe :string]]
    [:body {:optional true} [:maybe :string]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:fun-bucket/once :unless-get
   :malli/schema [:=> [:cat (t/options types/ApiOptions)] t/Bucket]}
  [& args]
  (with-token (input/options "github/api" #{:path :method :body :token :credential-source :api-url} args)
    api/call))

(defn create-issue
  "Opens an issue in :repo.

   Options:
   - :title              The title (needed)
   - :body               The description, Markdown
   - :labels             The labels
   - :assignees          The logins to assign
   - :repo               owner/name (default: GITHUB_REPOSITORY)
   - :token              The token (default: GITHUB_TOKEN)
   - :credential-source  Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)
   - :api-url            The API's address (default: GITHUB_API_URL, else https://api.github.com)

   Returns: a bucket of Issue

   Types:
   ```clojure
   ;; IssueOptions
   [:map
    [:title {:optional true} [:maybe :string]]
    [:body {:optional true} [:maybe :string]]
    [:labels {:optional true} [:maybe [:sequential :string]]]
    [:assignees {:optional true} [:maybe [:sequential :string]]]
    [:repo {:optional true} [:maybe :string]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Issue
   [:map [:number :int] [:title :string] [:state :string] [:url :string]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:fun-bucket/once true
   :malli/schema [:=> [:cat (t/options types/IssueOptions)] (t/bucket-of types/Issue)]}
  [& args]
  (with-token (input/options "github/create-issue"
                          #{:title :body :labels :assignees :repo :token :credential-source :api-url}
                          args)
    issues/create))

(defn set-output
  "Sets this step's outputs, for the workflow's later steps: :outputs (a map), or :name and :value.

   Options:
   - :outputs  The outputs, by name
   - :name     One output's name
   - :value    Its value (any text, newlines too)

   Returns: a bucket of [:maybe :string]

   Types:
   ```clojure
   ;; OutputOptions
   [:map
    [:outputs {:optional true} [:maybe Outputs]]
    [:name {:optional true} OutputName]
    [:value {:optional true} :any]]

   ;; Outputs
   [:map-of OutputName :any]

   ;; OutputName
   [:or :keyword :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/OutputOptions)] (t/bucket-of [:maybe :string])]}
  [& args]
  (actions/set-output (input/options "github/set-output" #{:outputs :name :value} args)))

(defn add-summary
  "Adds Markdown :text to the run's summary page.

   Options:
   - :text  The Markdown (required)

   Returns: a bucket of [:maybe :string]

   Types:
   ```clojure
   ;; SummaryOptions
   [:map [:text :string]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/SummaryOptions)] (t/bucket-of [:maybe :string])]}
  [& args]
  (actions/add-summary (input/options "github/add-summary" #{:text} args)))

(defn run-info
  "Where this runs: the repository and commit; on GitHub Actions, the run, its address, workflow, job and runner.

   Options:
   none

   Returns: a bucket of RunInfo

   Types:
   ```clojure
   ;; RunInfo
   [:map
    [:repository :string]
    [:sha {:optional true} :string]
    [:short-sha {:optional true} :string]
    [:bb {:optional true} :string]
    [:java {:optional true} :string]
    [:run-id {:optional true} :string]
    [:attempt {:optional true} :string]
    [:url {:optional true} :string]
    [:workflow {:optional true} :string]
    [:job {:optional true} :string]
    [:ref {:optional true} :string]
    [:runner-os {:optional true} :string]]
   ```"
  {:malli/schema [:=> [:cat (t/options [:map])] (t/bucket-of types/RunInfo)]}
  [& args]
  (actions/run-info (input/options "github/run-info" #{} args)))

(defn workflow-commit
  "Which reusable workflow runs this job, and at which commit (GitHub tells it no other way): from the job's OIDC
   token, so the job needs the permission id-token: write.

   Options:
   - :set-output  Also set this step's outputs repository and sha

   Returns: a bucket of WorkflowCommit

   Types:
   ```clojure
   ;; WorkflowCommitOptions
   [:map [:set-output {:optional true} Flag]]

   ;; Flag
   [:maybe :boolean]

   ;; WorkflowCommit
   [:map [:repository :string] [:workflow :string] [:ref :string] [:sha :string]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/WorkflowCommitOptions)] (t/bucket-of types/WorkflowCommit)]}
  [& args]
  (workflow/workflow-commit (input/options "github/workflow-commit" #{:set-output} args)))
