(ns fun-bucket.version.impl.types
  "The version tool's types: where a file writes its version, and the options."
  (:require [fun-bucket.-base.types.core :as t]))

(def VersionFile
  "Where `path` writes its version: between the text `before` (not blank) and `after`."
  [:map [:path :string] [:before :string] [:after :string]])

(def CheckOptions [:map [:version :string]])

(def FindOptions
  [:map
   [:files [:sequential VersionFile]]
   [:dir {:optional true} t/Dir]])

(def WriteOptions
  [:map
   [:version :string]
   [:files [:sequential VersionFile]]
   [:dir {:optional true} t/Dir]])

(def FoundVersion [:map [:path :string] [:version :string]])
