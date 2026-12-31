(ns fun-bucket.helpers.test-sshd
  "A real sshd for the tests: run as the current user, on 127.0.0.1 and a free port, with throwaway keys.
   It needs sshd beside ssh (openssh in the devenv shell) or in /usr/sbin (GitHub's runners)."
  (:require [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [fun-bucket.helpers.test-dirs :as dirs])
  (:import (java.net InetSocketAddress ServerSocket Socket)))

(defn- on-path [program]
  (->> (str/split (or (System/getenv "PATH") "") #":")
       (map (fn [dir] (io/file dir program)))
       (filter (fn [file] (.canExecute file)))
       first))

(defn- sshd-program []
  (let [beside-ssh (some-> (on-path "ssh") .getCanonicalFile .getParentFile (io/file "sshd"))]
    (or (some (fn [file] (when (and file (.canExecute file)) (str file)))
              [beside-ssh (io/file "/usr/sbin/sshd")])
        (throw (ex-info "the ssh tests need sshd (openssh): beside ssh on PATH, or /usr/sbin/sshd" {})))))

(defn- keygen! [file]
  (let [{:keys [exit err]} (shell/sh "ssh-keygen" "-q" "-t" "ed25519" "-N" "" "-C" "test" "-f" file)]
    (when-not (zero? exit) (throw (ex-info (str "ssh-keygen failed: " err) {})))))

(defn- free-port []
  (with-open [socket (ServerSocket. 0)]
    (.getLocalPort socket)))

(defn- listening? [port]
  (try
    (with-open [socket (Socket.)]
      (.connect socket (InetSocketAddress. "127.0.0.1" (int port)) 200)
      true)
    (catch java.io.IOException _ false)))

(defn- wait-until-listening! [process port log]
  (loop [tries 50]
    (cond
      (listening? port) true
      (or (zero? tries) (not (.isAlive process)))
      (throw (ex-info (str "sshd did not start: " (slurp log)) {}))
      :else (do (Thread/sleep 100) (recur (dec tries))))))

(defn with-sshd
  "Calls (f server): {:port :host-key (\"ssh-ed25519 AAAA...\") :identity (key file) :key (its text) :dir}."
  [f]
  (dirs/with-dir {}
    (fn [dir]
      (let [file (fn [name] (str (io/file dir name)))
            port (free-port)
            log (io/file dir "sshd.log")]
        (keygen! (file "host"))
        (keygen! (file "client"))
        (io/copy (io/file (file "client.pub")) (io/file (file "authorized_keys")))
        (let [process (-> (ProcessBuilder.
                           ^java.util.List
                           [(sshd-program) "-D" "-e" "-f" "/dev/null"
                            "-p" (str port)
                            "-h" (file "host")
                            "-o" "ListenAddress=127.0.0.1"
                            "-o" (str "AuthorizedKeysFile=" (file "authorized_keys"))
                            "-o" (str "PidFile=" (file "sshd.pid"))
                            "-o" "UsePAM=no"
                            "-o" "StrictModes=no"])
                          (.redirectErrorStream true)
                          (.redirectOutput log)
                          .start)]
          (try
            (wait-until-listening! process port log)
            (f {:port port
                :host-key (->> (str/split (str/trim (slurp (file "host.pub"))) #" ") (take 2) (str/join " "))
                :identity (file "client")
                :key (slurp (file "client"))
                :dir dir})
            (finally
              (.destroy process)
              (.waitFor process))))))))
