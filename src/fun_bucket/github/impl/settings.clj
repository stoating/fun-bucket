(ns fun-bucket.github.impl.settings
  "The token, API address and repository: an option, else the environment."
  (:require [bucket.log.secret :as secret]
            [fun-bucket.-base.input.core :as input]
            [clojure.string :as str]))

(def default-api-url "https://api.github.com")

(defn token
  "Marked secret, so it never shows in logs or traces."
  [options]
  (some-> (or (secret/reveal (:token options))
              (input/environment "GITHUB_TOKEN"))
          secret/mark))

(defn api-url
  [options]
  (-> (or (:api-url options)
          (input/environment "GITHUB_API_URL")
          default-api-url)
      (str/replace #"/+$" "")))

(defn repo-name?
  {:trace :detail}
  [repo]
  (boolean (and (string? repo)
                (re-matches #"[^/\s]+/[^/\s]+" repo))))

(defn repo
  [options]
  (or (:repo options)
      (input/environment "GITHUB_REPOSITORY")))
