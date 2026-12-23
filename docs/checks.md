# checks

`fb checks` runs a list of commands (tests, a linter, a build) one by one,
every one of them even after one failed, and says how each went: the
checks a CI job runs, runnable the same way on your machine.

A check is `{:id :lint :name "lint" :run ["clj-kondo" "--lint" "src"]}`: an
id, a name for the report (the id when none), and the program with its
arguments (no shell).

## Commands

| Command | Does | Options |
|---|---|---|
| `fb checks run [ids...]` | Runs the checks (those of the ids given, else all); their results by id are the value | `--file` (EDN holding `{:checks [...]}`), `--checks` (EDN) |
| `fb checks check [ids...]` | The checks that would run, without running them | `--file`, `--checks` |

Each check's result is logged as it finishes; a failed one is an error,
followed by all it printed. The value keeps every result, failed or not:
`:status` (`:passed` or `:failed`), `:exit`, `:seconds`, `:said` (its last
line), `:command`, `:started`, and for a failed check the last 30 lines it
printed under `:output`.

```
$ fb checks run --checks '[{:id :git :name "git version" :run ["git" "--version"]} {:id :broken :run ["git" "nope"]}]'
... INFO    :{:check :git, :status :passed, :exit 0, :seconds 0.0, :said "git version 2.56.1"}
... ERROR   :{:check :broken, :status :failed, :exit 1, :seconds 0.0, :said "\tnotes"}
... INFO    :git: 'nope' is not a git command. See 'git --help'.
... INFO    :
... INFO    :The most similar command is
... INFO    :	notes
... INFO    :{:ran 2, :failed [:broken]}
error 1/1 (reported): check :broken failed: 	notes

=== Bucket Value ===
{:git {:status :passed, :exit 0, :seconds 0.0, :said "git version 2.56.1", ...},
 :broken {:status :failed, :exit 1, :said "\tnotes", :output [...], ...}}
```

## In Clojure

```clojure
(require '[fun-bucket.checks.core :as checks])

(def all [{:id :jvm :name "tests (JVM)" :run ["clojure" "-M:test"]}
          {:id :lint :run ["clj-kondo" "--lint" "src"]}])

(checks/check :checks all :only [:lint])         ; value: the checks that would run
(checks/run :checks all)                         ; value: {:jvm {...} :lint {...}}, failed when one failed
(checks/run :file ".github/flow/checks.edn" :only ["jvm"])

(checks/table :checks all :results results)      ; value: a Markdown table, for a run's summary
(checks/report :checks all :results results)     ; logs each check's row; value true, or failed
```

`:only` takes ids as keywords or text (`:jvm`, `"jvm"`, `":jvm"`). In
`table` and `report`, a check `:only` leaves out is `skipped`; one that has
no result and wasn't left out `did not run`, and fails the report.
