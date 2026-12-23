(ns fun-bucket.checks.core
  "Checks as buckets: a list of commands run one by one, and how they went. Options: see docs/checks.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.checks.impl.plan :as plan]
            [fun-bucket.checks.impl.report :as report]
            [fun-bucket.checks.impl.running :as running]
            [fun-bucket.checks.impl.types :as types]))

(defn check
  "The checks that would run: :checks (or those of the EDN :file), only those of :only when given."
  {:malli/schema [:=> [:cat (t/options types/ChecksOptions)] (t/bucket-of [:vector types/Check])]}
  [& args]
  (plan/chosen (input/options "checks/check" #{:checks :file :only} args)))

(defn run
  "Runs the checks, each even after one failed; their results by id (the value, failed or not)."
  {:malli/schema [:=> [:cat (t/options types/ChecksOptions)] (t/bucket-of types/Results)]}
  [& args]
  (running/run (input/options "checks/run" #{:checks :file :only} args)))

(defn table
  "The :results of the :checks as a Markdown table."
  {:malli/schema [:=> [:cat (t/options types/ReportOptions)] (t/bucket-of :string)]}
  [& args]
  (report/table (input/options "checks/table" #{:checks :results :only} args)))

(defn report
  "Logs each check's row; whether all passed (those :only leaves out are skipped), failed when one didn't."
  {:malli/schema [:=> [:cat (t/options types/ReportOptions)] (t/bucket-of :boolean)]}
  [& args]
  (report/report (input/options "checks/report" #{:checks :results :only} args)))
