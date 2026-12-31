# fun-bucket
bucketed functions for use as a cli tool or to import into your existing project

Each function is a small wrapper around a tool or API you already know
(the git program, GitHub's REST API) that returns a
[bucket](https://github.com/stoating/bucket): the value, the log of what
happened, and the errors, never an exception. The same functions run on
the command line as `fb`, or from your own code.

## On the command line

Build `fb` once in the devenv shell (`bb build:cli`), then:

```bash
fb git add -A
fb git diff --staged --stat
```

```
... INFO    :$ git add --all

=== Bucket Value ===
[]
... INFO    :$ git diff --staged --stat

=== Bucket Value ===
[" README.md | 2 +-"
 " notes.md  | 1 +"
 " 2 files changed, 2 insertions(+), 1 deletion(-)"]
```

Each command logs what it ran, shows git's output as the value, and exits
1 with git's own message when it fails. Add `--trace` to see the
functions the command calls, with their arguments and what they returned
(`--trace calls` for only the calls, `--trace all` for every helper too):

```bash
fb git config user.name --trace
```

```
... INFO    :--> fun-bucket.git.core/config
... INFO    :    args: [:key "user.name"]
... INFO    :    --> fun-bucket.git.impl.settings/config
... INFO    :        args: [{:key "user.name"}]
... INFO    :        --> fun-bucket.git.impl.command/run
... INFO    :            args: [nil ["config"] nil ["--get" "user.name"]]
... INFO    :            --> fun-bucket.-base.program.core/run
... INFO    :                args: [["git" "config" "--get" "user.name"] nil]
... INFO    :                $ git config --get user.name
... INFO    :                returning: ["Ann"]
... INFO    :            <-- fun-bucket.-base.program.core/run (fun-bucket.git.impl.command/run)
... INFO    :            returning: (passing previous result)
... INFO    :        <-- fun-bucket.git.impl.command/run (fun-bucket.git.impl.settings/config)
... INFO    :        returning: "Ann"
... INFO    :    <-- fun-bucket.git.impl.settings/config (fun-bucket.git.core/config)
... INFO    :    returning: "Ann"
... INFO    :<-- fun-bucket.git.core/config

=== Bucket Value ===
"Ann"
```

`fb --help` lists the commands; `fb git commit --help` shows one's options.

## In your code

The functions return buckets, so your own functions slot in between them.
Here an existing function writes the commit message from the staged files:

```clojure
(require '[bucket :as b]
         '[bucket.spouts :as spouts]
         '[clojure.string :as str]
         '[fun-bucket.git.core :as git])

(defn commit-message
  "Your existing code: a commit message for the files that changed."
  [files]
  (str "Update " (str/join ", " files)))

(-> (git/diff :staged true :name-only true)                  ;; a bucket: the staged files
    (b/stir-in commit-message)                                ;; your function, on the value
    (b/pass (fn [message] (git/commit :message message)))     ;; commit with it
    (spouts/spill))                                           ;; print logs, errors, value
```

```
... INFO    :$ git diff --staged --name-only
... INFO    :$ git commit -m "Update README.md, notes.md"

=== Bucket Value ===
["[main 7a847e8] Update README.md, notes.md"
 " 2 files changed, 2 insertions(+), 1 deletion(-)"
 " create mode 100644 notes.md"]
```

If the diff fails, `commit-message` and the commit are skipped, and the
result holds git's error.

## Documentation

- [git](docs/git.md): add, diff, config, commit (as a committer), push, tag; head, branch, root, status, tag-exists
- [GitHub](docs/github.md): issues and any REST API call; the token; step outputs, the run's summary and run info in GitHub Actions
- [Files](docs/files.md): paths kept inside a folder, copying folders (never through links), emptying one, reading EDN
- [Versions](docs/version.md): checking a version, finding and setting it in files
- [Checks](docs/checks.md): running a list of commands, all of them, and reporting how they went
- [ssh](docs/ssh.md): running commands on a host and waiting until it answers, sending files with rsync, reading, pinning and making host keys
- [nix](docs/nix.md): flake checks, builds, installing NixOS on a machine (nixos-anywhere), deploying it (deploy-rs)
- [DigitalOcean](docs/digitalocean.md): droplets (create, wait, resize, delete, their address), SSH keys, DNS records
- [http](docs/http.md): is a site up: one check, or waiting until it passes
- [sops](docs/sops.md): a host's age recipient, re-encrypting secrets for new recipients
- [Secrets](docs/secrets.md): tokens from the environment, git's credential helper, the Linux keyring, the macOS Keychain or Windows Credential Manager
- [Retry](docs/retry.md): `--retry` on every command, and the commands that run once
- [Output](docs/output.md): formats (text, JSON lines, Elastic, OpenTelemetry), files, `--trace`

## Developing fun-bucket

Work in the [devenv](https://devenv.sh) shell (`devenv shell`, or direnv):
it provides every tool at the version in `devenv.lock`, on Linux, macOS and
Windows through WSL.

```bash
clojure -M:test              # the test suite
clojure -M:nrepl             # an nREPL with CIDER middleware
bb test:lib                  # the test suite again, under babashka
bb test:bb                   # the tests of the babashka scripts in bb/
bb test:cli                  # the tests of fb, the command line
bb build:cli                 # build target/fb.jar and target/fb; then fb ... in the shell
```

Coding agents can evaluate code in that REPL through
[clojure-mcp](https://github.com/bhauman/clojure-mcp). Choose the ones you
use in your own `devenv.local.nix` (not committed), copied from
`devenv.local.nix.example`:

```bash
cp devenv.local.nix.example devenv.local.nix   # then edit: agents = [ "claude" "codex" ];
```

On entering the shell, devenv installs those agents and runs
`agent-config` for them, which writes each one's clojure-mcp config
(`.mcp.json`, `.codex/config.toml`, `.gemini/settings.json`; none is
committed).

Contributors, human or agent, should read [AGENTS.md](AGENTS.md).
