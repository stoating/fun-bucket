(ns fun-bucket.ssh.core
  "ssh, rsync and ssh-keyscan as buckets: they run the programs, never prompting. The command line: docs/ssh.md."
  (:require [bucket :as b]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.ssh.impl.remote :as remote]
            [fun-bucket.ssh.impl.types :as types]))

(def ^:private connection-keys
  #{:host :port :identity :key :key-source :host-key :connect-timeout :timeout-ms :stream})

(defn- with-key
  "Calls (f options) with :key read from :key-source, when given."
  {:malli/schema [:=> [:cat types/Connection t/AnyFn] t/Bucket]}
  [options f]
  (if-let [reference (:key-source options)]
    (b/pass (secret/lookup reference)
            (fn [key] (f (assoc (dissoc options :key-source) :key key))))
    (f options)))

(defn run
  "Runs a command on the host: ssh host -- command; what it printed.

   Options:
   - :command          The remote command and its args (the remote shell reads them, joined by spaces) (required)
   - :in               Text given to the command on stdin (may be marked secret)
   - :host             Where to: host, user@host, or a Host in ~/.ssh/config (required)
   - :port             The SSH port (default: 22, or ssh's config)
   - :identity         The private key file to log in with
   - :key              The private key itself, best marked secret (in a temporary file only while it runs)
   - :key-source       Where the private key is, as \"source:key\"
   - :host-key         Pin the host: its public key is the only one accepted (known_hosts files are not read)
   - :connect-timeout  Seconds to wait for the connection
   - :timeout-ms       Stop after this many milliseconds, failing the bucket
   - :stream           Also print each line to stderr as it arrives

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; RunOptions
   [:map
    [:command Command]
    [:in {:optional true} [:maybe Token]]
    [:host :string]
    [:port {:optional true} [:maybe Port]]
    [:identity {:optional true} [:maybe :string]]
    [:key {:optional true} [:maybe Token]]
    [:key-source {:optional true} [:maybe Reference]]
    [:host-key {:optional true} [:maybe HostKey]]
    [:connect-timeout {:optional true} [:maybe [:int {:min 1}]]]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:stream {:optional true} Flag]]

   ;; Command
   [:sequential :string]

   ;; Token
   [:or :string Secret]

   ;; Port
   [:int {:min 1, :max 65535}]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; HostKey
   :string

   ;; Flag
   [:maybe :boolean]

   ;; Lines
   [:sequential :string]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/RunOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (with-key (input/options "ssh/run" (into connection-keys #{:command :in}) args) remote/run))

(defn rsync
  "Sends files to the host: rsync over ssh; what rsync said.

   Options:
   - :sources          Local files and folders to send (a folder/ sends what it holds) (required)
   - :dest             The remote path (required)
   - :delete           Remove remote files the sources don't have
   - :mkpath           Create the remote path's missing folders first
   - :exclude          Patterns to leave out
   - :host             Where to: host, user@host, or a Host in ~/.ssh/config (required)
   - :port             The SSH port (default: 22, or ssh's config)
   - :identity         The private key file to log in with
   - :key              The private key itself, best marked secret (in a temporary file only while it runs)
   - :key-source       Where the private key is, as \"source:key\"
   - :host-key         Pin the host: its public key is the only one accepted (known_hosts files are not read)
   - :connect-timeout  Seconds to wait for the connection
   - :timeout-ms       Stop after this many milliseconds, failing the bucket
   - :stream           Also print each line to stderr as it arrives

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; RsyncOptions
   [:map
    [:sources Paths]
    [:dest :string]
    [:delete {:optional true} Flag]
    [:mkpath {:optional true} Flag]
    [:exclude {:optional true} [:maybe Paths]]
    [:host :string]
    [:port {:optional true} [:maybe Port]]
    [:identity {:optional true} [:maybe :string]]
    [:key {:optional true} [:maybe Token]]
    [:key-source {:optional true} [:maybe Reference]]
    [:host-key {:optional true} [:maybe HostKey]]
    [:connect-timeout {:optional true} [:maybe [:int {:min 1}]]]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:stream {:optional true} Flag]]

   ;; Paths
   [:sequential :string]

   ;; Flag
   [:maybe :boolean]

   ;; Port
   [:int {:min 1, :max 65535}]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; HostKey
   :string

   ;; Lines
   [:sequential :string]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/RsyncOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (with-key (input/options "ssh/rsync" (into connection-keys #{:sources :dest :delete :mkpath :exclude}) args) remote/rsync))

(defn keyscan
  "The host's public keys: ssh-keyscan, a known_hosts line each (the value to pin with :host-key).

   Options:
   - :host             The host (a user@ is ignored) (required)
   - :port             The SSH port (default: 22)
   - :types            Key types to ask for (default: ed25519)
   - :connect-timeout  Seconds to wait for the host

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; KeyscanOptions
   [:map
    [:host :string]
    [:port {:optional true} [:maybe Port]]
    [:types {:optional true} [:maybe [:sequential :string]]]
    [:connect-timeout {:optional true} [:maybe [:int {:min 1}]]]]

   ;; Port
   [:int {:min 1, :max 65535}]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/KeyscanOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (remote/keyscan (input/options "ssh/keyscan" #{:host :port :types :connect-timeout} args)))
