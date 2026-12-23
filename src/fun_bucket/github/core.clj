(ns fun-bucket.github.core
  "GitHub's REST API as buckets (never the gh program). Options: see docs/github.md."
  (:require [bucket :as b]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.github.impl.api :as api]
            [fun-bucket.github.impl.client :as client]
            [fun-bucket.github.impl.issues :as issues]))

(defn- token-reference [options]
  (when-not (:token options)
    (or (:credential-source options)
        (input/environment "FB_CREDENTIAL_SOURCE"))))

(defn- with-token
  "Calls (f options) with :token read from :credential-source or FB_CREDENTIAL_SOURCE, when given."
  [options f]
  (let [reference (token-reference options)
        options (dissoc options :credential-source)]
    (if reference
      (b/pass (secret/lookup reference)
              (fn [token] (f (assoc options :token token))))
      (f options))))

;;; calls (impl/client.clj, impl/api.clj)

(defn request
  [method path & args]
  (with-token (input/options "github/request" #{:token :credential-source :api-url :body :query} args)
    (partial client/request method path)))

(defn api
  [& args]
  (with-token (input/options "github/api" #{:path :method :body :token :credential-source :api-url} args)
    api/call))

;;; issues (impl/issues.clj)

(defn create-issue
  [& args]
  (with-token (input/options "github/create-issue"
                          #{:title :body :labels :assignees :repo :token :credential-source :api-url}
                          args)
    issues/create))
