(ns fun-bucket.github.impl.settings
  "The token, API address and repository: an option, else the environment."
  (:require [bucket.log.secret :as secret]
            [clojure.string :as str]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.types :as types]))

(def default-api-url "https://api.github.com")

(defn token
  "Marked secret, so it never shows in logs or traces."
  {:malli/schema [:=> [:cat types/Access] [:maybe t/Secret]]}
  [options]
  (some-> (or (secret/reveal (:token options))
              (input/environment "GITHUB_TOKEN"))
          secret/mark))

(defn api-url
  {:malli/schema [:=> [:cat types/Access] :string]}
  [options]
  (-> (or (:api-url options)
          (input/environment "GITHUB_API_URL")
          default-api-url)
      (str/replace #"/+$" "")))

(defn repo-name?
  {:trace :detail
   :malli/schema [:=> [:cat :any] :boolean]}
  [repo]
  (boolean (and (string? repo)
                (re-matches #"[^/\s]+/[^/\s]+" repo))))

(defn repo
  {:malli/schema [:=> [:cat [:map [:repo {:optional true} [:maybe :string]]]] [:maybe :string]]}
  [options]
  (or (:repo options)
      (input/environment "GITHUB_REPOSITORY")))
