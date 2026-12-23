(ns fun-bucket.checks.impl.plan
  "Which checks run: each an :id and a :run (a program and its args), those of :only when given."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.edn.core :as data]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.checks.impl.types :as types]))

(defn- check-problem
  {:malli/schema [:=> [:cat :any] [:maybe :string]]}
  [{:keys [id run] :as check}]
  (cond
    (not (keyword? id))
    (str "a check needs an :id keyword: " (pr-str check))

    (not (and (vector? run) (seq run) (every? string? run)))
    (str "check " id ": :run must be a vector of strings, the program and its args")))

(defn problems
  "What is wrong with `checks`, as messages; none when they can run."
  {:trace :detail
   :malli/schema [:=> [:cat :any] [:vector :string]]}
  [checks]
  (if-not (and (vector? checks) (seq checks))
    ["give the :checks, a vector of {:id :name :run [program & args]}"]
    (let [repeated (->> checks (map :id) frequencies (keep (fn [[id n]] (when (> n 1) id))))]
      (vec (concat (keep check-problem checks)
                   (map (fn [id] (str "check " id " is there more than once")) repeated))))))

(defn ids
  "`only` as keywords: :jvm, \"jvm\" or \":jvm\"."
  {:trace :detail
   :malli/schema [:=> [:cat types/Only] [:set :keyword]]}
  [only]
  (set (map (fn [id] (if (keyword? id) id (keyword (str/replace (str id) #"^:" "")))) only)))

(defn- from-file
  {:malli/schema [:=> [:cat types/ChecksOptions] t/Bucket]}
  [{:keys [checks file]}]
  (if (and file (nil? checks))
    (b/stir-in (data/read-edn {:path file}) :checks)
    (b/grab checks)))

(defn chosen
  "A bucket of the checks to run, in order: all of them, or those of :only; failed when they can't run, or :only
   names a check there isn't."
  {:malli/schema [:=> [:cat types/ChecksOptions] (t/bucket-of [:vector types/Check])]}
  [{:keys [only] :as options}]
  (b/pass (from-file options)
          (fn [checks]
            (let [wanted (ids only)
                  found (problems checks)
                  unknown (when (empty? found) (remove (set (map :id checks)) wanted))]
              (cond
                (seq found)   (apply b/fail (b/grab nil) found)
                (seq unknown) (b/fail (b/grab nil) (str "no check " (str/join ", " unknown)))
                :else         (b/grab (vec (if (seq wanted) (filter (comp wanted :id) checks) checks))))))))
