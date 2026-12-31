(ns fun-bucket.ssh.impl.remote
  "Running a command on the host (ssh) and waiting until it can, sending files to it (rsync), reading its key
   (ssh-keyscan), making a key (ssh-keygen)."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.ssh.core :as ssh]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.-base.wait.core :as wait]
            [fun-bucket.ssh.impl.types :as types])
  (:import (java.nio.file Files)
           (java.nio.file.attribute FileAttribute PosixFilePermissions)))

(defn- missing
  {:malli/schema [:=> [:cat :string :map [:sequential :keyword]] [:maybe t/Bucket]]}
  [fn-name options required]
  (when-let [absent (seq (remove (fn [k] (some? (get options k))) required))]
    (b/fail (b/grab nil) (str fn-name " needs " (str/join ", " absent)))))

(defn- program-options
  {:malli/schema [:=> [:cat :map] t/ProgramOptions]}
  [options]
  (into {} (filter (comp some? val)) (select-keys options [:in :timeout-ms :stream])))

(defn run
  {:malli/schema [:=> [:cat types/RunOptions] (t/bucket-of t/Lines)]}
  [{:keys [host command] :as options}]
  (or (missing "ssh/run" options [:host :command])
      (ssh/with-options options
        (fn [ssh-options]
          (program/run (concat ["ssh"] ssh-options [host "--"] command) nil (program-options options))))))

(def default-wait-ms (* 5 60 1000))

(def default-interval-ms 5000)

(defn wait-until-reachable
  "Each try is ssh's own: it fails until sshd answers and lets us in. The files for the key and the host are written
   once, for every try."
  {:malli/schema [:=> [:cat types/WaitOptions] (t/bucket-of t/Lines)]}
  [{:keys [host command timeout-ms interval-ms] :as options}]
  (or (missing "ssh/wait" options [:host])
      (ssh/with-options options
        (fn [ssh-options]
          (wait/until (fn [] (program/run (concat ["ssh"] ssh-options [host "--"] (or (seq command) ["true"])) nil))
                      some?
                      {:what (str "ssh " host)
                       :timeout-ms (or timeout-ms default-wait-ms)
                       :interval-ms (or interval-ms default-interval-ms)
                       :retry-failures true})))))

(defn rsh-word
  "An arg as rsync's -e reads it: quotes keep spaces (no backslashes)."
  {:trace :detail
   :malli/schema [:=> [:cat :string] :string]}
  [arg]
  (cond
    (not (re-find #"[\s'\"]" arg)) arg
    (str/includes? arg "'") (str "\"" arg "\"")
    :else (str "'" arg "'")))

(defn rsync-command
  {:trace :detail
   :malli/schema [:=> [:cat types/RsyncOptions [:vector :string]] t/Command]}
  [{:keys [host sources dest delete mkpath exclude]} ssh-options]
  (-> ["rsync" "--archive" "--compress"]
      (into (program/flag delete "--delete"))
      (into (program/flag mkpath "--mkpath"))
      (into (mapcat (fn [pattern] ["--exclude" pattern]) exclude))
      (into ["--rsh" (str/join " " (map rsh-word (cons "ssh" ssh-options)))])
      (into (program/after-dashes (concat sources [(str host ":" dest)])))))

(defn rsync
  {:malli/schema [:=> [:cat types/RsyncOptions] (t/bucket-of t/Lines)]}
  [options]
  (or (missing "ssh/rsync" options [:host :sources :dest])
      (ssh/with-options options
        (fn [ssh-options]
          (program/run (rsync-command options ssh-options) nil (program-options options))))))

(defn keyscan-command
  {:trace :detail
   :malli/schema [:=> [:cat types/KeyscanOptions] t/Command]}
  [{:keys [host port types connect-timeout]}]
  (-> ["ssh-keyscan" "-t" (str/join "," (or (seq types) ["ed25519"]))]
      (into (program/option "-p" (some-> port str)))
      (into (program/option "-T" (some-> connect-timeout str)))
      (conj (ssh/host-name host))))

(defn keyscan
  "ssh-keyscan exits 1, saying nothing, when it found no key: that failure is named here."
  {:malli/schema [:=> [:cat types/KeyscanOptions] (t/bucket-of t/Lines)]}
  [{:keys [host] :as options}]
  (or (missing "ssh/keyscan" options [:host])
      (let [ran (program/run (keyscan-command options) nil)
            keys (vec (remove (fn [line] (str/starts-with? line "#")) (:value ran)))]
        (if (and (not (b/failed? ran)) (seq keys))
          (assoc ran :value keys)
          (b/fail (assoc (b/grab nil) :logs (:logs ran))
                  {:message (str "no host key from " (ssh/host-name host))
                   :exit (-> ran :errors first :exit)})))))

(defn- make-private-dirs!
  {:malli/schema [:=> [:cat :string] :nil]}
  [path]
  (when-let [parent (.getParentFile (.getAbsoluteFile (io/file path)))]
    (when-not (.exists parent)
      (Files/createDirectories (.toPath parent)
                               (into-array FileAttribute [(PosixFilePermissions/asFileAttribute
                                                           (PosixFilePermissions/fromString "rwx------"))]))))
  nil)

(defn keygen-command
  {:trace :detail
   :malli/schema [:=> [:cat types/KeygenOptions] t/Command]}
  [{:keys [path type comment]}]
  ["ssh-keygen" "-q" "-t" (or type "ed25519") "-N" "" "-C" (or comment "") "-f" path])

(defn keygen
  "Never over an existing key: ssh-keygen would ask, and an answer nobody gives is a hang or a lost key."
  {:malli/schema [:=> [:cat types/KeygenOptions] (t/bucket-of types/Keypair)]}
  [{:keys [path] :as options}]
  (cond
    (str/blank? path) (b/fail (b/grab nil) "ssh/keygen needs :path")
    (or (.exists (io/file path)) (.exists (io/file (str path ".pub"))))
    (b/fail (b/grab nil) (str "ssh/keygen: " path " (or its .pub) is already there; it is never overwritten"))
    :else
    (let [[_ failure] (type/attempt (fn [] (make-private-dirs! path)))]
      (if failure
        (b/fail (b/grab nil) {:message (str "ssh/keygen: could not make the folder for " path ": " (ex-message failure))
                              :exception failure})
        (b/pass (program/run (keygen-command options) nil)
                (fn [_]
                  (let [public (str path ".pub")]
                    (b/grab {:private path
                             :public public
                             :host-key (ssh/host-key (slurp public))}))))))))
