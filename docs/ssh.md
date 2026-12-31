# ssh

`fb ssh` runs the real `ssh`, `rsync` and `ssh-keyscan`, so your
`~/.ssh/config` hosts, keys and agent work as they always do. What
fun-bucket adds is the bucket:

- the **value** is what the program printed on stdout, as a vector of lines;
- the **logs** show the command that ran and what it said on stderr;
- a **failure** (a non-zero exit, a refused host key, a timeout, the program
  not installed) is a bucket error holding the program's own message.

It never prompts: ssh always runs with `BatchMode=yes`, so a missing key or
an unknown host is an error, not a question that hangs a workflow.

## Commands

| Command | Does | Options |
|---|---|---|
| `fb ssh run <host> -- <command...>` | `ssh host -- command` | `--stream`, `--timeout-ms` |
| `fb ssh wait <host> [-- <command...>]` | `ssh host -- true` (or the command) until it succeeds: the host is up and lets us in | `--timeout-ms` (default 5 minutes), `--interval-ms` (default 5 s) |
| `fb ssh rsync <host> <dest> <sources...>` | `rsync --archive --compress --rsh ssh ... sources host:dest` | `--delete`, `--mkpath` (make the dest's missing folders), `--exclude` (again for more) |
| `fb ssh keyscan <host>` | `ssh-keyscan -t ed25519 host`: the host's key, a known_hosts line | `-p`/`--port`, `--types` (again for more), `--connect-timeout` |
| `fb ssh keygen <path>` | `ssh-keygen -t ed25519 -N ''`: a key pair without a passphrase (a host key), its missing folders made private (700); never over an existing key. The value holds both paths and the public part as a pin (`:host-key`) | `--type`, `--comment` |

`run`, `wait` and `rsync` share how they reach the host:

| Option | |
|---|---|
| `-p`/`--port` | the SSH port |
| `-i`/`--identity` | the private key file (only it is offered: `IdentitiesOnly=yes`) |
| `--key-source source:key` | read the private key as a [secret](secrets.md); it is in a private temporary file only while the program runs (`:key` in Clojure takes the key itself, best marked secret) |
| `--host-key "ssh-ed25519 AAAA..."` | pin the host: this key is the only one accepted, and no known_hosts file is read. A line from `keyscan` or a `.pub` file will do |
| `--accept-new-host-key` | trust whatever key the host shows, in a throwaway known_hosts (never yours): for a host being reinstalled, whose key isn't known yet. Not with `--host-key` |
| `--connect-timeout` | seconds to wait for the connection |
| `--timeout-ms` | stop the program after this long, failing the bucket |
| `--stream` | print each line to stderr as it arrives (for long runs), as well as collecting it |

Words after `--` are the remote command, never read as fb's options. The
remote shell reads them joined by spaces, as ssh always does, so quote what
it must not split or expand.

```bash
fb ssh keyscan fra1-01.stoating.com
fb ssh wait root@203.0.113.7 -i ~/.ssh/id_ed25519_protected --accept-new-host-key   # a fresh droplet
fb ssh wait admin@fra1-02 --host-key "ssh-ed25519 AAAA..."                          # after the install
fb ssh keygen /tmp/fra1-02-files/etc/ssh/ssh_host_ed25519_key --comment fra1-02
fb ssh run fra1-01 -- uptime
fb ssh run fra1-01 --host-key "ssh-ed25519 AAAA..." -- hostname
fb ssh rsync fra1-01 /srv/app/releases/abc123 target/app.jar --mkpath
fb ssh run root@203.0.113.7 --key-source env:DEPLOY_SSH_KEY --host-key "$HOST_KEY" -- systemctl restart app
```

A real run:

```
$ fb ssh run fra1-01 --host-key "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIPVbAM8bLgrBm5w8brOfhyD0YzsKwfaFg3grmBODXSFK" -- hostname
INFO    :$ ssh -o BatchMode=yes -o StrictHostKeyChecking=yes -o UserKnownHostsFile=/tmp/fb-ssh10793536395670288427/known_hosts -o GlobalKnownHostsFile=/dev/null -o HostKeyAlias=fb-pinned fra1-01 -- hostname

=== Bucket Value ===
["fra1-01"]
```

With many keys in your agent, give the one the host knows with
`--identity`: ssh offers the agent's keys one by one, and sshd gives up
after six ("Too many authentication failures"). fb adds `IdentitiesOnly=yes`
with it.

## In Clojure

```clojure
(require '[fun-bucket.ssh.core :as ssh])

(ssh/run :host "fra1-01" :command ["systemctl" "is-active" "nginx"])
(ssh/rsync :host "deploy@fra1-01" :sources ["target/app.jar"] :dest "/srv/app/releases/abc123"
           :mkpath true :key-source "env:DEPLOY_SSH_KEY" :host-key host-key :stream true)
(ssh/keyscan :host "fra1-01.stoating.com")
```

## Tests

The tests run a real `sshd` as you, on 127.0.0.1 and a free port, with
throwaway keys (`test/fun_bucket/helpers/test_sshd.clj`). It needs sshd
beside ssh (openssh, in the devenv shell) or at `/usr/sbin/sshd`.
