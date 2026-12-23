(ns fun-bucket.version.impl.repository
  "Whether a library's version is in a Maven repository (Clojars by default): its pom is there."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.version.impl.types :as types]))

(def default-repository-url "https://repo.clojars.org")

(defn pom-url
  "Where the pom of `library` (group/artifact) at `version` is in the repository at `repository-url`."
  {:trace :detail
   :malli/schema [:=> [:cat :string :string :string] :string]}
  [repository-url library version]
  (let [[group artifact] (str/split library #"/" 2)]
    (str (str/replace repository-url #"/+$" "") "/" (str/replace group "." "/") "/" artifact "/" version
         "/" artifact "-" version ".pom")))

(defn not-found?
  "An HTTP error entry for 404: the pom is not there."
  {:trace :detail
   :malli/schema [:=> [:cat t/ErrorEntry] :boolean]}
  [error-entry]
  (= 404 (:status error-entry)))

(defn published
  {:malli/schema [:=> [:cat types/PublishedOptions] (t/bucket-of :boolean)]}
  [{:keys [library version repository-url]}]
  (if-not (and (string? library) (re-matches #"[\w.-]+/[\w.-]+" library))
    (b/fail (b/grab nil) (str "version/published: :library must be group/artifact, got " (pr-str library)))
    (let [url (pom-url (or repository-url default-repository-url) library version)]
      (-> (http/request :get url {:label url})
          (b/stir-in (constantly true))
          (b/recover (fn [_] (log/log (b/grab false) (str library " " version " is not there")))
                     :recover-if not-found?)))))
