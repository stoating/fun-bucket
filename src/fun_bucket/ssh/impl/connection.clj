(ns fun-bucket.ssh.impl.connection
  "How ssh reaches the host: its options, a pinned host key and a key given as text, in files only while it runs."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log.secret :as secret]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.ssh.impl.types :as types])
  (:import (java.nio.file Files)
           (java.nio.file.attribute FileAttribute PosixFilePermissions)))

(def pinned-alias
  "The name the pinned key is filed under (HostKeyAlias), whatever the host is called."
  "fb-pinned")

(defn host-key
  "The \"type base64\" part of `text` (a key, a known_hosts line, a .pub file's line), or nil."
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe :string]] [:maybe :string]]}
  [text]
  (some->> text
           (re-find #"(?:^|\s)((?:ssh|ecdsa|sk)-[\w@.-]+\s+[A-Za-z0-9+/=]+)")
           second))

(defn host-name
  "`host` without its user@."
  {:trace :detail
   :malli/schema [:=> [:cat :string] :string]}
  [host]
  (str/replace host #"^.*@" ""))

(defn- private-dir
  {:malli/schema [:=> [:cat] :any]}
  []
  (Files/createTempDirectory "fb-ssh" (into-array FileAttribute
                                                  [(PosixFilePermissions/asFileAttribute
                                                    (PosixFilePermissions/fromString "rwx------"))])))

(defn- write-key!
  "{:trace false}: it reveals the key. ssh refuses a key file others can read, and one without its last newline."
  {:trace false
   :malli/schema [:=> [:cat :any t/Token] :string]}
  [dir key]
  (let [file (io/file (str dir) "key")
        text (secret/reveal key)]
    (spit file (if (str/ends-with? text "\n") text (str text "\n")))
    (Files/setPosixFilePermissions (.toPath file) (PosixFilePermissions/fromString "rw-------"))
    (str file)))

(defn- write-known-hosts!
  {:malli/schema [:=> [:cat :any :string] :string]}
  [dir key]
  (let [file (io/file (str dir) "known_hosts")]
    (spit file (str pinned-alias " " key "\n"))
    (str file)))

(defn- delete-dir!
  {:malli/schema [:=> [:cat :any] :nil]}
  [dir]
  (doseq [file (reverse (file-seq (io/file (str dir))))]
    (io/delete-file file true))
  nil)

(defn ssh-options
  "ssh's options for `connection`, given the files it was written to ({:key path :known-hosts path})."
  {:malli/schema [:=> [:cat types/Connection [:map [:key {:optional true} :string]
                                                   [:known-hosts {:optional true} :string]]]
                  [:vector :string]]}
  [{:keys [port identity connect-timeout]} files]
  (let [key-file (or (:key files) identity)]
    (cond-> ["-o" "BatchMode=yes"]
      port (into ["-p" (str port)])
      key-file (into ["-i" key-file "-o" "IdentitiesOnly=yes"])
      connect-timeout (into ["-o" (str "ConnectTimeout=" connect-timeout)])
      (:known-hosts files) (into ["-o" "StrictHostKeyChecking=yes"
                                  "-o" (str "UserKnownHostsFile=" (:known-hosts files))
                                  "-o" "GlobalKnownHostsFile=/dev/null"
                                  "-o" (str "HostKeyAlias=" pinned-alias)]))))

(defn- files-needed?
  {:malli/schema [:=> [:cat types/Connection] :boolean]}
  [{:keys [key host-key]}]
  (boolean (or key host-key)))

(defn- write-files!
  {:malli/schema [:=> [:cat :any types/Connection] [:map-of :keyword :string]]}
  [dir {:keys [key] :as connection}]
  (cond-> {}
    key (assoc :key (write-key! dir key))
    (:host-key connection) (assoc :known-hosts (write-known-hosts! dir (host-key (:host-key connection))))))

(defn with-options
  "Calls (f ssh-options) with `connection`'s files written for as long as it runs, then removed."
  {:malli/schema [:=> [:cat types/Connection t/AnyFn] t/Bucket]}
  [connection f]
  (cond
    (and (:host-key connection) (not (host-key (:host-key connection))))
    (b/fail (b/grab nil) (str "not a host key (\"ssh-ed25519 AAAA...\"): " (:host-key connection)))

    (not (files-needed? connection))
    (f (ssh-options connection {}))

    :else
    (let [[dir failure] (type/attempt private-dir)]
      (if failure
        (b/fail (b/grab nil) {:message (str "could not make a private folder for the ssh files: " (ex-message failure))
                              :exception failure})
        (try
          (f (ssh-options connection (write-files! dir connection)))
          (finally (delete-dir! dir)))))))
