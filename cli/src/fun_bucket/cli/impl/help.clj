(ns fun-bucket.cli.impl.help
  "fb's help: every command, or one command's options."
  (:require [babashka.cli :as cli]
            [bucket :as b]
            [bucket.core.type :as type]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.cli.impl.commands :as commands]
            [fun-bucket.cli.impl.needs :as needs]
            [fun-bucket.cli.impl.options :as options]))

(defn- help-flag? [args]
  (some #{"--help" "-h" "help"} args))

(defn- command-line
  [width command]
  (str "  " (format (str "%-" width "s") (commands/command-name command)) "  " (:doc command)))

(defn- fb-options-help []
  (cli/format-opts {:spec options/fb-spec
                    :order options/fb-options-order}))

(defn overview
  [commands words]
  (let [shown (filter (partial commands/under? words) commands)
        width (apply max 0 (map (comp count commands/command-name) shown))]
    (str/join "\n" (concat ["fb: bucketed functions on the command line"
                            ""
                            "Usage: fb <command> [options]"
                            ""
                            "Commands:"]
                           (map (partial command-line width) shown)
                           [""
                            "Options of every command:"
                            (fb-options-help)
                            ""
                            "fb <command> --help shows a command's options."]))))

(defn- type-descriptions
  "Each option's :description in the type of the command's function: loaded once its libraries are added (as a
   run would), nothing when they can't be."
  [command]
  (if (b/failed? (needs/check-needs (select-keys (:needs command) [:deps])))
    {}
    (let [[tool failure] (type/attempt (fn [] (requiring-resolve (:fn command))))
          schema (when-not failure (some-> tool meta :malli/schema))]
      (if schema
        (t/option-descriptions schema)
        {}))))

(defn- with-desc
  [descriptions spec k option]
  (if (or (:desc option) (not (contains? descriptions k)))
    spec
    (assoc-in spec [k :desc] (get descriptions k))))

(defn described-spec
  "The command's :spec, an option without :desc taking its type's :description."
  [command]
  (let [spec (:spec command)]
    (reduce-kv (partial with-desc (type-descriptions command)) spec spec)))

(defn command-help
  [command]
  (str/join "\n" [(str "fb " (commands/command-name command) ": " (:doc command))
                  ""
                  (str "Usage: fb " (commands/command-name command) " [options]")
                  ""
                  (cli/format-opts {:spec (described-spec command)})
                  ""
                  "Options of every command:"
                  (fb-options-help)]))

(defn help
  "{:text :exit} when fb should print help instead of running a command, else nil."
  [commands args]
  (let [command (commands/find-command commands args)]
    (cond
      (and command (help-flag? args)) {:text (command-help command) :exit 0}
      command                         nil
      (or (empty? args)
          (help-flag? args))          {:text (overview commands []) :exit 0}
      :else                           {:text (overview commands (commands/known-words commands args)) :exit 1})))
