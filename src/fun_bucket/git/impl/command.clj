(ns fun-bucket.git.impl.command
  "Running git."
  (:require [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]))

(defn run
  "Runs git in `dir` with the args of all `arg-groups` (nil groups are skipped)."
  {:malli/schema [:=> [:cat t/Dir [:* [:maybe [:sequential :string]]]] (t/bucket-of t/Lines)]}
  [dir & arg-groups]
  (program/run (into ["git"] (apply concat arg-groups)) dir))
