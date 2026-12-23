(ns fun-bucket.cli.impl.tracing
  "--trace: which functions a run records, and how much of each call."
  (:require [bucket :as b]
            [bucket.record :as record]
            [clojure.string :as str]))

(defn trace-level
  "nil when untraced; --trace alone, or traces listed in --stdout or --file alone, is :steps."
  [options]
  (let [trace (:trace options)]
    (cond
      (string? trace) (keyword trace)
      (true? trace) :steps
      (false? trace) nil
      (some #{:traces} (concat (:stdout options) (:file options))) :steps)))

(defn- library-root
  [tool-symbol]
  (first (str/split (namespace tool-symbol) #"\.")))

(defn- in-library?
  [root a-namespace]
  (let [namespace-name (str (ns-name a-namespace))]
    (or (= root namespace-name)
        (str/starts-with? namespace-name (str root ".")))))

(defn- types?
  "A namespace of types: schemas, read when a namespace loads, never called in a run."
  [a-namespace]
  (boolean (re-find #"\.types(\.core)?$" (str (ns-name a-namespace)))))

(defn- library-requires
  [root a-namespace]
  (->> (ns-aliases a-namespace)
       vals
       (filter (partial in-library? root))
       (remove types?)))

(defn traced-namespaces
  "The tool's namespace and the library namespaces it requires, not others sharing the name."
  [tool-symbol]
  (let [root (library-root tool-symbol)]
    (loop [found #{}
           pending [(the-ns (symbol (namespace tool-symbol)))]]
      (if (empty? pending)
        (sort-by str found)
        (let [new-ones (remove found pending)]
          (recur (into found new-ones)
                 (mapcat (partial library-requires root) new-ones)))))))

(defn- traceable?
  "Every function at level :all; at :steps and :calls, only public ones not marked {:trace :detail}."
  [level a-var]
  (let [{:keys [macro trace private]} (meta a-var)]
    (and (fn? @a-var)
         (not macro)
         (not (false? trace))
         (or (= :all level)
             (and (not private)
                  (not= :detail trace))))))

(defn traced-vars
  [level tool-symbol]
  (->> (traced-namespaces tool-symbol)
       (mapcat (comp vals ns-interns))
       (filter (partial traceable? level))
       (sort-by str)))

(defn record-fn
  "What a traced run records of each call at a trace `level`: at :calls, no
   args or returns."
  [level]
  (let [values? (not= :calls level)]
    (record/standard :args? values? :return? values?)))

(defn traced-call
  "Calls `tool` with `args`, recording the calls of its library at `level`."
  [level tool-symbol tool args]
  (b/with-tracing (traced-vars level tool-symbol)
    (fn [] (apply b/fill {:record-fn (record-fn level)} tool args))))

(def level-limits
  "The limits of each trace level's args: and returning: lines."
  {:steps {:args {:max-lines 8}
           :return {:max-depth 3 :max-lines 4}}})

(defn trace-limits
  "The limits for a trace `level`, with --trace-lines `lines` (nil: the level's own)."
  [level lines]
  (let [cut (cond
              (nil? lines) {}
              (= "all" lines) {:max-lines nil :max-depth nil}
              :else {:max-lines lines})]
    (-> (get level-limits level {:args {} :return {}})
        (update :args merge cut)
        (update :return merge cut))))
