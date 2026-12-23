(ns fun-bucket.git.impl.changes
  "git add and git diff."
  (:require [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.git.impl.command :as command]
            [fun-bucket.git.impl.types :as types]))

(defn add
  {:malli/schema [:=> [:cat types/AddOptions] (t/bucket-of t/Lines)]}
  [{:keys [paths all update dir]}]
  (command/run dir
               ["add"]
               (program/flag all "--all")
               (program/flag update "--update")
               (program/after-dashes paths)))

(defn diff
  {:malli/schema [:=> [:cat types/DiffOptions] (t/bucket-of t/Lines)]}
  [{:keys [staged stat name-only name-status paths dir]}]
  (command/run dir
               ["diff"]
               (program/flag staged "--staged")
               (program/flag stat "--stat")
               (program/flag name-only "--name-only")
               (program/flag name-status "--name-status")
               (program/after-dashes paths)))
