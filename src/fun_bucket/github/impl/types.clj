(ns fun-bucket.github.impl.types
  "The GitHub tool's types: its options, and what a run's info holds."
  (:require [fun-bucket.-base.types.core :as t]))

(def Access
  "How a call reaches GitHub: the token (or where to read it) and the API's address."
  [:map
   [:token {:optional true} [:maybe t/Token]]
   [:credential-source {:optional true} [:maybe t/Reference]]
   [:api-url {:optional true} [:maybe :string]]])

(def RequestOptions
  [:map
   [:token {:optional true} [:maybe t/Token]]
   [:credential-source {:optional true} [:maybe t/Reference]]
   [:api-url {:optional true} [:maybe :string]]
   [:body {:optional true} :any]
   [:query {:optional true} [:maybe [:map-of [:or :keyword :string] :any]]]])

(def ApiOptions
  [:map
   [:path {:optional true} [:maybe :string]]
   [:method {:optional true} [:maybe :string]]
   [:body {:optional true} [:maybe :string]]
   [:token {:optional true} [:maybe t/Token]]
   [:credential-source {:optional true} [:maybe t/Reference]]
   [:api-url {:optional true} [:maybe :string]]])

(def IssueOptions
  [:map
   [:title {:optional true} [:maybe :string]]
   [:body {:optional true} [:maybe :string]]
   [:labels {:optional true} [:maybe [:sequential :string]]]
   [:assignees {:optional true} [:maybe [:sequential :string]]]
   [:repo {:optional true} [:maybe :string]]
   [:token {:optional true} [:maybe t/Token]]
   [:credential-source {:optional true} [:maybe t/Reference]]
   [:api-url {:optional true} [:maybe :string]]])

(def Issue
  "An issue opened."
  [:map [:number :int] [:title :string] [:state :string] [:url :string]])

(def OutputName [:or :keyword :string])

(def Outputs [:map-of OutputName :any])

(def OutputOptions
  [:map
   [:outputs {:optional true} [:maybe Outputs]]
   [:name {:optional true} OutputName]
   [:value {:optional true} :any]])

(def SummaryOptions [:map [:text :string]])

(def RunInfo
  "Where this runs; the run's fields only on GitHub Actions."
  [:map
   [:repository :string]
   [:sha {:optional true} :string]
   [:short-sha {:optional true} :string]
   [:bb {:optional true} :string]
   [:java {:optional true} :string]
   [:run-id {:optional true} :string]
   [:attempt {:optional true} :string]
   [:url {:optional true} :string]
   [:workflow {:optional true} :string]
   [:job {:optional true} :string]
   [:ref {:optional true} :string]
   [:runner-os {:optional true} :string]])
