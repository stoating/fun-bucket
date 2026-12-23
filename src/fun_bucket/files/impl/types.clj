(ns fun-bucket.files.impl.types
  "The files tool's types: copies and their options."
  (:require [fun-bucket.-base.types.core :as t]))

(def Copy
  "One copy: `from` (inside the root) to `to` (inside the folder copied into), leaving out `exclude` (inside `from`)."
  [:map
   [:from :string]
   [:to {:optional true} [:maybe :string]]
   [:exclude {:optional true} [:maybe t/Paths]]])

(def Copied [:map [:from :string] [:to :string] [:files :int]])

(def CopyOptions
  [:map
   [:from {:optional true :description "The file or folder to copy, inside :root"} [:maybe :string]]
   [:to {:optional true :description "Where in :into (default: its top)"} [:maybe :string]]
   [:exclude {:optional true :description "Paths inside :from to leave out"} [:maybe t/Paths]]
   [:copies {:optional true :description "Several copies at once, instead of :from, :to and :exclude"}
    [:maybe [:sequential Copy]]]
   [:into {:optional true :description "The folder to copy into (default: the current one)"} [:maybe :string]]
   [:root {:optional true :description "The folder the sources are in (default: the current one)"} [:maybe :string]]
   [:dry-run {:optional true :description "Only check, copy nothing"} t/Flag]])

(def EmptyDirOptions
  [:map
   [:dir {:description "The folder"} :string]
   [:keep {:optional true :description "Names to keep, e.g. .git"} [:maybe t/Paths]]])
