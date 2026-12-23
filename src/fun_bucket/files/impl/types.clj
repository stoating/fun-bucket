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
   [:from {:optional true} [:maybe :string]]
   [:to {:optional true} [:maybe :string]]
   [:exclude {:optional true} [:maybe t/Paths]]
   [:copies {:optional true} [:maybe [:sequential Copy]]]
   [:into {:optional true} [:maybe :string]]
   [:root {:optional true} [:maybe :string]]
   [:dry-run {:optional true} t/Flag]])

(def EmptyDirOptions
  [:map
   [:dir :string]
   [:keep {:optional true} [:maybe t/Paths]]])
