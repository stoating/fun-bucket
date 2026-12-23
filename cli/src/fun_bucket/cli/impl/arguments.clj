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
      (repeat (:rest targets))
      targets)))

(defn parse
  [command args]
  (let [spec (merge (:spec command) options/fb-spec)
        [parsed failure] (type/attempt (fn []
                                         (cli/parse-opts args {:spec spec
                                                               :args->opts (args->opts command)
                                                               :restrict (keys spec)})))]
    (if failure
      (b/fail (b/grab nil) (str "fb " (commands/command-name command) ": " (ex-message failure)))
      (b/grab parsed))))
