(ns fun-bucket.github.impl.types
  "The GitHub tool's types: its options, and what a run's info holds."
  (:require [fun-bucket.-base.types.core :as t]))

(def Access
  "How a call reaches GitHub: the token (or where to read it) and the API's address."
  [:map
   [:token {:optional true :description "The token (default: GITHUB_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true
                        :description "Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)"}
    [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: GITHUB_API_URL, else https://api.github.com)"}
    [:maybe :string]]])

(def RequestOptions
  [:map
   [:token {:optional true :description "The token (default: GITHUB_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true
                        :description "Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)"}
    [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: GITHUB_API_URL, else https://api.github.com)"}
    [:maybe :string]]
   [:body {:optional true :description "The request body, sent as JSON"} :any]
   [:query {:optional true :description "The query string's parameters"}
    [:maybe [:map-of [:or :keyword :string] :any]]]])

(def ApiOptions
  [:map
   [:path {:optional true :description "The path after the API's address, e.g. /repos/owner/name"}
    [:maybe :string]]
   [:method {:optional true :description "GET (default), POST, PATCH, PUT or DELETE"} [:maybe :string]]
   [:body {:optional true :description "The request body, as JSON text"} [:maybe :string]]
   [:token {:optional true :description "The token (default: GITHUB_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true
                        :description "Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)"}
    [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: GITHUB_API_URL, else https://api.github.com)"}
    [:maybe :string]]])

(def IssueOptions
  [:map
   [:title {:optional true :description "The title (needed)"} [:maybe :string]]
   [:body {:optional true :description "The description, Markdown"} [:maybe :string]]
   [:labels {:optional true :description "The labels"} [:maybe [:sequential :string]]]
   [:assignees {:optional true :description "The logins to assign"} [:maybe [:sequential :string]]]
   [:repo {:optional true :description "owner/name (default: GITHUB_REPOSITORY)"} [:maybe :string]]
   [:token {:optional true :description "The token (default: GITHUB_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true
                        :description "Where the token is, as \"source:key\" (default: FB_CREDENTIAL_SOURCE)"}
    [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: GITHUB_API_URL, else https://api.github.com)"}
    [:maybe :string]]])

(def Issue
  "An issue opened."
  [:map [:number :int] [:title :string] [:state :string] [:url :string]])

(def OutputName [:or :keyword :string])

(def Outputs [:map-of OutputName :any])

(def OutputOptions
  [:map
   [:outputs {:optional true :description "The outputs, by name"} [:maybe Outputs]]
   [:name {:optional true :description "One output's name"} OutputName]
   [:value {:optional true :description "Its value (any text, newlines too)"} :any]])

(def SummaryOptions [:map [:text {:description "The Markdown"} :string]])

(def RunInfo
  "Where this runs; the run's fields only on GitHub Actions."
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
   [:runner-os {:optional true} :string]])

(def WorkflowCommitOptions
  [:map
   [:set-output {:optional true :description "Also set this step's outputs repository and sha"} t/Flag]])

(def WorkflowCommit
  "A reusable workflow, and the commit it runs at."
  [:map
   [:repository {:description "owner/name"} :string]
   [:workflow {:description "Its file, e.g. .github/workflows/checks.yml"} :string]
   [:ref {:description "The ref the caller named, e.g. refs/heads/main"} :string]
   [:sha {:description "The commit"} :string]])
