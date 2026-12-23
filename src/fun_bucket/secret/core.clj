(ns fun-bucket.secret.core
  "Secrets as buckets: whether one can be read, and which sources work here. The command line: docs/secrets.md."
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.secret.core :as base-secret]
            [fun-bucket.-base.secret.impl.reference :as reference]
            [fun-bucket.-base.types.core :as t]))

(defn check
  "Whether the secret :reference names can be read, without showing it.

   Options:
   - :reference  Where it is, as \"source:key\" (required)

   Returns: a bucket of [:map [:found :boolean] [:length :int]]

   Types:
   ```clojure
   ;; options
   [:map [:reference Reference]]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]
   ```"
  {:malli/schema [:=> [:cat (t/options [:map
                                         [:reference {:description "Where it is, as \"source:key\""}
                                          t/Reference]])]
                  (t/bucket-of [:map [:found :boolean] [:length :int]])]}
  [& args]
  (let [{:keys [reference]} (input/options "secret/check" #{:reference} args)]
    (b/stir-in (base-secret/lookup reference)
               (fn [found]
                 {:found true
                  :length (count (secret/reveal found))}))))

(defn- source-entry
  {:malli/schema [:=> [:cat [:tuple :keyword [:maybe :string]]] [:tuple :keyword [:map [:program [:maybe :string]] [:installed :boolean]]]]} [[source program-name]]
  [source (if program-name
            {:program program-name :installed (program/installed? program-name)}
            {:program nil :installed true})])

(defn sources
  "Each source, the program it reads with, and whether that is installed here.

   Options:
   none

   Returns: a bucket of [:map-of :keyword [:map [:program [:maybe :string]] [:installed :boolean]]]"
  {:malli/schema [:=> [:cat (t/options [:map])] (t/bucket-of [:map-of :keyword [:map [:program [:maybe :string]] [:installed :boolean]]])]}
  [& args]
  (input/options "secret/sources" #{} args)
  (b/grab (->> reference/programs
               (map source-entry)
               (into (sorted-map)))))
