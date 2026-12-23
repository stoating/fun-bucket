# Output

Every `fb` command ends the same way: it spills its bucket (bucket's
`spill`). By default the logs, any errors and the value go to the screen,
as text, and the command exits 1 when the bucket failed. These options
change that; every command takes them.

| Option | What it does |
|---|---|
| `--stdout` | the parts printed on screen, separated by commas: `logs`, `errors`, `value` (the default), `id`, `name`, `meta`, `bucket` (the whole bucket, as data), `traces` (the traced calls as OpenTelemetry spans, OTLP JSON), or `none` |
| `--file` | the parts written to files, one file each: the same parts; `none` by default |
| `--stdout-format` | logs and errors on screen as `text` (default), `json-lines`, `ecs` (Elastic Common Schema) or `otel` (OpenTelemetry logs, OTLP JSON) |
| `--file-format` | logs and errors in files, the same formats: `json-lines` by default |
| `--out-dir` | the directory for files (default the current directory) |
| `--out-name` | the base of the file names (default the bucket's id) |
| `--no-timestamp` | leave the timestamp out of file names |
| `--spacing` | spaces per nesting level in text logs (default 4) |
| `--stack-frames` | lines of an error's stack trace, in every format: a number (default 5) or `all`; the rest becomes `... N more frames` |
| `--trace-lines` | lines of each `args:` and `returning:` in a trace: a number, or `all` to cut none (default 8 and 4 with `steps`, 40 with `all`) |
| `--trace` | record the functions the command calls: `steps` (alone), `calls` or `all` (below) |

```bash
fb git push origin main --stdout-format otel                       # OpenTelemetry logs on screen
fb git push origin main --stdout none --file logs,errors,value --file-format ecs --out-dir build/logs
fb git push origin main --stdout value --file logs,errors          # value on screen, logs and errors in JSON lines files
fb git config --list --stdout none --file traces --out-dir build/otel   # spans only
```

Listing `traces` in `--stdout` or `--file` turns on `--trace`. A part in
both goes to both. A file is named `<timestamp>-<name>-<part>`, and each
file's path is printed: with `--out-dir build --out-name run
--no-timestamp --file logs,value`, the logs go to `build/run-logs.jsonl`
and the value to `build/run-value.edn`. Without `--out-dir`, files go in
the current directory: in a repository, give `--out-dir` or ignore them in
`.gitignore`.

## --trace

`--trace` records the functions of fun-bucket the command calls, using
bucket's `trace!` and `fill`, without changing them: `--> name` going in,
its `args:`, its `returning:` value and `<-- name` coming out, nested by
depth. The command's own logs show inside the call that wrote them.

How much it records is its level:

| Level | Functions | Lines |
|---|---|---|
| `--trace` (or `--trace steps`) | the public ones, not small helpers | `args:` cut to 8 lines, `returning:` to 4 |
| `--trace calls` | the same | only `-->` and `<--`: the call tree |
| `--trace all` | every one, private ones and helpers too | everything, in full |

A small helper is a public function marked `{:trace :detail}` (building an
argument, formatting a line): it shows only with `--trace all`.

A function that returns a bucket shows that bucket's value on its
`returning:` line, or, when it failed, its errors on its `<--` line; its
log lines are already inside the call. At every level, a call that hands
up the very collection the call before it returned shows `returning:
(passing previous result)` instead of printing it again.

A function can choose what its `returning:` line shows with
`{:bucket/show-return f}` metadata: `(f value)` is shown instead of the
value, e.g. `count` to show only how many there are. Both come from
bucket's tracing (`fill`), so they work the same in your own code.

`--trace calls` doesn't record the arguments and return values (fill's
`:record-fn`, a bucket recording function); the other levels record them
whole, and the cuts in the table are only what is printed of them
(spill's `:log-fn`, a bucket log function), so `--file bucket` still has
every argument and return value. Secrets are
redacted when a call is recorded: marked values, and keys and text that
look secret (`:token`, a URL's password, `Bearer ...`); `:credential-source`
stays readable, as it only names where the token comes from. Skipped
steps (after a failure) are never printed: the error says why already.

`fb git config user.name --trace`:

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

`fb git config user.name --trace calls`:

```
... INFO    :--> fun-bucket.git.core/config
... INFO    :    --> fun-bucket.git.impl.settings/config
... INFO    :        --> fun-bucket.git.impl.command/run
... INFO    :            --> fun-bucket.-base.program.core/run
... INFO    :                $ git config --get user.name
... INFO    :            <-- fun-bucket.-base.program.core/run (fun-bucket.git.impl.command/run)
... INFO    :        <-- fun-bucket.git.impl.command/run (fun-bucket.git.impl.settings/config)
... INFO    :    <-- fun-bucket.git.impl.settings/config (fun-bucket.git.core/config)
... INFO    :<-- fun-bucket.git.core/config

=== Bucket Value ===
"Ann"
```

`--trace all` adds `input.core/options`, `program.core/flag`,
`settings/get-setting`, `program.core/finished` and the rest, each with
its whole return. Secrets never show, at any level: a token is
`<redacted>` wherever it is passed. With `traces` in `--stdout` or
`--file`, the same calls are written as OpenTelemetry spans, for a trace
viewer (without `--trace`, at `steps`).
