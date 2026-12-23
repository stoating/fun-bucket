(ns fun-bucket.secret.core
  "The `fb secret` commands, over _base secret. Usage: see docs/secrets.md."
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.secret.core :as base-secret]
            [fun-bucket.-base.secret.impl.reference :as reference]))

(defn check
  "Whether the secret :reference names can be read, without showing it."
  [& args]
  (let [{:keys [reference]} (input/options "secret/check" #{:reference} args)]
    (b/stir-in (base-secret/lookup reference)
               (fn [found]
                 {:found true
                  :length (count (secret/reveal found))}))))

(defn- source-entry [[source program-name]]
  [source (if program-name
            {:program program-name :installed (program/installed? program-name)}
            {:program nil :installed true})])

(defn sources
  "Each source, the program it reads with, and whether that is installed here."
  [& args]
  (input/options "secret/sources" #{} args)
  (b/grab (->> reference/programs
               (map source-entry)
               (into (sorted-map)))))
