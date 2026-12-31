(ns fun-bucket.nix.impl.commands
  "nix flake check and nix build; nixos-anywhere and deploy-rs through nix run --inputs-from the flake."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.ssh.core :as ssh]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.nix.impl.types :as types]))

(defn- missing
  {:malli/schema [:=> [:cat :string :map [:sequential :keyword]] [:maybe t/Bucket]]}
  [fn-name options required]
  (when-let [absent (seq (remove (fn [k] (some? (get options k))) required))]
    (b/fail (b/grab nil) (str fn-name " needs " (str/join ", " absent)))))

(defn- program-options
  {:malli/schema [:=> [:cat :map] t/ProgramOptions]}
  [options]
  (into {} (filter (comp some? val)) (select-keys options [:timeout-ms :stream :plain])))

(defn- flake
  {:malli/schema [:=> [:cat :map] :string]}
  [options]
  (or (:flake options) "."))

(defn- nix-run
  "nix run --inputs-from the flake: the program at the version the flake's lock pins."
  {:trace :detail
   :malli/schema [:=> [:cat :string :string] t/Command]}
  [flake-ref package]
  ["nix" "run" "--inputs-from" flake-ref package "--"])

(defn flake-check-command
  {:trace :detail
   :malli/schema [:=> [:cat types/FlakeCheckOptions] t/Command]}
  [options]
  (-> ["nix" "flake" "check" (flake options)]
      (into (program/flag (:no-build options) "--no-build"))))

(defn flake-check
  {:malli/schema [:=> [:cat types/FlakeCheckOptions] (t/bucket-of t/Lines)]}
  [options]
  (program/run (flake-check-command options) (:dir options) (program-options options)))

(defn build
  "The value is the built store paths."
  {:malli/schema [:=> [:cat types/BuildOptions] (t/bucket-of t/Lines)]}
  [{:keys [installables dir] :as options}]
  (or (missing "nix/build" options [:installables])
      (program/run (into ["nix" "build" "--no-link" "--print-out-paths"] installables) dir (program-options options))))

(defn anywhere-ssh-args
  "ssh's options as nixos-anywhere takes them: -i, -p, and --ssh-option for each -o."
  {:trace :detail
   :malli/schema [:=> [:cat [:vector :string]] [:vector :string]]}
  [ssh-options]
  (->> (partition 2 ssh-options)
       (mapcat (fn [[flag value]] [(if (= "-o" flag) "--ssh-option" flag) value]))
       vec))

(defn anywhere-command
  "The host's keys change during an install (Ubuntu, the installer, the new system): a throwaway known_hosts takes
   each one as it comes, keeping them out of yours."
  {:trace :detail
   :malli/schema [:=> [:cat types/AnywhereOptions [:vector :string] :string] t/Command]}
  [{:keys [node target extra-files phases build-on-remote package] :as options} ssh-options known-hosts]
  (-> (nix-run (flake options) (or package "nixpkgs#nixos-anywhere"))
      (into ["--flake" (str (flake options) "#" node)])
      (into (program/option "--extra-files" extra-files))
      (into (program/option "--phases" (some->> (seq phases) (str/join ","))))
      (into (program/flag build-on-remote "--build-on-remote"))
      (into (anywhere-ssh-args ssh-options))
      (into ["--ssh-option" (str "UserKnownHostsFile=" known-hosts)
             "--ssh-option" "StrictHostKeyChecking=accept-new"])
      (conj target)))

(defn anywhere
  {:malli/schema [:=> [:cat types/AnywhereOptions] (t/bucket-of t/Lines)]}
  [options]
  (or (missing "nix/anywhere" options [:node :target])
      (ssh/with-options options
        (fn [ssh-options]
          (ssh/with-throwaway-known-hosts
            (fn [known-hosts]
              (program/run (anywhere-command options ssh-options known-hosts) (:dir options)
                           (program-options options))))))))

(defn deploy-command
  "--ssh-opts always: BatchMode, so it never prompts (it replaces a node's sshOpts). deploy-rs has no switch for
   its colours (NO_COLOR is ignored): :plain strips them from what is kept."
  {:trace :detail
   :malli/schema [:=> [:cat types/DeployOptions [:vector :string]] t/Command]}
  [{:keys [node hostname ssh-user skip-checks dry-activate magic-rollback confirm-timeout plain package] :as options}
   ssh-options]
  (-> (nix-run (flake options) (or package "deploy-rs"))
      (conj (str (flake options) "#" node))
      (into (program/option "--hostname" hostname))
      (into (program/option "--ssh-user" ssh-user))
      (into (program/flag skip-checks "--skip-checks"))
      (into (program/flag dry-activate "--dry-activate"))
      (into (program/option "--magic-rollback" (some-> magic-rollback str)))
      (into (program/option "--confirm-timeout" (some-> confirm-timeout str)))
      (into (program/flag plain "--no-emoji"))
      (into ["--ssh-opts" (str/join " " ssh-options)])))

(defn deploy
  {:malli/schema [:=> [:cat types/DeployOptions] (t/bucket-of t/Lines)]}
  [options]
  (or (missing "nix/deploy" options [:node])
      (ssh/with-options options
        (fn [ssh-options]
          (program/run (deploy-command options ssh-options) (:dir options) (program-options options))))))
