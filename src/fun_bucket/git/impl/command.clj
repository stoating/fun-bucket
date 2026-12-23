(ns fun-bucket.git.impl.command
  "Running git."
  (:require [fun-bucket.-base.program.core :as program]))

(defn run
  "Runs git in `dir` with the args of all `arg-groups` (nil groups are skipped)."
  [dir & arg-groups]
  (program/run (into ["git"] (apply concat arg-groups)) dir))
