(ns fun-bucket.checks.impl.running
  "Running checks: each one's program, how it went, on to the last even when one fails."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.checks.impl.plan :as plan]
            [fun-bucket.checks.impl.types :as types]))

(def output-kept
  "How many of a failed check's last output lines its result keeps (the log has them all)."
  30)

(defn- seconds-since
  {:malli/schema [:=> [:cat :int] :double]}
  [started]
  (-> (- (System/nanoTime) started)
      (/ 1e8)
      Math/round
      (/ 10.0)))

(defn- last-line
  {:malli/schema [:=> [:cat [:maybe :string]] [:maybe :string]]}
  [text]
  (->> (program/output-lines text)
       (remove str/blank?)
       last))

(defn outcome
  "A check's result from program/run's bucket `ran`: :passed or :failed, the exit, the time, its last line; when it
   failed, the last lines of its output too."
  {:trace :detail
   :malli/schema [:=> [:cat t/Bucket :double] types/Outcome]}
  [ran seconds]
  (if (b/failed? ran)
    (let [{:keys [exit out err message]} (first (:errors ran))
          lines (->> (concat (program/output-lines out) (program/output-lines err)) (remove str/blank?))]
      (cond-> {:status :failed
               :exit exit
               :seconds seconds
               :said (or (last-line err) (last-line out) message)}
        (seq lines) (assoc :output (vec (take-last output-kept lines)))))
    {:status :passed
     :exit 0
     :seconds seconds
     :said (->> (:value ran) (remove str/blank?) last)}))

(defn run-check
  "Runs one check: a bucket of its result (logged; an error, with all it printed, when it failed)."
  {:malli/schema [:=> [:cat types/Check] (t/bucket-of types/Result)]}
  [{:keys [id name run]}]
  (let [started (System/nanoTime)
        started-at (str (java.time.Instant/now))
        ran (program/run run nil)
        result (assoc (outcome ran (seconds-since started)) :command run :started started-at)
        logged (log/log (b/grab result) (merge {:check id} (select-keys result [:status :exit :seconds :said]))
                        :level (if (= :passed (:status result)) :info :error))]
    (if (= :passed (:status result))
      logged
      (let [{:keys [out err]} (first (:errors ran))
            printed (reduce log/log logged (concat (program/output-lines out) (program/output-lines err)))]
        ;; failed, its result kept: the result is what to report
        (assoc (b/fail printed (str "check " (or name id) " failed: " (:said result))) :value result)))))

(defn run
  {:malli/schema [:=> [:cat types/ChecksOptions] (t/bucket-of types/Results)]}
  [options]
  (b/pass (plan/chosen options)
          (fn [checks]
            (let [ran (mapv (fn [check] [(:id check) (run-check check)]) checks)
                  results (into {} (map (fn [[id bucket]] [id (:value bucket)]) ran))
                  failed (vec (keep (fn [{:keys [id]}] (when (= :failed (get-in results [id :status])) id)) checks))]
              ;; the results stay the value when a check failed: they are what to report
              (-> (b/grab results
                          :logs (vec (mapcat (comp :logs second) ran))
                          :errors (vec (mapcat (comp :errors second) ran)))
                  (log/log {:ran (count ran) :failed failed}))))))
