(ns fun-bucket.ssh.impl.remote
  "Running a command on the host (ssh), sending files to it (rsync), reading its key (ssh-keyscan)."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.ssh.impl.connection :as connection]
            [fun-bucket.ssh.impl.types :as types]))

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
      (connection/with-options options
        (fn [ssh-options]
          (program/run (concat ["ssh"] ssh-options [host "--"] command) nil (program-options options))))))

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
      (connection/with-options options
        (fn [ssh-options]
          (program/run (rsync-command options ssh-options) nil (program-options options))))))

(defn keyscan-command
  {:trace :detail
   :malli/schema [:=> [:cat types/KeyscanOptions] t/Command]}
  [{:keys [host port types connect-timeout]}]
  (-> ["ssh-keyscan" "-t" (str/join "," (or (seq types) ["ed25519"]))]
      (into (program/option "-p" (some-> port str)))
      (into (program/option "-T" (some-> connect-timeout str)))
      (conj (connection/host-name host))))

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
                  {:message (str "no host key from " (connection/host-name host))
                   :exit (-> ran :errors first :exit)})))))
