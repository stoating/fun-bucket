(ns fun-bucket.github.impl.actions
  "GitHub Actions, from inside a run: a step's outputs and the run's summary (the files the runner names), and
   where the run is."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.types :as types]))

(defn output-text
  "`outputs` as lines for GITHUB_OUTPUT, each value between delimiters, so no value can end its own or start another."
  {:trace :detail
   :malli/schema [:=> [:cat types/Outputs] :string]}
  [outputs]
  (->> outputs
       (map (fn [[k v]]
              (let [delimiter (str "fb_" (java.util.UUID/randomUUID))]
                (str (name k) "<<" delimiter "\n" v "\n" delimiter "\n"))))
       (apply str)))

(defn- name-problem
  {:malli/schema [:=> [:cat types/Outputs] [:maybe :string]]}
  [outputs]
  (when-let [bad (seq (remove (fn [k] (re-matches #"[A-Za-z_][A-Za-z0-9_-]*" (name k))) (keys outputs)))]
    (str "github/set-output: output names are letters, digits, _ and -, got " (str/join ", " (map pr-str bad)))))

(defn- appended
  {:malli/schema [:=> [:cat :string :string :string :map] (t/bucket-of [:maybe :string])]}
  [variable what text logged]
  (let [file (input/environment variable)]
    (if-not file
      (log/log (b/grab nil) {:not-written what :because (str variable " is not set: not running on GitHub Actions")})
      (let [[_ failure] (type/attempt (fn [] (spit file text :append true)))]
        (if failure
          (b/fail (b/grab nil) {:message (str "could not write the " what " to " file ": " (ex-message failure))
                                :exception failure})
          (log/log (b/grab file) logged))))))

(defn set-output
  {:malli/schema [:=> [:cat types/OutputOptions] (t/bucket-of [:maybe :string])]}
  [{:keys [outputs name value]}]
  (let [outputs (cond-> (or outputs {}) name (assoc name value))]
    (if-let [problem (or (when (empty? outputs) "github/set-output: give :outputs, or :name and :value")
                         (name-problem outputs))]
      (b/fail (b/grab nil) problem)
      (appended "GITHUB_OUTPUT" "step outputs" (output-text outputs) {:outputs (vec (sort (map clojure.core/name (keys outputs))))}))))

(defn add-summary
  {:malli/schema [:=> [:cat types/SummaryOptions] (t/bucket-of [:maybe :string])]}
  [{:keys [text]}]
  (if-not (string? text)
    (b/fail (b/grab nil) "github/add-summary: give the :text, Markdown")
    (appended "GITHUB_STEP_SUMMARY" "run summary" (str text "\n") {:summary-lines (count (str/split-lines text))})))

(defn- local-head
  {:malli/schema [:=> [:cat] [:maybe :string]]}
  []
  (-> (program/run ["git" "rev-parse" "HEAD"] nil) :value first))

(defn run-info
  {:malli/schema [:=> [:cat :map] (t/bucket-of types/RunInfo)]}
  [_]
  (let [env input/environment
        sha (or (env "GITHUB_SHA") (local-head))
        run-id (env "GITHUB_RUN_ID")]
    (b/grab (->> (merge {:repository (or (env "GITHUB_REPOSITORY") "local")
                         :sha sha
                         :short-sha (when sha (subs sha 0 (min 7 (count sha))))
                         :bb (System/getProperty "babashka.version")
                         :java (System/getProperty "java.version")}
                        (when run-id
                          {:run-id run-id
                           :attempt (env "GITHUB_RUN_ATTEMPT")
                           :url (str (env "GITHUB_SERVER_URL") "/" (env "GITHUB_REPOSITORY") "/actions/runs/" run-id)
                           :workflow (env "GITHUB_WORKFLOW")
                           :job (env "GITHUB_JOB")
                           :ref (env "GITHUB_REF_NAME")
                           :runner-os (env "RUNNER_OS")}))
                 (remove (fn [[_ v]] (nil? v)))
                 (into {})))))
