(ns fun-bucket.cli.impl.options
  "fb's own options, taken by every command, apart from the tool's."
  (:require [clojure.string :as str]))

(def parts
  "The parts of a bucket --stdout and --file list."
  #{:id :name :logs :meta :errors :value :bucket :traces})

(def formats
  #{:text :json-lines :ecs :otel})

(defn- one-of
  [choices]
  {:pred choices
   :ex-msg (fn [{:keys [option value]}]
             (str "--" (name option) " can't be " (name value) "; it takes "
                  (str/join ", " (sort (map name choices)))))})

(defn- part-list
  [text]
  (if (= "none" (str text))
    []
    (->> (str/split (str text) #",")
         (map str/trim)
         (remove str/blank?)
         (mapv keyword))))

(defn- parts-option
  [desc default-desc]
  {:desc (str desc ": parts separated by commas ("
              (str/join ", " (sort (map name parts))) "), or none; traces turns on --trace")
   :coerce part-list
   :validate {:pred (fn [chosen] (every? parts chosen))
              :ex-msg (fn [{:keys [option value]}]
                        (str "--" (name option) " can't list "
                             (str/join ", " (map name (remove parts value)))
                             "; it takes " (str/join ", " (sort (map name parts))) " or none"))}
   :default-desc default-desc})

(defn- format-option
  [desc default]
  {:desc (str desc ": text, json-lines, ecs (Elastic) or otel (OpenTelemetry logs)")
   :coerce :keyword
   :validate (one-of formats)
   :default-desc (name default)})

(def fb-spec
  "fb's own options, taken by every command: tracing, and bucket.spouts/spill's options."
  {:trace {:desc "Show the functions the command calls: steps (default: the main ones, short returns), calls (only --> and <--) or all (every function, in full)"
           :validate {:pred (fn [level] (contains? #{true false "steps" "calls" "all"} level))
                      :ex-msg (fn [{:keys [value]}]
                                (str "--trace can't be " value "; it takes steps, calls or all"))}}
   :stdout (parts-option "The parts printed on screen" "logs,errors,value")
   :file (parts-option "The parts written to files" "none")
   :stdout-format (format-option "How logs and errors are printed on screen" :text)
   :file-format (format-option "How logs and errors are written to files" :json-lines)
   :trace-lines {:desc "Lines of each args: and returning: in a trace: a number, or all to cut none (default: 8 and 4 with steps, 40 with all)"
                 :validate {:pred (fn [lines] (or (= "all" lines) (pos-int? lines)))
                            :ex-msg (fn [{:keys [value]}]
                                      (str "--trace-lines can't be " value "; it takes a number or all"))}}
   :out-dir {:desc "The directory for files (default: the current directory)"}
   :out-name {:desc "The base of the file names (default: the bucket's id)"}
   :timestamp {:desc "Start file names with a timestamp; --no-timestamp to leave it out"
               :coerce :boolean
               :default-desc "true"}
   :spacing {:desc "Spaces per nesting level in text logs"
             :coerce :long
             :default-desc "4"}
   :retry {:desc "Try the command again when it fails, up to this many more times (not for commands that must run once)"
           :coerce :long
           :default-desc "0, no retry"
           :validate {:pred nat-int?
                      :ex-msg (fn [{:keys [value]}] (str "--retry can't be " value "; it takes a number"))}}
   :retry-interval-ms {:desc "How long to wait between tries"
                       :coerce :long
                       :default-desc "2000"}
   :stack-frames {:desc "Lines of an error's stack trace shown: a number, or all"
                  :default 5
                  :validate {:pred (fn [frames] (or (= "all" frames) (nat-int? frames)))
                             :ex-msg (fn [{:keys [value]}]
                                       (str "--stack-frames can't be " value "; it takes a number or all"))}}})

(def fb-options-order
  "The order --help lists fb-spec in."
  [:trace :trace-lines :retry :retry-interval-ms :stdout :file :stdout-format :file-format
   :out-dir :out-name :timestamp :spacing :stack-frames])

(def retry-keys #{:retry :retry-interval-ms})

(defn output-options
  [options]
  (select-keys options (remove retry-keys (keys fb-spec))))

(defn retry-options
  "{:times :interval-ms} for _base retry, or nil without --retry."
  [options]
  (when (pos? (or (:retry options) 0))
    (cond-> {:times (:retry options)}
      (:retry-interval-ms options) (assoc :interval-ms (:retry-interval-ms options)))))

(defn tool-options
  [options]
  (->> (apply dissoc options (keys fb-spec))
       (remove (fn [[_ value]] (nil? value)))
       (into {})))
