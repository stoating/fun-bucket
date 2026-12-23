# git

`fb git` runs the git program itself, so every command does exactly what
git does. What fun-bucket adds is the bucket:

- the **value** is what git printed on stdout, as a vector of lines (or
  something more useful where there is one: `config` gives the setting
  itself, `config --list` a map);
- the **logs** show the command that ran (`$ git commit -m Sync`) and what
  git said on stderr (`main -> main` after a push);
- a **failure** (a non-zero exit, git not installed) is a bucket error
  holding git's own message, never an exception.

git must be on `PATH` (it is in the devenv shell). Every command works in
the current directory, or in `--dir` (`:dir` in Clojure).

## Commands

| Command | Does | Options |
|---|---|---|
| `fb git add [paths...]` | `git add` | `-A`/`--all`, `-u`/`--update` |
| `fb git diff [paths...]` | `git diff` | `--staged` (`--cached`), `--stat`, `--name-only`, `--name-status` |
| `fb git config <key> [value]` | `git config` | `-l`/`--list`, `--unset`, `--global` |
| `fb git commit` | `git commit` | `-m`/`--message` (again for more paragraphs), `-a`/`--all`, `--amend`, `--allow-empty`, `--author "Name <email>"`, `--committer "Name <email>"` (commit as them; the repository's config is left as it is) |
| `fb git push [remote] [branch]` | `git push` | `-u`/`--set-upstream`, `--force-with-lease`, `-f`/`--force`, `--tags`, `-n`/`--dry-run` |
| `fb git tag <name>` | `git tag` | `-m`/`--message` (an annotated tag), `--committer "Name <email>"` (tag as them) |
| `fb git head` | `git rev-parse HEAD`: the commit's sha | |
| `fb git branch` | `git rev-parse --abbrev-ref HEAD`: the branch | |
| `fb git root` | `git rev-parse --show-toplevel`: the repository's top folder | |
| `fb git status` | `git status --porcelain`: the local changes, a line each | `--untracked-files no\|normal\|all` |
| `fb git tag-exists <name>` | whether the tag is there (`git tag --list`), or on a remote (`git ls-remote --tags`) | `--remote origin` |

All of them also take `--dir`, and the [output options](output.md) every
command has. `fb git <command> --help` shows them.

```bash
fb git add -A
fb git diff --staged --stat
fb git config user.name               # read it
fb git config user.name "Ann"         # set it
fb git commit -m "Sync" -m "details"
fb git push origin main
fb git commit -m "Release 0.2.0" --committer "Release Bot <bot@example.com>"
fb git tag v0.2.0 -m "Release 0.2.0" --committer "Release Bot <bot@example.com>"
fb git tag-exists v0.2.0 --remote origin
```

The commands that read the repository give a value, not lines:

```
$ fb git status
... INFO    :$ git status --porcelain

=== Bucket Value ===
[" M src/a.clj"]

$ fb git tag-exists v0.2.0
... INFO    :$ git tag --list -- v0.2.0

=== Bucket Value ===
true
```

## In Clojure

`fun-bucket.git.core` has the same functions, with the options as keyword
arguments (true for a flag). Each returns the bucket.

```clojure
(require '[bucket :as b]
         '[fun-bucket.git.core :as git])

(git/add :all true)                                   ; git add --all
(git/diff :staged true :name-only true)               ; value: ["README.md" "notes.md"]
(git/config :key "user.name")                         ; value: "Ann"
(git/config :list true)                               ; value: {"user.name" "Ann", ...}
(git/commit :message ["Sync" "details"] :author "Ann <ann@example.com>")
(git/push :remote "origin" :branch "main" :dir "path/to/repo")
(git/commit :message "Release 0.2.0" :committer {:name "Release Bot" :email "bot@example.com"})
(git/tag :name "v0.2.0" :message "Release 0.2.0" :committer {:name "Release Bot" :email "bot@example.com"})
(git/head)                                            ; value: "a048f34e72b4661065e04b3474635d5b1d30dbf0"
(git/branch)                                          ; value: "main"
(git/status :untracked-files "no")                    ; value: [" M src/a.clj"], [] when clean
(git/tag-exists :name "v0.2.0" :remote "origin")      ; value: true or false
```

They chain with bucket's `pass`: a step after a failed one is skipped, and
the failure (git's message) is in the result.

```clojure
(-> (git/add :paths ["docs"])
    (b/pass (fn [_] (git/commit :message "Update docs")))
    (b/pass (fn [_] (git/push :remote "origin" :branch "main"))))
```

An option that doesn't exist (`:mesage`) throws at once, naming the
function and suggesting the right one: that is a mistake in the code, not
something that happened.

## When git fails

```bash
fb git commit -m "x"      # with nothing staged
```

```
... INFO    :$ git commit -m x
error 1/1 (reported): git commit exited with 1: On branch main
nothing to commit, working tree clean

=== Bucket Value ===
nil
```

The command exits 1. The error entry also holds `:exit`, `:command`,
`:out` and `:err` for code that wants them. Reading a setting that isn't
set says so: `git config: user.name is not set`.
