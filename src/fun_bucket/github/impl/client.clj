(ns fun-bucket.github.impl.client
  "One GitHub API call: its address, headers and token, over _base http."
  (:require [bucket.log :as log]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.github.impl.settings :as settings]))

(def headers
  {"Accept" "application/vnd.github+json"
   "X-GitHub-Api-Version" "2022-11-28"
   "User-Agent" "fun-bucket"})

(defn request
  [method path options]
  (http/request method
                (str (settings/api-url options) path)
                {:label path
                 :headers headers
                 :body (:body options)
                 :query (:query options)
                 :token (settings/token options)}))

(defn warn-when-anonymous
  [bucket options]
  (if (settings/token options)
    bucket
    (log/warning bucket "no token: the request went out unauthenticated (set GITHUB_TOKEN)")))
