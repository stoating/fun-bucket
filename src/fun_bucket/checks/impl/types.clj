(ns fun-bucket.checks.impl.types
  "The checks tool's types: a check, its result, and the options."
  (:require [fun-bucket.-base.types.core :as t]))

(def Check
  "A program to run, with its arguments (no shell), under an id; its name is for the report."
  [:map
   [:id :keyword]
   [:name {:optional true} [:maybe :string]]
   [:run [:vector :string]]])

(def Only
  "Ids of the checks to run: :jvm, \"jvm\" or \":jvm\"."
  [:maybe [:sequential [:or :keyword :string]]])

(def Outcome
  "How a check went."
  [:map
   [:status [:enum :passed :failed]]
   [:exit [:maybe :int]]
   [:seconds :double]
   [:said [:maybe :string]]
   [:output {:optional true} t/Lines]])

(def Result
  "How a check went, the command it ran and when it started."
  [:map
   [:status [:enum :passed :failed]]
   [:exit [:maybe :int]]
   [:seconds :double]
   [:said [:maybe :string]]
   [:output {:optional true} t/Lines]
   [:command t/Command]
   [:started :string]])

(def Results [:map-of :keyword Result])

(def ChecksOptions
  [:map
   [:checks {:optional true} [:maybe [:sequential Check]]]
   [:file {:optional true} [:maybe :string]]
   [:only {:optional true} Only]])

(def ReportOptions
  [:map
   [:checks [:sequential Check]]
   [:results [:maybe Results]]
   [:only {:optional true} Only]])

(def Row
  "A check's line in the report."
  [:map
   [:check [:or :string :keyword]]
   [:result [:enum "passed" "failed" "skipped" "not run"]]
   [:seconds [:maybe :double]]
   [:said [:maybe :string]]])
