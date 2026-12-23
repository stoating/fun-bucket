(ns fun-bucket.git.impl.types
  "The git tool's types: its options."
  (:require [fun-bucket.-base.types.core :as t]))

(def Committer
  "Who a commit is made as: \"Name <email>\", or {:name :email}."
  [:or :string [:map [:name :string] [:email :string]]])

(def Identity [:map [:name :string] [:email :string]])

(def Message
  "A commit message: a string, or its paragraphs."
  [:or :string [:sequential [:maybe :string]]])

(def Dir [:map [:dir {:optional true} t/Dir]])

(def AddOptions
  [:map
   [:paths {:optional true} [:maybe t/Paths]]
   [:all {:optional true} t/Flag]
   [:update {:optional true} t/Flag]
   [:dir {:optional true} t/Dir]])

(def DiffOptions
  [:map
   [:staged {:optional true} t/Flag]
   [:stat {:optional true} t/Flag]
   [:name-only {:optional true} t/Flag]
   [:name-status {:optional true} t/Flag]
   [:paths {:optional true} [:maybe t/Paths]]
   [:dir {:optional true} t/Dir]])

(def ConfigOptions
  [:map
   [:key {:optional true} :string]
   [:value {:optional true} [:maybe :string]]
   [:unset {:optional true} t/Flag]
   [:list {:optional true} t/Flag]
   [:global {:optional true} t/Flag]
   [:dir {:optional true} t/Dir]])

(def Setting
  "What git config gives: a setting's value, every setting, or what git said."
  [:or :string [:map-of :string :string] t/Lines])

(def CommitOptions
  [:map
   [:message {:optional true} [:maybe Message]]
   [:all {:optional true} t/Flag]
   [:amend {:optional true} t/Flag]
   [:allow-empty {:optional true} t/Flag]
   [:author {:optional true} [:maybe :string]]
   [:committer {:optional true} [:maybe Committer]]
   [:dir {:optional true} t/Dir]])

(def TagOptions
  [:map
   [:name :string]
   [:message {:optional true} [:maybe :string]]
   [:dir {:optional true} t/Dir]])

(def StatusOptions
  [:map
   [:untracked-files {:optional true} [:maybe [:enum "no" "normal" "all"]]]
   [:dir {:optional true} t/Dir]])

(def TagExistsOptions
  [:map
   [:name :string]
   [:remote {:optional true} [:maybe :string]]
   [:dir {:optional true} t/Dir]])

(def PushOptions
  [:map
   [:remote {:optional true} [:maybe :string]]
   [:branch {:optional true} [:maybe :string]]
   [:set-upstream {:optional true} t/Flag]
   [:force-with-lease {:optional true} t/Flag]
   [:force {:optional true} t/Flag]
   [:tags {:optional true} t/Flag]
   [:dry-run {:optional true} t/Flag]
   [:dir {:optional true} t/Dir]])
