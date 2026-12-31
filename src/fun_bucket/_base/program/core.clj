(ns fun-bucket.-base.program.core
  "Run a program as a bucket: stdout the value, the command and stderr logged, a non-zero exit or a timeout an error."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.program.impl.process :as process]
            [fun-bucket.-base.types.core :as t]))

(defn flag
  {:trace :detail
   :malli/schema [:=> [:cat t/Flag :string] [:maybe [:vector :string]]]}
  [on? text]
  (when on? [text]))

(defn option
  {:trace :detail
   :malli/schema [:=> [:cat :string [:maybe :string]] [:maybe [:vector :string]]]}
  [text value]
  (when (some? value) [text value]))

(defn after-dashes
  "Args after --, so none is read as an option."
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe t/Paths]] [:maybe [:vector :string]]]}
  [args]
  (when (seq args)
    (into ["--"] args)))

(defn installed?
  "True when `program` is an executable file on PATH."
  {:malli/schema [:=> [:cat :string] :boolean]}
  [program]
  (->> (str/split (or (System/getenv "PATH") "") (re-pattern java.io.File/pathSeparator))
       (remove str/blank?)
       (some (fn [dir]
               (let [file (io/file dir program)]
                 (and (.isFile file) (.canExecute file)))))
       boolean))

(defn- shell-word
  {:malli/schema [:=> [:cat :string] :string]}
  [arg]
  (if (re-find #"[\s\"']" arg)
    (pr-str arg)
    arg))

(defn command-line
  {:trace :detail
   :malli/schema [:=> [:cat t/Command] :string]}
  [command]
  (->> command
       (map shell-word)
       (str/join " ")
       (str "$ ")))

(defn output-lines
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe :string]] t/Lines]}
  [text]
  (if (str/blank? text)
    []
    (str/split-lines (str/trimr text))))

(defn- log-lines
  {:malli/schema [:=> [:cat t/Bucket t/Lines] t/Bucket]}
  [bucket lines]
  (reduce log/info bucket lines))

(defn- failure-message
  {:malli/schema [:=> [:cat t/Command :int :string :string] :string]}
  [command exit out err]
  (let [said (str/trim (if (str/blank? err) out err))]
    (str (first command) " " (second command) " exited with " exit
         (if (str/blank? said) "" (str ": " said)))))

(defn- timeout-message
  {:malli/schema [:=> [:cat t/Command [:int {:min 1}]] :string]}
  [command timeout-ms]
  (str (first command) " " (second command) " timed out after " timeout-ms " ms and was stopped"))

(defn- finished
  {:malli/schema [:=> [:cat t/Command t/Ran [:maybe [:int {:min 1}]]] (t/bucket-of t/Lines)]}
  [command {:keys [exit out err timed-out]} timeout-ms]
  (let [started (log/info (b/grab nil) (command-line command))]
    (cond
      timed-out (b/fail started {:message (timeout-message command timeout-ms)
                                 :timeout true
                                 :command command
                                 :out out
                                 :err err})
      (zero? exit) (-> started
                       (log-lines (output-lines err))
                       (b/stir-in (fn [_] (output-lines out))))
      :else (b/fail started {:message (failure-message command exit out err)
                             :exit exit
                             :command command
                             :out out
                             :err err}))))

(defn- not-started
  {:malli/schema [:=> [:cat t/Command t/Thrown] (t/bucket-of t/Lines)]}
  [command failure]
  (-> (b/grab nil)
      (log/info (command-line command))
      (b/fail {:message (str (first command) " could not be run (is it installed and on PATH?): "
                             (ex-message failure))
               :command command
               :exception failure})))

(defn run
  "Runs `command` (program and args, no shell) in `dir` (nil: here); `options` add env, stdin, a timeout, streaming."
  {:malli/schema [:function
                  [:=> [:cat t/Command t/Dir] (t/bucket-of t/Lines)]
                  [:=> [:cat t/Command t/Dir t/ProgramOptions] (t/bucket-of t/Lines)]]}
  ([command dir]
   (run command dir {}))
  ([command dir options]
   (let [[result failure] (type/attempt (fn [] (process/run command dir options)))]
     (if failure
       (not-started command failure)
       (finished command result (:timeout-ms options))))))
