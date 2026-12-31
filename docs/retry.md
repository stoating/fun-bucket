# Retry

Every `fb` command takes `--retry N`: when it fails, it runs again, up to N
more times, `--retry-interval-ms` apart (default 2 s). Every try's logs are
kept, with a warning before each retry; the value and errors are the last
try's.

| Option | What it does |
|---|---|
| `--retry N` | try again while it fails, up to N more times (default: no retry) |
| `--retry-interval-ms` | how long to wait between tries (default 2000) |

```
$ fb http check https://staging.stoating.com/ --retry 2 --retry-interval-ms 500
INFO    :GET https://staging.stoating.com/ -> 502
WARNING :try 1 of 3 failed (GET https://staging.stoating.com/ -> 502: expected 2xx); trying again
INFO    :GET https://staging.stoating.com/ -> 502
WARNING :try 2 of 3 failed (GET https://staging.stoating.com/ -> 502: expected 2xx); trying again
INFO    :GET https://staging.stoating.com/ -> 502
error 1/1 (reported): GET https://staging.stoating.com/ -> 502: expected 2xx
```

## Commands that run once

Some commands must not run twice: if the first try did its work but its
answer was lost, a second would do it again. Those refuse `--retry`, before
anything runs:

| Command | Why |
|---|---|
| `fb digitalocean droplet create` | a second droplet |
| `fb github issue create` | a second issue |
| `fb nix anywhere` | erases and installs again; retry by hand, with `--phases` for what is left |
| `fb github api`, `fb digitalocean api` | any method but GET could do its work twice (a GET is retried) |

```
$ fb digitalocean droplet create x ... --retry 2
error 1/1 (reported): fb digitalocean droplet create: --retry refused: fun-bucket.digitalocean.core/droplet-create runs once: retrying it could do it twice
```

Every other command is safe to repeat, or fails harmlessly the second time
(a push that is already there, a record that already holds its value). `fb
ssh run` repeats your remote command: retry only a command that may run
twice.

Waiting for something to become ready is not a retry: `fb ssh wait`, `fb
http wait`, `fb digitalocean droplet wait` and `action wait` try until a
deadline instead.

## In Clojure

```clojure
(require '[fun-bucket.-base.retry.core :as retry]
         '[fun-bucket.github.core :as github])

(retry/retrying #'github/api [:path "/repos/o/r"] {:times 3 :interval-ms 1000})
```

Give the var (`#'github/api`), not a function value, so `retrying` sees its
`{:fun-bucket/once}` mark and refuses what must run once.
