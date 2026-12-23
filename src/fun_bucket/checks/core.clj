(ns fun-bucket.checks.core
  "Checks as buckets: a list of commands run one by one, and how they went. The command line: docs/checks.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.checks.impl.plan :as plan]
            [fun-bucket.checks.impl.report :as report]
            [fun-bucket.checks.impl.running :as running]
            [fun-bucket.checks.impl.types :as types]))

(defn check
  "The checks that would run: :checks (or those of the EDN :file), only those of :only when given.

   Options:
   - :checks  The checks
   - :file    An EDN file holding {:checks [...]}, instead of :checks
   - :only    The ids of the checks to run (default: all)

   Returns: a bucket of [:vector Check]

   Types:
   ```clojure
   ;; ChecksOptions
   [:map
    [:checks {:optional true} [:maybe [:sequential Check]]]
    [:file {:optional true} [:maybe :string]]
    [:only {:optional true} Only]]

   ;; Check
   [:map [:id :keyword] [:name {:optional true} [:maybe :string]] [:run [:vector :string]]]

   ;; Only
   [:maybe [:sequential [:or :keyword :string]]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/ChecksOptions)] (t/bucket-of [:vector types/Check])]}
  [& args]
  (plan/chosen (input/options "checks/check" #{:checks :file :only} args)))

(defn run
  "Runs the checks, each even after one failed; their results by id (the value, failed or not).

   Options:
   - :checks  The checks
   - :file    An EDN file holding {:checks [...]}, instead of :checks
   - :only    The ids of the checks to run (default: all)

   Returns: a bucket of Results

   Types:
   ```clojure
   ;; ChecksOptions
   [:map
    [:checks {:optional true} [:maybe [:sequential Check]]]
    [:file {:optional true} [:maybe :string]]
    [:only {:optional true} Only]]

   ;; Check
   [:map [:id :keyword] [:name {:optional true} [:maybe :string]] [:run [:vector :string]]]

   ;; Only
   [:maybe [:sequential [:or :keyword :string]]]

   ;; Results
   [:map-of :keyword Result]

   ;; Result
   [:map
    [:status [:enum :passed :failed]]
    [:exit [:maybe :int]]
    [:seconds :double]
    [:said [:maybe :string]]
    [:output {:optional true} Lines]
    [:command Command]
    [:started :string]]

   ;; Lines
   [:sequential :string]

   ;; Command
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/ChecksOptions)] (t/bucket-of types/Results)]}
  [& args]
  (running/run (input/options "checks/run" #{:checks :file :only} args)))

(defn table
  "The :results of the :checks as a Markdown table.

   Options:
   - :checks   The checks (required)
   - :results  Their results, as run gives them (required)
   - :only     The ids of the checks that ran; the others are skipped

   Returns: a bucket of :string

   Types:
   ```clojure
   ;; ReportOptions
   [:map [:checks [:sequential Check]] [:results [:maybe Results]] [:only {:optional true} Only]]

   ;; Check
   [:map [:id :keyword] [:name {:optional true} [:maybe :string]] [:run [:vector :string]]]

   ;; Results
   [:map-of :keyword Result]

   ;; Only
   [:maybe [:sequential [:or :keyword :string]]]

   ;; Result
   [:map
    [:status [:enum :passed :failed]]
    [:exit [:maybe :int]]
    [:seconds :double]
    [:said [:maybe :string]]
    [:output {:optional true} Lines]
    [:command Command]
    [:started :string]]

   ;; Lines
   [:sequential :string]

   ;; Command
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/ReportOptions)] (t/bucket-of :string)]}
  [& args]
  (report/table (input/options "checks/table" #{:checks :results :only} args)))

(defn report
  "Logs each check's row; whether all passed (those :only leaves out are skipped), failed when one didn't.

   Options:
   - :checks   The checks (required)
   - :results  Their results, as run gives them (required)
   - :only     The ids of the checks that ran; the others are skipped

   Returns: a bucket of :boolean

   Types:
   ```clojure
   ;; ReportOptions
   [:map [:checks [:sequential Check]] [:results [:maybe Results]] [:only {:optional true} Only]]

   ;; Check
   [:map [:id :keyword] [:name {:optional true} [:maybe :string]] [:run [:vector :string]]]

   ;; Results
   [:map-of :keyword Result]

   ;; Only
   [:maybe [:sequential [:or :keyword :string]]]

   ;; Result
   [:map
    [:status [:enum :passed :failed]]
    [:exit [:maybe :int]]
    [:seconds :double]
    [:said [:maybe :string]]
    [:output {:optional true} Lines]
    [:command Command]
    [:started :string]]

   ;; Lines
   [:sequential :string]

   ;; Command
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/ReportOptions)] (t/bucket-of :boolean)]}
  [& args]
  (report/report (input/options "checks/report" #{:checks :results :only} args)))
