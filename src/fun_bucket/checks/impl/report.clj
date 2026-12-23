(ns fun-bucket.checks.impl.report
  "How the checks went: one row each, as log entries and a Markdown table; failed when one failed or didn't run."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.checks.impl.plan :as plan]
            [fun-bucket.checks.impl.types :as types]))

(defn- cell
  {:malli/schema [:=> [:cat :any] :string]}
  [x]
  (-> (str x)
      (str/replace "|" "\\|")
      (str/replace "\n" " ")))

(defn- skipped?
  {:malli/schema [:=> [:cat [:set :keyword] :keyword] :boolean]}
  [only id]
  (boolean (and (seq only) (not (contains? only id)))))

(defn rows
  "One row per check: {:check (its name, else its id) :result (passed, failed, skipped or not run) :seconds :said}."
  {:trace :detail
   :malli/schema [:=> [:cat types/ReportOptions] [:vector types/Row]]}
  [{:keys [checks results only]}]
  (let [only (plan/ids only)]
    (mapv (fn [{:keys [id name]}]
            (let [{:keys [status seconds said]} (get results id)]
              {:check (or name id)
               :result (cond status (clojure.core/name status) (skipped? only id) "skipped" :else "not run")
               :seconds seconds
               :said said}))
          checks)))

(defn table
  {:malli/schema [:=> [:cat types/ReportOptions] (t/bucket-of :string)]}
  [options]
  (b/grab (->> (rows options)
               (map (fn [{:keys [check result seconds said]}]
                      (str "| " (cell check) " | " (cell result)
                           " | " (if seconds (str seconds "s") "") " | " (cell said) " |")))
               (concat ["| check | result | time | last line |"
                        "|---|---|---|---|"])
               (str/join "\n"))))

(defn report
  {:malli/schema [:=> [:cat types/ReportOptions] (t/bucket-of :boolean)]}
  [options]
  (let [all (rows options)
        bad (remove (fn [{:keys [result]}] (#{"passed" "skipped"} result)) all)
        logged (reduce (fn [bucket row]
                         (log/log bucket row :level (if (#{"passed" "skipped"} (:result row)) :info :error)))
                       (b/grab (empty? bad))
                       all)]
    (if (seq bad)
      (-> (apply b/fail logged (map (fn [{:keys [check result]}]
                                      (str "check " check (if (= "failed" result) " failed" " did not run")))
                                    bad))
          (assoc :value false))
      logged)))
