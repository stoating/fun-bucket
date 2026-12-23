(ns fun-bucket.cli.impl.help
  "fb's help: every command, or one command's options."
  (:require [babashka.cli :as cli]
            [clojure.string :as str]
            [fun-bucket.cli.impl.commands :as commands]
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

(defn command-help
  [command]
  (str/join "\n" [(str "fb " (commands/command-name command) ": " (:doc command))
                  ""
                  (str "Usage: fb " (commands/command-name command) " [options]")
                  ""
                  (cli/format-opts {:spec (:spec command)})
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
