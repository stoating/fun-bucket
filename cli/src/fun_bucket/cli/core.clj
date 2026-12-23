(ns fun-bucket.cli.core
  "fb: runs the command rows of commands.edn; loads a tool only when its command runs."
  (:require [babashka.cli :as cli]
            [babashka.deps :as deps]
            [babashka.fs :as fs]
            [bucket :as b]
            [bucket.core.type :as type]
            [bucket.error :as error]
            [bucket.log :as log]
            [bucket.record :as record]
            [bucket.spouts :as spouts]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str]))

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
   :stack-frames {:desc "Lines of an error's stack trace shown: a number, or all"
                  :default 5
                  :validate {:pred (fn [frames] (or (= "all" frames) (nat-int? frames)))
                             :ex-msg (fn [{:keys [value]}]
                                       (str "--stack-frames can't be " value "; it takes a number or all"))}}})

(def commands-index
  "fun_bucket/cli/commands.edn")

(defn- read-resource
  [path]
  (if-let [resource (io/resource path)]
    (edn/read-string (slurp resource))
    (throw (ex-info (str "fb: " path " is not on the classpath") {:path path}))))

(defn- group-commands
  [{word :word file :commands}]
  (->> (read-resource file)
       (mapv (fn [command] (update command :cmds (partial into [word]))))))

(defn commands
  []
  (->> (read-resource commands-index)
       (mapcat group-commands)
       vec))

(defn environment
  "Tests replace it."
  [name]
  (System/getenv name))

;;; finding the command

(defn- prefix? [words args]
  (= words (take (count words) args)))

(defn find-command
  [commands args]
  (->> commands
       (filter (fn [command] (prefix? (:cmds command) args)))
       (sort-by (fn [command] (count (:cmds command))))
       last))

(defn- help-flag? [args]
  (some #{"--help" "-h" "help"} args))

(defn- leading-words
  [args]
  (take-while (fn [arg] (not (str/starts-with? arg "-"))) args))

(defn- known-words
  [commands args]
  (let [words (leading-words args)
        known? (fn [start] (some (fn [command] (prefix? start (:cmds command))) commands))]
    (->> (range (count words) -1 -1)
         (map (fn [length] (take length words)))
         (filter known?)
         first)))

;;; help

(defn- command-name [command]
  (str/join " " (:cmds command)))

(defn- command-line
  [width command]
  (str "  " (format (str "%-" width "s") (command-name command)) "  " (:doc command)))

(def ^:private fb-options-order
  [:trace :trace-lines :stdout :file :stdout-format :file-format
   :out-dir :out-name :timestamp :spacing :stack-frames])

(defn- fb-options-help []
  (cli/format-opts {:spec fb-spec
                    :order fb-options-order}))

(defn overview
  [commands words]
  (let [shown (filter (fn [command] (prefix? words (:cmds command))) commands)
        width (apply max 0 (map (comp count command-name) shown))]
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
  (str/join "\n" [(str "fb " (command-name command) ": " (:doc command))
                  ""
                  (str "Usage: fb " (command-name command) " [options]")
                  ""
                  (cli/format-opts {:spec (:spec command)})
                  ""
                  "Options of every command:"
                  (fb-options-help)]))

(defn help
  "{:text :exit} when fb should print help instead of running a command, else nil."
  [commands args]
  (let [command (find-command commands args)]
    (cond
      (and command (help-flag? args)) {:text (command-help command) :exit 0}
      command                         nil
      (or (empty? args)
          (help-flag? args))          {:text (overview commands []) :exit 0}
      :else                           {:text (overview commands (known-words commands args)) :exit 1})))

;;; parsing

(defn- args->opts
  [command]
  (let [targets (:args->opts command)]
    (if (map? targets)
      (repeat (:rest targets))
      targets)))

(defn parse
  [command args]
  (let [spec (merge (:spec command) fb-spec)
        [parsed failure] (type/attempt (fn []
                                         (cli/parse-opts args {:spec spec
                                                               :args->opts (args->opts command)
                                                               :restrict (keys spec)})))]
    (if failure
      (b/fail (b/grab nil) (str "fb " (command-name command) ": " (ex-message failure)))
      (b/grab parsed))))

;;; needs

(defn- missing-env-errors [names]
  (->> names
       (remove environment)
       (map (fn [name] (str name " is not set")))))

(defn- missing-program-errors [names]
  (->> names
       (remove fs/which)
       (map (fn [name] (str name " is not installed (not found on PATH)")))))

(defn- add-libraries
  [deps]
  (if (empty? deps)
    (b/grab nil)
    (let [[_ failure] (type/attempt (fn [] (deps/add-deps {:deps deps})))]
      (if failure
        (b/fail (b/grab nil) (str "could not add the libraries " (str/join ", " (keys deps)) ": " (ex-message failure)))
        (log/debug (b/grab nil) (str "added " (str/join ", " (keys deps))))))))

(defn check-needs
  "Fails when an env var or program is missing; otherwise adds the libraries."
  [needs]
  (let [missing (concat (missing-env-errors (:env needs))
                        (missing-program-errors (:programs needs)))]
    (if (seq missing)
      (apply b/fail (b/grab nil) missing)
      (add-libraries (:deps needs)))))

;;; the tool's options

(defn- tool-options
  [options]
  (->> (apply dissoc options (keys fb-spec))
       (remove (fn [[_ value]] (nil? value)))
       (into {})))

(defn- when-needs-met
  [command options]
  (b/pass (check-needs (:needs command))
          (fn [_] (b/grab options))))

;;; tracing

(defn- library-root
  [tool-symbol]
  (first (str/split (namespace tool-symbol) #"\.")))

(defn- in-library?
  [root a-namespace]
  (let [namespace-name (str (ns-name a-namespace))]
    (or (= root namespace-name)
        (str/starts-with? namespace-name (str root ".")))))

(defn- library-requires
  [root a-namespace]
  (->> (ns-aliases a-namespace)
       vals
       (filter (partial in-library? root))))

(defn traced-namespaces
  "The tool's namespace and the library namespaces it requires, not others sharing the name."
  [tool-symbol]
  (let [root (library-root tool-symbol)]
    (loop [found #{}
           pending [(the-ns (symbol (namespace tool-symbol)))]]
      (if (empty? pending)
        (sort-by str found)
        (let [new-ones (remove found pending)]
          (recur (into found new-ones)
                 (mapcat (partial library-requires root) new-ones)))))))

(defn- traceable?
  "Every function at level :all; at :steps and :calls, only public ones not marked {:trace :detail}."
  [level a-var]
  (let [{:keys [macro trace private]} (meta a-var)]
    (and (fn? @a-var)
         (not macro)
         (not (false? trace))
         (or (= :all level)
             (and (not private)
                  (not= :detail trace))))))

(defn traced-vars
  [level tool-symbol]
  (->> (traced-namespaces tool-symbol)
       (mapcat (comp vals ns-interns))
       (filter (partial traceable? level))
       (sort-by str)))

(defn record-fn
  "What a traced run records of each call at a trace `level`: at :calls, no
   args or returns."
  [level]
  (let [values? (not= :calls level)]
    (record/standard :args? values? :return? values?)))

(defn- traced-call
  [level tool-symbol tool args]
  (b/with-tracing (traced-vars level tool-symbol)
    (fn [] (apply b/fill {:record-fn (record-fn level)} tool args))))

;;; running

(defn trace-level
  "nil when untraced; --trace alone, or traces listed in --stdout or --file alone, is :steps."
  [options]
  (let [trace (:trace options)]
    (cond
      (string? trace) (keyword trace)
      (true? trace) :steps
      (false? trace) nil
      (some #{:traces} (concat (:stdout options) (:file options))) :steps)))

(defn- call-tool
  [command options]
  (let [tool (requiring-resolve (:fn command))
        args (mapcat identity (tool-options options))]
    (if-let [level (trace-level options)]
      (traced-call level (:fn command) tool args)
      (apply tool args))))

(defn run
  "[bucket output-options], without printing or exiting."
  [commands args]
  (let [command (find-command commands args)
        parsed (parse command (drop (count (:cmds command)) args))
        output (select-keys (:value parsed) (keys fb-spec))]
    [(-> parsed
         (b/pass (partial when-needs-met command))
         (b/pass (partial call-tool command)))
     output]))

(def ^:private path-names
  {:out-dir :dir
   :out-name :name
   :timestamp :timestamp?})

(def level-limits
  "The limits of each trace level's args: and returning: lines."
  {:steps {:args {:max-lines 8}
           :return {:max-depth 3 :max-lines 4}}})

(defn trace-limits
  "The limits for a trace `level`, with --trace-lines `lines` (nil: the level's own)."
  [level lines]
  (let [cut (cond
              (nil? lines) {}
              (= "all" lines) {:max-lines nil :max-depth nil}
              :else {:max-lines lines})]
    (-> (get level-limits level {:args {} :return {}})
        (update :args merge cut)
        (update :return merge cut))))

(defn log-fn
  "What spill prints of the logs at a trace `level`, with --trace-lines
   `lines` and --spacing `spacing` (nil: 4): never the skipped steps (a
   failure says why already)."
  [level lines spacing]
  (log/pipeline (log/without :skip)
                (log/standard :limits (trace-limits level lines)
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
   :log-fn (log-fn (trace-level output) (:trace-lines output) (:spacing output))
   :error-fn (error-fn (:stack-frames output))})

(defn- spill!
  [bucket output]
  (apply spouts/spill bucket (mapcat identity (spill-options output))))

(defn -main [& args]
  (let [all-commands (commands)]
    (if-let [{:keys [text exit]} (help all-commands args)]
      (do (println text)
          (System/exit exit))
      (let [[bucket output] (run all-commands args)]
        (spill! bucket output)
        (System/exit (if (b/failed? bucket) 1 0))))))
