(ns fun-bucket.cli.impl.commands
  "The command rows of commands.edn, and finding the one the arguments name."
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str]))

(def commands-index
  "fun_bucket/cli/commands.edn")

(defn- read-resource
  [path]
  (if-let [resource (io/resource path)]
    (edn/read-string (slurp resource))
    (throw (ex-info (str "fb: " path " is not on the classpath") {:path path}))))

(defn- group-commands
  [{word :word file :commands}]
  (->> (read-resource file)
       (mapv (fn [command] (update command :cmds (partial into [word]))))))

(defn commands
  []
  (->> (read-resource commands-index)
       (mapcat group-commands)
       vec))

(defn command-name [command]
  (str/join " " (:cmds command)))

(defn under?
  "Whether `command`'s words start with `words`."
  [words command]
  (= words (take (count words) (:cmds command))))

(defn- prefix? [words args]
  (= words (take (count words) args)))

(defn find-command
  [commands args]
  (->> commands
       (filter (fn [command] (prefix? (:cmds command) args)))
       (sort-by (fn [command] (count (:cmds command))))
       last))

(defn- leading-words
  [args]
  (take-while (fn [arg] (not (str/starts-with? arg "-"))) args))

(defn known-words
  "The longest start of the leading words that some command begins with."
  [commands args]
  (let [words (leading-words args)
        known? (fn [start] (some (partial under? start) commands))]
    (->> (range (count words) -1 -1)
         (map (fn [length] (take length words)))
         (filter known?)
         first)))
