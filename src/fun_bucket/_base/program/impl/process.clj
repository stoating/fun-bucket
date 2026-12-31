(ns fun-bucket.-base.program.impl.process
  "Starting a program with java.lang.ProcessBuilder: environment, stdin, output read (and streamed) as it comes, a timeout."
  (:require [bucket.log.secret :as secret]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t])
  (:import (java.lang ProcessHandle)
           (java.util.concurrent TimeUnit)))

(def ^:private print-lock (Object.))

(def ^:private drain-ms
  "How long to wait for the output once the program is gone (a child it left may hold the pipe)."
  5000)

(def ^:private escape-code
  "CSI (colours, cursor moves) and OSC (titles, links) sequences."
  #"\u001B\[[0-?]*[ -/]*[@-~]|\u001B\][^\u0007\u001B]*(?:\u0007|\u001B\\)")

(defn plain-text
  {:trace :detail
   :malli/schema [:=> [:cat :string] :string]}
  [text]
  (str/replace text escape-code ""))

(defn- set-environment!
  "{:trace false}: it reveals the env's secrets."
  {:trace false
   :malli/schema [:=> [:cat :any [:maybe [:map-of :string [:maybe [:or :string t/Secret]]]]] :nil]}
  [builder env]
  (let [environment (.environment ^ProcessBuilder builder)]
    (doseq [[k v] env]
      (if (nil? v)
        (.remove environment k)
        (.put environment k (secret/reveal v))))))

(defn- builder
  {:malli/schema [:=> [:cat t/Command t/Dir t/ProgramOptions] :any]}
  [command dir {:keys [env]}]
  (let [b (ProcessBuilder. ^java.util.List (vec command))]
    (when dir (.directory b (io/file dir)))
    (set-environment! b env)
    b))

(defn- write-in!
  "{:trace false}: it reveals stdin's text. No :in closes stdin at once, as clojure.java.shell does."
  {:trace false
   :malli/schema [:=> [:cat :any [:maybe [:or :string t/Secret]]] :any]}
  [process in]
  (future
    (with-open [w (io/writer (.getOutputStream ^Process process))]
      (when in (.write w ^String (secret/reveal in))))))

(defn- echo
  {:malli/schema [:=> [:cat :string] :nil]}
  [line]
  (locking print-lock
    (binding [*out* *err*]
      (println line)
      (flush))))

(defn- read-lines
  {:malli/schema [:=> [:cat :any t/Flag] :any]}
  [stream stream?]
  (future
    (with-open [r (io/reader stream)]
      (loop [lines []]
        (if-let [line (.readLine ^java.io.BufferedReader r)]
          (do (when stream? (echo line))
              (recur (conj lines line)))
          (if (seq lines) (str (str/join "\n" lines) "\n") ""))))))

(defn- stop!
  {:malli/schema [:=> [:cat :any] :nil]}
  [process]
  (doseq [child (iterator-seq (.iterator (.descendants ^Process process)))]
    (.destroyForcibly ^ProcessHandle child))
  (.destroyForcibly ^Process process)
  (.waitFor ^Process process)
  nil)

(defn- finished?
  {:malli/schema [:=> [:cat :any [:maybe [:int {:min 1}]]] :boolean]}
  [process timeout-ms]
  (if timeout-ms
    (.waitFor ^Process process timeout-ms TimeUnit/MILLISECONDS)
    (do (.waitFor ^Process process) true)))

(defn run
  "Starts `command` and waits for it: what it left (t/Ran). Throws when it can't be started."
  {:malli/schema [:=> [:cat t/Command t/Dir t/ProgramOptions] t/Ran]}
  [command dir {:keys [in timeout-ms stream plain] :as options}]
  (let [process (.start ^ProcessBuilder (builder command dir options))
        _ (write-in! process in)
        out (read-lines (.getInputStream process) stream)
        err (read-lines (.getErrorStream process) stream)
        done? (finished? process timeout-ms)
        kept (if plain plain-text identity)]
    (when-not done? (stop! process))
    (cond-> {:exit (.exitValue process)
             :out (kept (deref out drain-ms ""))
             :err (kept (deref err drain-ms ""))}
      (not done?) (assoc :timed-out true))))
