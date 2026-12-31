# nix

`fb nix` runs `nix` itself, and runs nixos-anywhere and deploy-rs with
`nix run --inputs-from <flake>`: each runs at the version the flake's own
lock pins (`nixpkgs#nixos-anywhere`, the `deploy-rs` input), so there is
nothing to install and CI runs what you run. `--package` picks another.

What fun-bucket adds is the bucket:

- the **value** is what the program printed on stdout, as a vector of lines
  (`build`: the store paths);
- the **logs** show the command that ran and what it said on stderr;
- a **failure** (a non-zero exit, a timeout, nix not installed) is a bucket
  error holding the program's own message.

nix must be on `PATH`, with flakes on. Every command runs in the current
directory, or in `--dir`; `--flake` defaults to `.`.

## Commands

| Command | Does | Options |
|---|---|---|
| `fb nix flake-check [flake]` | `nix flake check` (with deploy-rs's `deployChecks`, when the flake has them) | `--no-build` |
| `fb nix build <installables...>` | `nix build --no-link --print-out-paths`: the store paths | |
| `fb nix anywhere <node> <target>` | **erases** `target` and installs the flake's `node`: `nixos-anywhere --flake <flake>#<node>` | `--extra-files <dir>` (e.g. the pre-generated `etc/ssh` host key), `--phases` (again for more: kexec, disko, install, reboot), `--build-on-remote` |
| `fb nix deploy <node>` | deploy-rs: `deploy <flake>#<node>`, with magic rollback | `-s`/`--skip-checks`, `--dry-activate`, `--magic-rollback true\|false`, `--confirm-timeout`, `--hostname`, `--ssh-user`, `--plain` (clean logs: no emoji, no colours) |

All of them take `--timeout-ms` and `--stream` (print each line to stderr as
it arrives: an install takes about ten minutes).

`anywhere` and `deploy` reach the host as [`fb ssh`](ssh.md) does, never
prompting: `-p`/`--port`, `-i`/`--identity`, `--key-source source:key` (the
private key, in a private temporary file only while it runs) and
`--connect-timeout`. `deploy` also takes `--host-key` to pin the host;
its ssh options go to deploy-rs as `--ssh-opts`, which replaces a node's
`sshOpts`. `anywhere` can't pin: the host's key changes during the install
(Ubuntu, then the installer, then the new system), so it uses a throwaway
known_hosts that takes each key as it comes and keeps them out of yours.

```bash
fb nix flake-check --no-build
fb nix build .#nixosConfigurations.fra1-01.config.system.build.toplevel
fb nix deploy fra1-01 --dry-activate --plain
fb nix deploy fra1-01 --key-source env:DEPLOY_SSH_KEY --host-key "$HOST_KEY" --stream
fb nix anywhere fra1-01 root@203.0.113.7 --extra-files /tmp/fra1-01-files --stream
```

A real run:

```
$ fb nix build .#nixosConfigurations.fra1-01.config.system.build.toplevel
INFO    :$ nix build --no-link --print-out-paths .#nixosConfigurations.fra1-01.config.system.build.toplevel

=== Bucket Value ===
["/nix/store/kgss06b8qrnk48swkwyp1z2s5zhfck7z-nixos-system-fra1-01-27.05.20261201.c555305"]
```

deploy-rs colours its log lines and has no switch to stop it (it ignores
`NO_COLOR`). `--plain` passes `--no-emoji` and strips the escape codes from
the lines fb keeps (the logs, the value, a log file); with `--stream`, the
lines printed live keep their colours for the terminal:

```
INFO    :[deploy] [INFO] Copying profile `system` to node `fra1-01`
INFO    :[remote] would activate the configuration...
INFO    :[deploy] [INFO] Completed dry-activate!
```

## In Clojure

```clojure
(require '[fun-bucket.nix.core :as nix])

(nix/flake-check :dir "../nixos")
(nix/build :dir "../nixos" :installables [".#nixosConfigurations.fra1-01.config.system.build.toplevel"])
(nix/deploy :dir "../nixos" :node "fra1-01" :key-source "env:DEPLOY_SSH_KEY" :host-key host-key :stream true)
```

## Tests

`flake-check` and `build` run the real nix on a flake with no inputs
(nothing to download). Without nix on `PATH` those tests print that they
were skipped. `anywhere` and `deploy` are tested by the commands they build:
running them would erase or change a machine.
