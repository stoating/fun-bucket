(ns fun-bucket.nix.impl.types
  "The nix tool's types: its options (shared keys written out in each, for bb types:sync)."
  (:require [fun-bucket.-base.types.core :as t]))

(def Installables
  "What to build: flake outputs (.#nixosConfigurations.fra1-01.config.system.build.toplevel) or store paths."
  [:sequential :string])

(def FlakeCheckOptions
  [:map
   [:flake {:optional true :description "The flake (default: .)"} [:maybe :string]]
   [:no-build {:optional true :description "Evaluate only, building nothing"} t/Flag]
   [:dir {:optional true :description "Where to run it, the flake's folder for a relative :flake (default: the current one)"}
    t/Dir]
   [:timeout-ms {:optional true :description "Stop after this many milliseconds, failing the bucket"}
    [:maybe [:int {:min 1}]]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} t/Flag]])

(def BuildOptions
  [:map
   [:installables {:description "What to build"} Installables]
   [:dir {:optional true :description "Where to run it, the flake's folder for a relative :flake (default: the current one)"}
    t/Dir]
   [:timeout-ms {:optional true :description "Stop after this many milliseconds, failing the bucket"}
    [:maybe [:int {:min 1}]]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} t/Flag]])

(def AnywhereOptions
  [:map
   [:node {:description "The flake's nixosConfiguration to install"} :string]
   [:target {:description "The machine to erase and install onto: user@host"} :string]
   [:flake {:optional true :description "The flake (default: .)"} [:maybe :string]]
   [:extra-files {:optional true :description "A folder whose contents are copied to / of the new system (e.g. etc/ssh's host key)"}
    [:maybe :string]]
   [:phases {:optional true :description "Which of kexec, disko, install, reboot to run (default: all)"}
    [:maybe [:sequential :string]]]
   [:build-on-remote {:optional true :description "Build on the target, not here"} t/Flag]
   [:package {:optional true
              :description "What runs it: nix run --inputs-from the flake (default: nixpkgs#nixos-anywhere, pinned by its lock)"}
    [:maybe :string]]
   [:port {:optional true :description "The SSH port (default: 22)"} [:maybe t/Port]]
   [:identity {:optional true :description "The private key file to log in with"} [:maybe :string]]
   [:key {:optional true
          :description "The private key itself, best marked secret (in a temporary file only while it runs)"}
    [:maybe t/Token]]
   [:key-source {:optional true :description "Where the private key is, as \"source:key\""} [:maybe t/Reference]]
   [:connect-timeout {:optional true :description "Seconds to wait for the connection"} [:maybe [:int {:min 1}]]]
   [:dir {:optional true :description "Where to run it, the flake's folder for a relative :flake (default: the current one)"}
    t/Dir]
   [:timeout-ms {:optional true :description "Stop after this many milliseconds, failing the bucket"}
    [:maybe [:int {:min 1}]]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} t/Flag]])

(def DeployOptions
  [:map
   [:node {:description "The flake's deploy node"} :string]
   [:flake {:optional true :description "The flake (default: .)"} [:maybe :string]]
   [:hostname {:optional true :description "Connect here instead of the node's hostname"} [:maybe :string]]
   [:ssh-user {:optional true :description "Log in as this user instead of the node's sshUser"} [:maybe :string]]
   [:skip-checks {:optional true :description "Skip deploy-rs's flake checks before building"} t/Flag]
   [:dry-activate {:optional true :description "Show what activating would change, changing nothing"} t/Flag]
   [:magic-rollback {:optional true
                     :description "Roll back unless the new system confirms it can still be reached (default: the node's, on)"}
    [:maybe :boolean]]
   [:confirm-timeout {:optional true :description "Seconds magic rollback waits for that confirmation"}
    [:maybe [:int {:min 1}]]]
   [:plain {:optional true :description "Clean logs: no emoji (--no-emoji) and no colours in what is kept"} t/Flag]
   [:package {:optional true
              :description "What runs it: nix run --inputs-from the flake (default: deploy-rs, pinned by its lock)"}
    [:maybe :string]]
   [:port {:optional true :description "The SSH port (default: 22, or ssh's config)"} [:maybe t/Port]]
   [:identity {:optional true :description "The private key file to log in with"} [:maybe :string]]
   [:key {:optional true
          :description "The private key itself, best marked secret (in a temporary file only while it runs)"}
    [:maybe t/Token]]
   [:key-source {:optional true :description "Where the private key is, as \"source:key\""} [:maybe t/Reference]]
   [:connect-timeout {:optional true :description "Seconds to wait for the connection"} [:maybe [:int {:min 1}]]]
   [:host-key {:optional true
               :description "Pin the host: its public key is the only one accepted (known_hosts files are not read)"}
    [:maybe t/HostKey]]
   [:dir {:optional true :description "Where to run it, the flake's folder for a relative :flake (default: the current one)"}
    t/Dir]
   [:timeout-ms {:optional true :description "Stop after this many milliseconds, failing the bucket"}
    [:maybe [:int {:min 1}]]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} t/Flag]])
