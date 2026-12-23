# version

`fb version` checks a version, and finds or sets it where files write it.
A file says where its version is by the text around it: `(def version "`
before and `")` after, in `build.clj`.

A version is three numbers, `1.2.0`, maybe with a pre-release after a
dash: `1.2.0-rc.1`.

## Commands

| Command | Does | Options |
|---|---|---|
| `fb version check <version>` | The version, when it is one | |
| `fb version find` | The version in each file | `--files` (EDN, below), `--dir` (where the paths are) |
| `fb version write <version>` | Sets the version in each file; the files that changed are the value | `--files`, `--dir` |
| `fb version published <group/artifact> <version>` | Whether that version is on Clojars: `true` or `false` (its pom is there; any answer but found or not found fails) | `--repository-url` (another Maven repository) |

`--files` is a vector of `{:path :before :after}`; a file can be in it more
than once, for each place it writes the version.

```
$ fb version write 0.3.0 --files '[{:path "build.clj" :before "(def version \"" :after "\")"}]'
... INFO    :{:file "build.clj", :was "0.1.0", :now "0.3.0"}

=== Bucket Value ===
["build.clj"]

$ fb version check 0.3
error 1/1 (reported): not a version: 0.3 (a version is like 1.2.0, or 1.2.0-rc.1)

=== Bucket Value ===
nil
```

`write` reads every file first: if one holds no version where it says (or
isn't there, or is a link), it fails and changes nothing.

## In Clojure

```clojure
(require '[fun-bucket.version.core :as version])

(def version-files
  [{:path "build.clj" :before "(def version \"" :after "\")"}
   {:path "README.md" :before "{:mvn/version \"" :after "\"}"}])

(version/check :version "0.3.0")                        ; value: "0.3.0"
(version/find-versions :files version-files)            ; value: [{:path "build.clj" :version "0.2.0"} ...]
(version/write :version "0.3.0" :files version-files)   ; value: ["build.clj" "README.md"]
(version/published :library "io.github.stoating/bucket" :version "0.2.0")   ; value: true
```
