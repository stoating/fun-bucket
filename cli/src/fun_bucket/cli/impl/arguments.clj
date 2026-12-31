(ns fun-bucket.cli.impl.arguments
  "A command's arguments, with fb's own options, parsed into a bucket."
  (:require [babashka.cli :as cli]
            [bucket :as b]
            [bucket.core.type :as type]
            [fun-bucket.cli.impl.commands :as commands]
            [fun-bucket.cli.impl.options :as options]))

(defn- args->opts
  [command]
  (let [targets (:args->opts command)]
    (if (map? targets)
      (concat (:first targets) (repeat (:rest targets)))
      targets)))

(defn- split-dashes
  "The args before --, and those after it when the row takes them (:after-dashes); otherwise all of them."
  [command args]
  (let [[before after] (split-with (fn [arg] (not= "--" arg)) args)]
    (if (:after-dashes command)
      [before (vec (rest after))]
      [args nil])))

(defn parse
  [command args]
  (let [spec (merge (:spec command) options/fb-spec)
        [before after] (split-dashes command args)
        [parsed failure] (type/attempt (fn []
                                         (cli/parse-opts before {:spec spec
                                                                 :args->opts (args->opts command)
                                                                 :restrict (keys spec)})))]
    (cond
      failure (b/fail (b/grab nil) (str "fb " (commands/command-name command) ": " (ex-message failure)))
      (seq after) (b/grab (assoc parsed (:after-dashes command) after))
      :else (b/grab parsed))))
