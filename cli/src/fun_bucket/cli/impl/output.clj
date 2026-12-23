(ns fun-bucket.cli.impl.output
  "What fb prints and writes of a run: bucket.spouts/spill with fb's output options."
  (:require [bucket.error :as error]
            [bucket.log :as log]
            [bucket.spouts :as spouts]
            [fun-bucket.cli.impl.tracing :as tracing]))

(def ^:private path-names
  {:out-dir :dir
   :out-name :name
   :timestamp :timestamp?})

(defn log-fn
  "What spill prints of the logs at a trace `level`, with --trace-lines
   `lines` and --spacing `spacing` (nil: 4): never the skipped steps (a
   failure says why already)."
  [level lines spacing]
  (log/pipeline (log/without :skip)
                (log/standard :limits (tracing/trace-limits level lines)
                              :spacing (or spacing 4))))

(defn error-fn
  "What spill prints of the errors, with --stack-frames `stack-frames` (a
   number or \"all\"; nil: 5)."
  [stack-frames]
  (error/standard :max-frames (cond
                                (= "all" stack-frames) :all
                                (nil? stack-frames) 5
                                :else stack-frames)))

(defn path-options
  "spouts/path's options for --out-dir, --out-name and --timestamp, as given."
  [output]
  (->> path-names
       (keep (fn [[fb-name path-name]]
               (let [value (get output fb-name)]
                 (when (some? value) [path-name value]))))
       (into {})))

(defn spill-options
  "spill's options for fb's output options: the logs, errors and value on
   screen and no files unless told otherwise."
  [output]
  {:stdout {:parts (or (:stdout output) [:logs :errors :value])
            :format (or (:stdout-format output) :text)}
   :file {:parts (or (:file output) [])
          :format (or (:file-format output) :json-lines)
          :path (apply spouts/path (mapcat identity (path-options output)))}
   :log-fn (log-fn (tracing/trace-level output) (:trace-lines output) (:spacing output))
   :error-fn (error-fn (:stack-frames output))})

(defn spill!
  [bucket output]
  (apply spouts/spill bucket (mapcat identity (spill-options output))))
