(ns fun-bucket.-base.program.core
  "Run a program as a bucket: stdout the value, the command and stderr logged, a non-zero exit an error."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]))

(defn flag
  {:trace :detail}
  [on? text]
  (when on? [text]))

(defn option
  {:trace :detail}
  [text value]
  (when (some? value) [text value]))

(defn after-dashes
  "Args after --, so none is read as an option."
  {:trace :detail}
  [args]
  (when (seq args)
    (into ["--"] args)))

(defn installed?
  "True when `program` is an executable file on PATH."
  [program]
  (->> (str/split (or (System/getenv "PATH") "") (re-pattern java.io.File/pathSeparator))
       (remove str/blank?)
       (some (fn [dir]
               (let [file (io/file dir program)]
                 (and (.isFile file) (.canExecute file)))))
       boolean))

(defn- shell-word
  [arg]
  (if (re-find #"[\s\"']" arg)
    (pr-str arg)
    arg))

(defn command-line
  {:trace :detail}
  [command]
  (->> command
       (map shell-word)
       (str/join " ")
       (str "$ ")))

(defn output-lines
  {:trace :detail}
  [text]
  (if (str/blank? text)
    []
    (str/split-lines (str/trimr text))))

(defn- log-lines
  [bucket lines]
  (reduce log/info bucket lines))

(defn- failure-message
  [command exit out err]
  (let [said (str/trim (if (str/blank? err) out err))]
    (str (first command) " " (second command) " exited with " exit
         (if (str/blank? said) "" (str ": " said)))))

(defn- finished
  [command {:keys [exit out err]}]
  (let [started (log/info (b/grab nil) (command-line command))]
    (if (zero? exit)
      (-> started
          (log-lines (output-lines err))
          (b/stir-in (fn [_] (output-lines out))))
      (b/fail started {:message (failure-message command exit out err)
                       :exit exit
                       :command command
                       :out out
                       :err err}))))

(defn- not-started
  [command failure]
  (-> (b/grab nil)
      (log/info (command-line command))
      (b/fail {:message (str (first command) " could not be run (is it installed and on PATH?): "
                             (ex-message failure))
               :command command
               :exception failure})))

(defn run
  "Runs `command` (program and args, no shell) in `dir` (nil: here)."
  [command dir]
  (let [[result failure] (type/attempt (fn [] (apply shell/sh (concat command (when dir [:dir dir])))))]
    (if failure
      (not-started command failure)
      (finished command result))))
