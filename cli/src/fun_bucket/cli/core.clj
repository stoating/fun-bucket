(ns fun-bucket.cli.core
  "fb: runs the command rows of commands.edn; loads a tool only when its command runs."
  (:require [bucket :as b]
            [fun-bucket.cli.impl.arguments :as arguments]
            [fun-bucket.cli.impl.commands :as commands]
            [fun-bucket.cli.impl.help :as help]
            [fun-bucket.cli.impl.needs :as needs]
            [fun-bucket.cli.impl.options :as options]
            [fun-bucket.cli.impl.output :as output]
            [fun-bucket.cli.impl.tracing :as tracing]))

(defn- when-needs-met
  [command parsed]
  (b/pass (needs/check-needs (:needs command))
          (fn [_] (b/grab parsed))))

(defn- call-tool
  [command parsed]
  (let [tool (requiring-resolve (:fn command))
        args (mapcat identity (options/tool-options parsed))]
    (if-let [level (tracing/trace-level parsed)]
      (tracing/traced-call level (:fn command) tool args)
      (apply tool args))))

(defn run
  "[bucket output-options], without printing or exiting."
  [commands args]
  (let [command (commands/find-command commands args)
        parsed (arguments/parse command (drop (count (:cmds command)) args))]
    [(-> parsed
         (b/pass (partial when-needs-met command))
         (b/pass (partial call-tool command)))
     (options/output-options (:value parsed))]))

(defn -main [& args]
  (let [all-commands (commands/commands)]
    (if-let [{:keys [text exit]} (help/help all-commands args)]
      (do (println text)
          (System/exit exit))
      (let [[bucket output-options] (run all-commands args)]
        (output/spill! bucket output-options)
        (System/exit (if (b/failed? bucket) 1 0))))))
