(ns fun-bucket.-base.input.core
  "What a call was given: its keyword options and the environment."
  (:require [bucket.opts :as opts]))

(defn options
  "The keyword args of public function `fn-name` as a map; unknown keys throw."
  {:trace :detail}
  [fn-name allowed args]
  (->> args
       (opts/keyword-args fn-name)
       (opts/check! fn-name allowed)))

(defn environment
  "Tests replace it. Kept out of traces: it reads secrets."
  {:trace false}
  [name]
  (System/getenv name))
