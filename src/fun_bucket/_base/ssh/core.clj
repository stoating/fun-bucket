(ns fun-bucket.-base.ssh.core
  "Reaching a host over SSH, for any tool: ssh's options, a pinned host key, a private key from a secret."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.-base.ssh.impl.files :as files]
            [fun-bucket.-base.types.core :as t]))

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

(defn ssh-options
  "ssh's options for `connection`, given the files it was written to ({:key path :known-hosts path})."
  {:malli/schema [:=> [:cat t/SshConnection [:map [:key {:optional true} :string]
                                                  [:known-hosts {:optional true} :string]
                                                  [:throwaway-known-hosts {:optional true} :string]]]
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
                                  "-o" (str "HostKeyAlias=" pinned-alias)])
      (:throwaway-known-hosts files) (into ["-o" "StrictHostKeyChecking=accept-new"
                                            "-o" (str "UserKnownHostsFile=" (:throwaway-known-hosts files))
                                            "-o" "GlobalKnownHostsFile=/dev/null"]))))

(defn- write-files!
  {:malli/schema [:=> [:cat :any t/SshConnection] [:map-of :keyword :string]]}
  [dir {:keys [key] :as connection}]
  (cond-> {}
    key (assoc :key (files/write-key! dir key))
    (:host-key connection) (assoc :known-hosts (files/write-known-hosts!
                                                dir (str pinned-alias " " (host-key (:host-key connection)) "\n")))
    (:accept-new-host-key connection) (assoc :throwaway-known-hosts (files/write-known-hosts! dir ""))))

(defn with-options
  "Calls (f ssh-options) with `connection`'s files written for as long as it runs, then removed.
   :accept-new-host-key trusts whatever key the host shows, in a throwaway known_hosts (a host being reinstalled)."
  {:malli/schema [:=> [:cat t/SshConnection t/AnyFn] t/Bucket]}
  [connection f]
  (cond
    (and (:host-key connection) (not (host-key (:host-key connection))))
    (b/fail (b/grab nil) (str "not a host key (\"ssh-ed25519 AAAA...\"): " (:host-key connection)))

    (and (:host-key connection) (:accept-new-host-key connection))
    (b/fail (b/grab nil) "give :host-key (pin it) or :accept-new-host-key (trust what it shows), not both")

    (not (or (:key connection) (:host-key connection) (:accept-new-host-key connection)))
    (f (ssh-options connection {}))

    :else
    (files/with-private-dir
      (fn [dir] (f (ssh-options connection (write-files! dir connection)))))))

(defn with-throwaway-known-hosts
  "Calls (f path): an empty known_hosts file, removed after; for hosts whose key changes (an install)."
  {:malli/schema [:=> [:cat t/AnyFn] t/Bucket]}
  [f]
  (files/with-private-dir
    (fn [dir] (f (files/write-known-hosts! dir "")))))

(defn with-key
  "Calls (f options) with :key read from :key-source, when given."
  {:malli/schema [:=> [:cat t/SshConnection t/AnyFn] t/Bucket]}
  [options f]
  (if-let [reference (:key-source options)]
    (b/pass (secret/lookup reference)
            (fn [key] (f (assoc (dissoc options :key-source) :key key))))
    (f options)))
