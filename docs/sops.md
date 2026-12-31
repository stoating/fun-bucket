# sops

`fb sops` runs `ssh-to-age` and `sops` themselves (both in the devenv
shell). It covers what giving a new host its secrets takes: the host's age
recipient, which goes in `.sops.yaml`, and re-encrypting the secrets for the
recipients `.sops.yaml` names. fb never decrypts or shows a secret's value.

| Command | Does | Options |
|---|---|---|
| `fb sops recipient` | `ssh-to-age`: the age recipient (`age1...`) of an SSH public key, such as a host key | `--public-key "ssh-ed25519 AAAA..."` or `--public-key-file <file.pub>` |
| `fb sops updatekeys <files...>` | `sops updatekeys -y`: re-encrypts the files for the recipients `.sops.yaml` now names (`-y`, because sops would ask per file) | `--dir` (where `.sops.yaml` is), `--age-key-file`, `--age-key-source source:key` (your age key, to decrypt them; default: sops's own, e.g. `~/.config/sops/age/keys.txt`) |

The age key goes to sops in its environment only (`SOPS_AGE_KEY_FILE`, or
`SOPS_AGE_KEY` from `--age-key-source`/`:age-key`, which stays marked secret
until sops starts).

```bash
fb sops recipient --public-key-file /tmp/fra1-02-files/etc/ssh/ssh_host_ed25519_key.pub
fb sops updatekeys secrets/fra1-02.yaml --dir ~/nixos
```

A real run: fra1-01's live host key gives exactly the recipient its
`.sops.yaml` entry holds.

```
$ fb sops recipient --public-key "$(fb ssh keyscan fra1-01.stoating.com ...)"
=== Bucket Value ===
"age1jm577g8fgqvdu6wujhdssrmfm7nr8nnqhtvgwj2p93fwujj92yvq37pkdf"
```

Adding the recipient to `.sops.yaml` itself is still by hand: the file keeps
its recipients as YAML anchors, and fb doesn't rewrite YAML.

## In Clojure

```clojure
(require '[fun-bucket.sops.core :as sops])

(sops/recipient :public-key-file "/tmp/fra1-02-files/etc/ssh/ssh_host_ed25519_key.pub")
(sops/updatekeys :dir "../nixos" :files ["secrets/fra1-02.yaml"])
```

## Tests

They run the real `age-keygen`, `sops` and `ssh-to-age` in a temporary
folder: a key, a `.sops.yaml`, a file encrypted for it, a new recipient,
`updatekeys`, and a check that the file now names it and still decrypts.
