(ns fun-bucket.version.impl.types
  "The version tool's types: where a file writes its version, and the options."
  (:require [fun-bucket.-base.types.core :as t]))

(def VersionFile
  "Where `path` writes its version: between the text `before` (not blank) and `after`."
  [:map [:path :string] [:before :string] [:after :string]])

(def CheckOptions [:map [:version {:description "The version"} :string]])

(def FindOptions
  [:map
   [:files {:description "The files, and the text around the version in each"} [:sequential VersionFile]]
   [:dir {:optional true :description "The folder the paths are in (default: the current one)"} t/Dir]])

(def WriteOptions
  [:map
   [:version {:description "The new version"} :string]
   [:files {:description "The files, and the text around the version in each"} [:sequential VersionFile]]
   [:dir {:optional true :description "The folder the paths are in (default: the current one)"} t/Dir]])

(def FoundVersion [:map [:path :string] [:version :string]])

(def PublishedOptions
  [:map
   [:library {:description "The library, group/artifact: io.github.stoating/bucket"} :string]
   [:version {:description "The version"} :string]
   [:repository-url {:optional true :description "The Maven repository (default: Clojars, https://repo.clojars.org)"}
    [:maybe :string]]])
