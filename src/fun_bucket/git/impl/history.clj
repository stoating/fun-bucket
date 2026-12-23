(ns fun-bucket.git.impl.history
  "git commit and git push."
  (:require [fun-bucket.-base.program.core :as program]
            [fun-bucket.git.impl.command :as command]))

(defn message-args
  {:trace :detail}
  [message]
  (->> (if (sequential? message) message [message])
       (remove nil?)
       (mapcat (fn [paragraph] ["-m" paragraph]))))

(defn commit
  [{:keys [message all amend allow-empty author dir]}]
  (command/run dir
               ["commit"]
               (message-args message)
               (program/flag all "--all")
               (program/flag amend "--amend")
               (program/flag allow-empty "--allow-empty")
               (program/option "--author" author)))

(defn push
  [{:keys [remote branch set-upstream force-with-lease force tags dry-run dir]}]
  (command/run dir
               ["push"]
               (program/flag set-upstream "--set-upstream")
               (program/flag force-with-lease "--force-with-lease")
               (program/flag force "--force")
               (program/flag tags "--tags")
               (program/flag dry-run "--dry-run")
               (when remote [remote])
               (when (and remote branch) [branch])))
