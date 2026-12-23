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

(def DirOptions
  [:map
   [:dir {:optional true :description "The repository's directory, or one inside it (default: the current one)"}
    t/Dir]])

(def AddOptions
  [:map
   [:paths {:optional true :description "Paths to stage"} [:maybe t/Paths]]
   [:all {:optional true :description "Every change, deletions included"} t/Flag]
   [:update {:optional true :description "Only files git already tracks"} t/Flag]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def DiffOptions
  [:map
   [:staged {:optional true :description "The staged changes"} t/Flag]
   [:stat {:optional true :description "A summary per file"} t/Flag]
   [:name-only {:optional true :description "Only the names of changed files"} t/Flag]
   [:name-status {:optional true :description "The names and how each changed"} t/Flag]
   [:paths {:optional true :description "Paths to limit it to"} [:maybe t/Paths]]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def ConfigOptions
  [:map
   [:key {:optional true :description "The setting, e.g. user.name"} :string]
   [:value {:optional true :description "Its new value"} [:maybe :string]]
   [:unset {:optional true :description "Remove the setting"} t/Flag]
   [:list {:optional true :description "Every setting"} t/Flag]
   [:global {:optional true :description "Your own settings, not the repository's"} t/Flag]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def Setting
  "What git config gives: a setting's value, every setting, or what git said."
  [:or :string [:map-of :string :string] t/Lines])

(def CommitOptions
  [:map
   [:message {:optional true :description "The message, or its paragraphs"} [:maybe Message]]
   [:all {:optional true :description "Stage every change to tracked files first"} t/Flag]
   [:amend {:optional true :description "Replace the last commit"} t/Flag]
   [:allow-empty {:optional true :description "Commit even without changes"} t/Flag]
   [:author {:optional true :description "\"Name <email>\""} [:maybe :string]]
   [:committer {:optional true :description "Commit as them, the repository's config unchanged"} [:maybe Committer]]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def TagOptions
  [:map
   [:name {:description "The tag, e.g. v1.2.0"} :string]
   [:message {:optional true :description "Make it an annotated tag with this message"} [:maybe :string]]
   [:committer {:optional true :description "Tag as them, the repository's config unchanged"} [:maybe Committer]]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def StatusOptions
  [:map
   [:untracked-files {:optional true :description "Whether to list untracked files: no, normal or all"}
    [:maybe [:enum "no" "normal" "all"]]]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def TagExistsOptions
  [:map
   [:name {:description "The tag, e.g. v1.2.0"} :string]
   [:remote {:optional true :description "Ask this remote instead, e.g. origin"} [:maybe :string]]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])

(def PushOptions
  [:map
   [:remote {:optional true :description "The remote, e.g. origin"} [:maybe :string]]
   [:branch {:optional true :description "The branch or refspec"} [:maybe :string]]
   [:set-upstream {:optional true :description "Remember the remote branch"} t/Flag]
   [:force-with-lease {:optional true :description "Overwrite, unless someone else pushed"} t/Flag]
   [:force {:optional true :description "Overwrite the remote branch"} t/Flag]
   [:tags {:optional true :description "Push tags too"} t/Flag]
   [:dry-run {:optional true :description "Only show what would be pushed"} t/Flag]
   [:dir {:optional true :description "The repository's directory (default: the current one)"} t/Dir]])
