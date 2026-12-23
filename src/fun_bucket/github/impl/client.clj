(ns fun-bucket.github.impl.client
  "One GitHub API call: its address, headers and token, over _base http."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.settings :as settings]
            [fun-bucket.github.impl.types :as types]))

(def headers
  {"Accept" "application/vnd.github+json"
   "X-GitHub-Api-Version" "2022-11-28"
   "User-Agent" "fun-bucket"})

(defn path?
  "Starts with /: appended to the API's address, anything else could name
   another host (\"@host/x\") and send the token there."
  {:trace :detail
   :malli/schema [:=> [:cat :any] :boolean]}
  [path]
  (and (string? path) (str/starts-with? path "/")))

(defn request
  {:malli/schema [:=> [:cat t/Method :any types/RequestOptions] t/Bucket]}
  [method path options]
  (if (path? path)
    (http/request method
                  (str (settings/api-url options) path)
                  {:label path
                   :headers headers
                   :body (:body options)
                   :query (:query options)
                   :token (settings/token options)})
    (b/fail (b/grab nil)
            (str "github: the path must start with /, like /repos/owner/name; got " (pr-str path)))))

(defn warn-when-anonymous
  {:malli/schema [:=> [:cat t/Bucket types/Access] t/Bucket]}
  [bucket options]
  (if (settings/token options)
    bucket
    (log/warning bucket "no token: the request went out unauthenticated (set GITHUB_TOKEN)")))
