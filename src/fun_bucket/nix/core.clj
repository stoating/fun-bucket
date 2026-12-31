(ns fun-bucket.nix.core
  "nix, nixos-anywhere and deploy-rs as buckets: they run the programs, never prompting. The command line: docs/nix.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.ssh.core :as ssh]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.nix.impl.commands :as commands]
            [fun-bucket.nix.impl.types :as types]))

(def ^:private run-keys #{:dir :timeout-ms :stream})

(def ^:private connection-keys #{:port :identity :key :key-source :connect-timeout})

(defn flake-check
  "Checks the flake: nix flake check (deploy-rs's deployChecks too, when the flake has them); what nix said.

   Options:
   - :flake       The flake (default: .)
   - :no-build    Evaluate only, building nothing
   - :dir         Where to run it, the flake's folder for a relative :flake (default: the current one)
   - :timeout-ms  Stop after this many milliseconds, failing the bucket
   - :stream      Also print each line to stderr as it arrives

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; FlakeCheckOptions
   [:map
    [:flake {:optional true} [:maybe :string]]
    [:no-build {:optional true} Flag]
    [:dir {:optional true} Dir]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:stream {:optional true} Flag]]

   ;; Flag
   [:maybe :boolean]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/FlakeCheckOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (commands/flake-check (input/options "nix/flake-check" (into run-keys #{:flake :no-build}) args)))

(defn build
  "Builds: nix build --no-link --print-out-paths; the store paths.

   Options:
   - :installables  What to build (required)
   - :dir           Where to run it, the flake's folder for a relative :flake (default: the current one)
   - :timeout-ms    Stop after this many milliseconds, failing the bucket
   - :stream        Also print each line to stderr as it arrives

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; BuildOptions
   [:map
    [:installables Installables]
    [:dir {:optional true} Dir]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:stream {:optional true} Flag]]

   ;; Installables
   [:sequential :string]

   ;; Dir
   [:maybe :string]

   ;; Flag
   [:maybe :boolean]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/BuildOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (commands/build (input/options "nix/build" (into run-keys #{:installables}) args)))

(defn anywhere
  "Erases a machine and installs the flake's NixOS on it: nixos-anywhere; what it said.

   Options:
   - :node             The flake's nixosConfiguration to install (required)
   - :target           The machine to erase and install onto: user@host (required)
   - :flake            The flake (default: .)
   - :extra-files      A folder whose contents are copied to / of the new system (e.g. etc/ssh's host key)
   - :phases           Which of kexec, disko, install, reboot to run (default: all)
   - :build-on-remote  Build on the target, not here
   - :package          What runs it: nix run --inputs-from the flake (default: nixpkgs#nixos-anywhere, pinned by
                       its lock)
   - :port             The SSH port (default: 22)
   - :identity         The private key file to log in with
   - :key              The private key itself, best marked secret (in a temporary file only while it runs)
   - :key-source       Where the private key is, as \"source:key\"
   - :connect-timeout  Seconds to wait for the connection
   - :dir              Where to run it, the flake's folder for a relative :flake (default: the current one)
   - :timeout-ms       Stop after this many milliseconds, failing the bucket
   - :stream           Also print each line to stderr as it arrives

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; AnywhereOptions
   [:map
    [:node :string]
    [:target :string]
    [:flake {:optional true} [:maybe :string]]
    [:extra-files {:optional true} [:maybe :string]]
    [:phases {:optional true} [:maybe [:sequential :string]]]
    [:build-on-remote {:optional true} Flag]
    [:package {:optional true} [:maybe :string]]
    [:port {:optional true} [:maybe Port]]
    [:identity {:optional true} [:maybe :string]]
    [:key {:optional true} [:maybe Token]]
    [:key-source {:optional true} [:maybe Reference]]
    [:connect-timeout {:optional true} [:maybe [:int {:min 1}]]]
    [:dir {:optional true} Dir]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:stream {:optional true} Flag]]

   ;; Flag
   [:maybe :boolean]

   ;; Port
   [:int {:min 1, :max 65535}]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:fun-bucket/once true
   :malli/schema [:=> [:cat (t/options types/AnywhereOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (ssh/with-key (input/options "nix/anywhere"
                               (-> run-keys
                                   (into connection-keys)
                                   (into #{:node :target :flake :extra-files :phases :build-on-remote :package}))
                               args)
    commands/anywhere))

(defn deploy
  "Deploys the flake's node: deploy-rs, which rolls back when the new system can't be reached; what it said.

   Options:
   - :node             The flake's deploy node (required)
   - :flake            The flake (default: .)
   - :hostname         Connect here instead of the node's hostname
   - :ssh-user         Log in as this user instead of the node's sshUser
   - :skip-checks      Skip deploy-rs's flake checks before building
   - :dry-activate     Show what activating would change, changing nothing
   - :magic-rollback   Roll back unless the new system confirms it can still be reached (default: the node's, on)
   - :confirm-timeout  Seconds magic rollback waits for that confirmation
   - :plain            Clean logs: no emoji (--no-emoji) and no colours in what is kept
   - :package          What runs it: nix run --inputs-from the flake (default: deploy-rs, pinned by its lock)
   - :port             The SSH port (default: 22, or ssh's config)
   - :identity         The private key file to log in with
   - :key              The private key itself, best marked secret (in a temporary file only while it runs)
   - :key-source       Where the private key is, as \"source:key\"
   - :connect-timeout  Seconds to wait for the connection
   - :host-key         Pin the host: its public key is the only one accepted (known_hosts files are not read)
   - :dir              Where to run it, the flake's folder for a relative :flake (default: the current one)
   - :timeout-ms       Stop after this many milliseconds, failing the bucket
   - :stream           Also print each line to stderr as it arrives

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; DeployOptions
   [:map
    [:node :string]
    [:flake {:optional true} [:maybe :string]]
    [:hostname {:optional true} [:maybe :string]]
    [:ssh-user {:optional true} [:maybe :string]]
    [:skip-checks {:optional true} Flag]
    [:dry-activate {:optional true} Flag]
    [:magic-rollback {:optional true} [:maybe :boolean]]
    [:confirm-timeout {:optional true} [:maybe [:int {:min 1}]]]
    [:plain {:optional true} Flag]
    [:package {:optional true} [:maybe :string]]
    [:port {:optional true} [:maybe Port]]
    [:identity {:optional true} [:maybe :string]]
    [:key {:optional true} [:maybe Token]]
    [:key-source {:optional true} [:maybe Reference]]
    [:connect-timeout {:optional true} [:maybe [:int {:min 1}]]]
    [:host-key {:optional true} [:maybe HostKey]]
    [:dir {:optional true} Dir]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:stream {:optional true} Flag]]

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

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DeployOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (ssh/with-key (input/options "nix/deploy"
                               (-> run-keys
                                   (into connection-keys)
                                   (into #{:node :flake :hostname :ssh-user :skip-checks :dry-activate
                                           :magic-rollback :confirm-timeout :plain :package :host-key}))
                               args)
    commands/deploy))
