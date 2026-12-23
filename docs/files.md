# files

`fb files` works with files and folders the way a release or a mirror
needs to: every path stays inside the folder it names, and nothing is read
or written through a link, which could reach a file outside it (and
publish it).

## Commands

| Command | Does | Options |
|---|---|---|
| `fb files check-paths <paths...>` | Each path is relative, without `..`, not a link and not led out by one; the paths are the value | `--root` (default: here), `--exist` (each must be there too) |
| `fb files copy <from> [to]` | Copies a file or folder into `--into` (at `to`, default its top), after checking it holds no link; the copies, counted, are the value | `--into`, `--exclude` (a path inside `from`; again for more), `--root`, `-n`/`--dry-run` (only check) |
| `fb files empty-dir <dir>` | Deletes everything in the folder but what `--keep` names; the names removed are the value. It refuses the folder it runs in, or one around it | `--keep` (again for more) |
| `fb files read-edn <path>` | Reads an EDN file | |

```
$ fb files check-paths build.clj /etc/passwd ../up nowhere.txt --exist
error 1/3 (reported): "/etc/passwd" is not a path inside . (relative, without ..)
error 2/3 (reported): "../up" is not a path inside . (relative, without ..)
error 3/3 (reported): there is no nowhere.txt in .

=== Bucket Value ===
nil

$ fb files copy plugin . --into ../target --exclude evals
... INFO    :{:from "plugin", :to ".", :files 1, :copied-into "../target"}

=== Bucket Value ===
[{:from "plugin", :to ".", :files 1}]
```

Every problem is its own error, and a copy checks all its sources before
copying anything: a source that isn't there, or holds a link, fails it
with nothing copied.

## In Clojure

```clojure
(require '[fun-bucket.files.core :as files])

(files/check-paths :paths ["build.clj" "README.md"] :root "." :exist true)
(files/copy :copies [{:from "plugin" :to "." :exclude ["evals"]}
                     {:from "LICENSE" :to "LICENSE"}]
            :into ".flow/target")                      ; value: [{:from "plugin" :to "." :files 3} ...]
(files/empty-dir :dir ".flow/target" :keep [".git"])  ; value: the names removed
(files/read-edn :path ".github/flow/checks.edn")
```

`:copies` makes several copies at once, all checked first; `:from`, `:to`
and `:exclude` make one.
