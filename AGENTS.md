# AGENTS.md

Notes for AI agents (and humans) working on this repository.

## What this is

fun-bucket is a collection of bucketed functions: small wrappers around
existing tools and APIs (the git program, GitHub's REST API, ...) that
return [bucket](https://github.com/stoating/bucket)s. A wrapper adds only
logs and errors as values, a better experience, and composability; it
never reimplements the tool or keeps state of its own. Each one can be run from the
command line or required from another project. It is published to Clojars
as `io.github.stoating/fun-bucket`.

The maintainer is shaping the structure as it grows: ask before adding a
new kind of thing (a new top-level directory, a new way of declaring tools).

## Layout

```
src/fun_bucket/           no loose files; in a concept's directory only core.clj (the front door), internals in impl/
  _base/                the standard, reusable pieces every tool builds on (the _ keeps it first)
    input/core.clj      options (keyword args, checked), environment ({:trace false})
    program/core.clj    run any program as a bucket; flag, option, after-dashes to build its args; installed?
    http/core.clj       call a JSON API as a bucket (request, json-text); the token's last stop (authorize)
    http/impl/          response: the answer as a bucket (value, log line, errors)
    secret/core.clj     lookup ("source:key", always marked secret): reading secrets, for any tool
    secret/impl/        reference (parsing), sources (env, git-credential, keyring, keychain, windows;
                        raw text only in {:trace false} fns), windows (the PowerShell that calls CredRead)
  git/core.clj          front door: add, diff, config, commit, push
  git/impl/             command (running git), changes (add, diff), settings (config), history (commit, push)
  github/core.clj       front door: request, api, create-issue; reads :credential-source
  secret/core.clj       front door of `fb secret`: check (found, never shown), sources (which work here)
  github/impl/          settings (token, API address, repository), client (GitHub's address and headers over
                        _base http), api (any call from text), issues
test/                   mirrors src (front-door tests check options; the parts' tests the behaviour)
  fun_bucket/helpers/   fake_github (an in-memory GitHub), test_dirs, test_repos (real git repositories and bare
                        remotes), secret_store (a throwaway git credential store)
cli/                    fb, the command line: its own babashka project (cli/bb.edn), depending on the library
  src/fun_bucket/cli/core.clj          the runner: finds the command, parses, checks needs, loads the tool (traced with --trace), spills
  src/fun_bucket/cli/commands.edn      each top-level word (git, github, secret) and the file of its commands, in help order
  src/fun_bucket/cli/commands/         git.edn, github.edn, secret.edn: one row per command
  test/fun_bucket/cli/                 the CLI's tests (they reuse test/'s helpers)
docs/                   for users: git.md, github.md (the commands, in the CLI and in Clojure), secrets.md, output.md (formats, files, --trace)
bb/                     babashka scripts for developers (agent_config, lib_tests); bb.edn runs them
build.clj               the library jar and the Clojars deploy (`clojure -T:build jar|deploy`)
.github/workflows/      test.yml (CI: flow-bucket's checks flow)
.github/flow/           checks.edn (the checks CI runs: both test suites, the CLI's tests and build, the bb/ tests, lint)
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
- Reading a secret never prompts: git runs with GIT_TERMINAL_PROMPT=0,
  empty GIT_ASKPASS/SSH_ASKPASS and GCM_INTERACTIVE=never. Tests that read
  missing credentials must not open a window on a developer's desktop.
- Everything here runs in babashka. The library also runs on the JVM;
  the CLI is babashka only.
- Wrap the real tool: git commands run the git program (through
  `fun-bucket.-base.program.core`); GitHub calls use its REST API with a token, never
  the `gh` program.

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
token). No option lists (they are in `docs/`) and no `:malli/schema`.

## Working on it

Development happens in the devenv shell (`devenv shell`, or direnv): it
provides every tool at the version in `devenv.lock`, on Linux, macOS and
Windows through WSL. Scripts for developers are written for babashka, not
bash, so they don't depend on the platform's shell.

- Run all tests: `clojure -M:test`, then `bb test:lib` (the same suite
  under babashka; `*_jvm_test.clj` files are skipped), `bb test:cli` and
  `bb test:bb`. Tests never reach GitHub: they use `fake_github.clj`, and
  the git tests use real repositories in temporary directories (git must
  be on PATH, as it is in the devenv shell and on GitHub's runners).
- Build the CLI: `bb build:cli` writes `target/fb.jar` and `target/fb`; in
  the devenv shell `fb` runs it. `bb --config cli/bb.edn fb ...` runs it
  from source.
- Lint: `clj-kondo --lint src test bb build.clj cli/src cli/test` should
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
  examples show output from a real run.
- The devenv setup and bb/ scripts are copies of bucket's. A fix to them
  probably belongs in all three repositories.
- CI: `.github/workflows/test.yml` calls flow-bucket's reusable checks
  workflow; the checks are listed in `.github/flow/checks.edn` (a new check
  is a line there). Run them locally with
  `bb --config ../flow-bucket/bb.edn flow start checks .github/flow/checks.edn`,
  then `... flow checks/run` and `... flow checks/report`. The flow pins the
  Clojure CLI and babashka to the versions in `devenv.lock`: when devenv
  updates them, set the new versions in `.github/flow/checks.edn`
  (`:tools {:clojure-cli ... :bb ...}`, over flow-bucket's defaults).
- Nothing is committed unless asked.
