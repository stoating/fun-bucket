# AGENTS.md

Notes for AI agents (and humans) working on this repository.

## What this is

fun-bucket is a collection of bucketed functions: small wrappers around
existing tools and APIs (the git program, GitHub's REST API, ...) that
return [bucket](https://github.com/stoating/bucket)s. A wrapper adds only
logs and errors as values, a better experience, and composability; it
never reimplements the tool or keeps state of its own. Each one can be run from the
command line or required from another project. It is internal: never
published to Clojars (only bucket is), used from git by its commit (and
tag), e.g. `io.github.stoating/fun-bucket {:git/url
"https://github.com/stoating/fun-bucket.git" :git/sha "..."}`.

It is the tooling library of the bucket family: bucket is the foundation
it builds on, and flow-bucket (CI workflows) is made of its functions with
small glue between them. A function a workflow would need again belongs
here, as a tool, not in a flow.

The maintainer is shaping the structure as it grows: ask before adding a
new kind of thing (a new top-level directory, a new way of declaring tools).

## Layout

```
src/fun_bucket/           no loose files; in a concept's directory only core.clj (the front door), internals in impl/
  _base/                the standard, reusable pieces every tool builds on (the _ keeps it first)
    types/core.clj      the types every tool shares (Dir, Lines, Secret, ...; options, bucket-of)
    input/core.clj      options (keyword args, checked), environment ({:trace false})
    program/core.clj    run any program as a bucket (options: env, stdin, timeout, stream to stderr, plain: no
                        escape codes kept); flag, option, after-dashes to build its args; installed?
    program/impl/       process (ProcessBuilder: env with secrets revealed only there, stdin, output read as it
                        comes, timeout that stops the program and its children)
    http/core.clj       call a JSON API as a bucket (request, json-text); the token's last stop (authorize);
                        :secret-answer marks an answer that is a secret (an OIDC token) as it arrives
    http/impl/          response: the answer as a bucket (value, log line, errors)
    path/core.clj       paths kept inside a folder: relative-path?, path-problem (links), check-paths, file-tree
    edn/core.clj        read-edn: an EDN file as a bucket
    secret/core.clj     lookup ("source:key", always marked secret): reading secrets, for any tool
    ssh/core.clj        reaching a host over SSH, for any tool: ssh-options (BatchMode, port, key, pinned host key),
                        with-options (a key, a pinned host or accept-new in private temporary files while f
                        runs), with-key (:key-source), with-throwaway-known-hosts, host-key, host-name
    ssh/impl/           files (the private folder, the key, known_hosts)
    wait/core.clj       until: an attempt again and again until it is done or the time is up (pause!: tests
                        replace it)
    retry/core.clj      retrying: a function again while it fails (the CLI's --retry, the flows); refusal: a
                        function marked {:fun-bucket/once} is never retried
    secret/impl/        reference (parsing), sources (env, git-credential, keyring, keychain, windows;
                        raw text only in {:trace false} fns), windows (the PowerShell that calls CredRead)
  git/core.clj          front door: add, diff, config, commit, push, tag; head, branch, root, status, tag-exists
  git/impl/             command (running git), changes (add, diff), settings (config), history (commit as a
                        committer, tag, push), state (head, branch, root, status, tag-exists), types
  github/core.clj       front door: request, api, create-issue (reads :credential-source); set-output,
                        add-summary, run-info, workflow-commit (GitHub Actions, from inside a run)
  secret/core.clj       front door of `fb secret`: check (found, never shown), sources (which work here)
  ssh/core.clj          front door: run, wait, rsync, keyscan, keygen (the ssh, rsync, ssh-keyscan, ssh-keygen
                        programs; never prompting)
  ssh/impl/             remote (run, wait, rsync, keyscan, keygen; the connection is _base ssh's), types
  nix/core.clj          front door: flake-check, build, anywhere (nixos-anywhere), deploy (deploy-rs); the last two
                        through nix run --inputs-from the flake, at the versions its lock pins
  nix/impl/             commands, types
  digitalocean/core.clj front door: account, api; droplets, droplet, droplet-create, droplet-delete,
                        droplet-action, wait-for-action, wait-for-droplet, public-ipv4; ssh-keys; records,
                        record-set, record-delete (the REST API with a token, never doctl)
  digitalocean/impl/    client (address, token, all-pages), droplets, domains, account (and api), types
  http/core.clj         front door: check (one GET, judged by status and page), wait (until it passes)
  http/impl/            checks (over _base http's send-request), types
  sops/core.clj         front door: recipient (ssh-to-age), updatekeys (sops updatekeys -y)
  sops/impl/            keys, types
  github/impl/          settings (token, API address, repository), client (GitHub's address and headers over
                        _base http), api (any call from text), issues, actions (outputs, summary, run info),
                        workflow (which reusable workflow runs, at which commit: the job's OIDC token), types
  files/core.clj        front door: check-paths, copy (never through links), empty-dir, read-edn
  files/impl/           copying (copy, empty-dir), types
  version/core.clj      front door: check, find-versions, write (a version between markers in files), published
                        (whether a library's version is on Clojars)
  version/impl/         files, repository (a Maven repository: the version's pom there), types
  checks/core.clj       front door: check, run (every check, results kept when one fails), table, report
  checks/impl/          plan (which checks), running, report, types
test/                   mirrors src (front-door tests check options; the parts' tests the behaviour)
  schema_check.clj      checks every call of a typed function against its type while the tests run (misusing: on
                        purpose, unchecked)
  fun_bucket/helpers/   fake_github (an in-memory GitHub), test_dirs, test_repos (real git repositories and bare
                        remotes), secret_store (a throwaway git credential store), test_sshd (a real sshd as you,
                        on 127.0.0.1), fake_digitalocean (an in-memory DigitalOcean)
cli/                    fb, the command line: its own babashka project (cli/bb.edn: tasks; cli/deps.edn: its paths
                        and the library, so a workflow can run fb from a commit, :deps/root "cli")
  src/fun_bucket/cli/core.clj          the runner: finds the command, parses, checks needs, loads the tool (traced with --trace), spills
  src/fun_bucket/cli/impl/             commands (the rows, finding one), help, options (fb's own), arguments (parsing),
                                       needs, tracing (what --trace records), output (spill with fb's options)
  src/fun_bucket/cli/commands.edn      each top-level word (git, github, files, version, checks, secret, ssh, nix,
                                       digitalocean, http, sops) and the file of its commands, in help order
  src/fun_bucket/cli/commands/         git.edn, github.edn, files.edn, version.edn, checks.edn, secret.edn,
                                       ssh.edn, nix.edn, digitalocean.edn, http.edn, sops.edn: one row
                                       per command
  test/fun_bucket/cli/                 the CLI's tests, mirroring src (they reuse test/'s helpers)
docs/                   for users: git.md, github.md, files.md, version.md, checks.md, ssh.md, nix.md,
                        digitalocean.md, http.md, sops.md (the commands, in the CLI and in Clojure), secrets.md,
                        output.md (formats, files, --trace)
bb/                     babashka scripts for developers (agent_config, lib_tests, types_sync: the end of each tool
                        function's docstring, from its type); bb.edn runs them
.github/workflows/      test.yml (CI: flow-bucket's checks flow)
.github/flow/           checks.edn (the checks CI runs: both test suites, the CLI's tests and build, the bb/ tests,
                        the docstrings in step with the types, lint)
```

Rules for the layout:
- No loose files under `src/fun_bucket/`: every concept is a directory
  holding only `core.clj`, its public front door (`git/core.clj` is
  `fun-bucket.git.core`), and `impl/` for the rest. A tool (git, github,
  ...) gets its own directory; anything another tool could reuse (reading
  options, running a program, calling an HTTP API, secrets) goes in
  `_base/` instead, and the tool keeps only what is its own (git's
  commands, GitHub's address and headers). Front doors read and check keyword options
  (`bucket.opts`) and pass a map to the internals. The internals are small
  files by concept (not one per function); a new function goes into the
  concept it belongs to, or a new concept file.
- Tools are plain library functions in `src/`: keyword options in, a bucket
  out, no command-line code. The CLI knows no tool: a tool becomes a
  command by adding a row to its group's file in `cli/.../commands/`; a
  new group is a new file there and a line in `commands.edn`.
- A command's `:needs` (environment variables, programs, libraries) are
  checked when it runs, and only then is its namespace loaded. Libraries
  only one tool uses go in its `:needs :deps`, not in `deps.edn`.
- `fb --trace all` records every function of the tool's namespace and of
  the fun-bucket namespaces it requires; `--trace` (steps) and `--trace
  calls` only the public ones. A public function that is a small helper
  (builds an argument, formats a line) carries `{:trace :detail}` so it
  shows only at `all`. A function can carry `{:bucket/show-return f}`
  (bucket's) to choose what its `returning:` line shows of its value (a
  returned bucket's value; its logs show inside the call). Secrets stay marked
  (`bucket.log.secret/mark`) until the moment they are used; a function
  that must hold one unmarked (reads it, or builds the header from it)
  carries `{:trace false}` metadata and is left out of traces. The CLI's
  `tracing` and `secret-check` tests check a traced run never prints a
  secret: keep them passing when adding a tool or a secret source. A
  function holding raw secret text must not be reachable through a
  function value captured at load time (store vars, `#'f`), or `--trace`
  can't see around it.
- A front door that must not run twice (a second try would make a second
  droplet, a second issue, or erase again) carries `{:fun-bucket/once
  true}` in its metadata, or `:unless-get` when it is an API call safe to
  repeat only as a GET. `--retry` and `_base/retry` refuse it. A new tool
  decides this for each function: say so in docs/retry.md.
- Reading a secret never prompts: git runs with GIT_TERMINAL_PROMPT=0,
  empty GIT_ASKPASS/SSH_ASKPASS and GCM_INTERACTIVE=never. Tests that read
  missing credentials must not open a window on a developer's desktop.
- Everything here runs in babashka. The library also runs on the JVM;
  the CLI is babashka only.
- Wrap the real tool: git commands run the git program (through
  `fun-bucket.-base.program.core`); GitHub calls use its REST API with a token, never
  the `gh` program; DigitalOcean's likewise, never `doctl`.

## Code style

Follow bucket's AGENTS.md (<https://github.com/stoating/bucket/blob/main/AGENTS.md>),
"Code style" and "Behavioural contracts": plain readable code, no macros, no
`#(...)`, pipelines with `->`/`->>`, keyword options read with
`bucket.opts/keyword-args`, failures as bucket errors rather than exceptions.
The code must load and run in babashka as well as on the JVM.

Except for docstrings: unlike bucket, fun-bucket keeps them short and
lets the code speak. One line per namespace; at most one line for a
public function whose name doesn't say it; none for private helpers,
unless there is a non-obvious why (`{:trace false}` because it holds the
token). A tool's front door is the exception: each public function has a
line of prose, and below it, from an `Options:` line on, a part `bb
types:sync` writes from its type (see Types); don't write option lists by
hand.

Types: fun-bucket is typed, as bucket is: every function, private ones
too, carries `{:malli/schema [:=> [:cat args...] ret]}`, written as plain
data, so the library needs malli only for its tests. A tool's own types
(its options, what it returns) are in its `impl/types.clj`, the shared ones
in `_base/types/core.clj`, over bucket's (`bucket.types`). A front door's
schema takes `(t/options types/TheOptions)`, the keyword arguments of that
map, and returns `(t/bucket-of value)`. A type says what a function is for:
a value it checks itself and fails on gracefully (a check without an `:id`,
a missing `:name`) is still outside its type, and a test that gives one
wraps the call in `misusing`. Never widen a type to make a test pass. The
tests run with every typed function instrumented (`clojure -M:test` and `bb
test:lib`); `every-function-is-typed` fails for a function without one.
What a `{:trace false}` function was given or returned is never shown when
it breaks its type. flow-bucket, which uses fun-bucket, is not typed.

The options types are where an option is described: each key of a front
door's options map carries a `:description` (`[:dir {:optional true
:description "The repository's directory (default: the current one)"}
t/Dir]`), in words that read well in Clojure and on the command line.
From them and the front door's schema, `bb types:sync` (bb/types_sync.clj)
writes the end of each docstring of `src/fun_bucket/<tool>/core.clj`: the
options (the required ones marked), what it returns, and every named type
those use, all the way down. It reads the source, so types keep their
names; two types of one name in one docstring fail it (rename one). It
fails too for an option without a `:description` or a public function
without a docstring. After changing a front door or an options type, run
`bb types:sync`; `bb types:check` (CI) fails when a docstring is stale.
`fb <command> --help` shows the same `:description` for an option whose
row gives no `:desc`; a row keeps `:desc` only for the command line's own
words (`--into`, "again for more", an EDN example).

## Working on it

Development happens in the devenv shell (`devenv shell`, or direnv): it
provides every tool at the version in `devenv.lock`, on Linux, macOS and
Windows through WSL. Scripts for developers are written for babashka, not
bash, so they don't depend on the platform's shell.

- Run all tests: `clojure -M:test`, then `bb test:lib` (the same suite
  under babashka; `*_jvm_test.clj` files are skipped), `bb test:cli` and
  `bb test:bb`. Tests never reach GitHub: they use `fake_github.clj`, and
  the git tests use real repositories in temporary directories (git must
  be on PATH, as it is in the devenv shell and on GitHub's runners). The ssh tests run a real sshd on
  127.0.0.1 (openssh in the devenv shell, /usr/sbin/sshd on GitHub's runners).
- Build the CLI: `bb build:cli` writes `target/fb.jar` and `target/fb`; in
  the devenv shell `fb` runs it. `bb --config cli/bb.edn fb ...` runs it
  from source.
- Lint: `clj-kondo --lint src test bb cli/src cli/test` should
  report no warnings.
- REPL: `clojure -M:nrepl` (or `devenv up`) starts nREPL with CIDER
  middleware and writes `.nrepl-port`; clojure-mcp (the `:mcp` alias)
  connects through it. Each developer lists their agents in
  `devenv.local.nix` (not committed; see `devenv.local.nix.example`), and
  the shell installs them and runs `agent-config` for them. The agent names
  live in `agentPackages` in `devenv.nix` and `agents` in
  `bb/agent_config.clj`: keep them in step.
- Docs: the README has only the three examples (a command, the same with
  --trace, a function in code) and links; what each command and option
  does is in `docs/`. A new command or option updates its page there, and
  examples show output from a real run. The function's docstring comes
  from its type: `bb types:sync`.
- The devenv setup and bb/ scripts are copies of bucket's. A fix to them
  probably belongs in all three repositories.
- CI: `.github/workflows/test.yml` calls flow-bucket's reusable checks
  workflow; the checks are listed in `.github/flow/checks.edn` (a new check
  is a line there). Run them locally with
  `bb --config ../flow-bucket/bb.edn flow start checks .github/flow/checks.edn`,
  then `... flow checks/01-run` and `... flow checks/02-report`. The flow pins the
  Clojure CLI and babashka to the versions in `devenv.lock`: when devenv
  updates them, set the new versions in `.github/flow/checks.edn`
  (`:tools {:clojure-cli ... :bb ...}`, over flow-bucket's defaults).
- Nothing is committed unless asked.
