(ns fun-bucket.-base.secret.impl.reference
  "\"source:key\" references to a secret."
  (:require [clojure.string :as str]))

(def programs
  "Each source and the program it reads with (env needs none)."
  {:env nil
   :git-credential "git"
   :keyring "secret-tool"
   :keychain "security"
   :windows "powershell.exe"})

(def sources (set (keys programs)))

(defn parse
  "{:source :key} from \"source:key\" (or such a map), or {:problem message}."
  {:malli/schema [:=> [:cat :any] [:or [:map [:source :keyword] [:key :string]] [:map [:problem :string]]]]}
  [reference]
  (let [[source-name key] (if (map? reference)
                            [(some-> (:source reference) name) (:key reference)]
                            (str/split (str reference) #":" 2))
        source (some-> source-name keyword)]
    (cond
      (not (contains? sources source))
      {:problem (str "unknown secret source in " (pr-str reference) "; the sources are "
                     (str/join ", " (sort (map name sources))) ", as source:key")}

      (str/blank? key)
      {:problem (str "no key in " (pr-str reference) ", as source:key")}

      :else
      {:source source :key key})))

(defn text
  {:trace :detail
   :malli/schema [:=> [:cat [:map [:source :keyword] [:key :string]]] :string]}
  [{:keys [source key]}]
  (str (name source) ":" key))
