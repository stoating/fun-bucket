# http

`fb http` answers "is this site up?": one GET, judged by its status and,
optionally, its page. `wait` tries again until it passes, for deploys and
installs that take a while. What fun-bucket adds is the bucket:

- the **value** is `{:url ... :status ...}` when the check passed;
- the **logs** show each request (`GET https://staging.stoating.com/ -> 200`)
  and, for `wait`, how long it took;
- a **failure** says why: the status (`-> 502: expected 2xx`), the page
  (`the page doesn't contain "Stoating"`), or no answer at all (refused,
  TLS, timeout). A `wait` that runs out of time says the last reason.

Redirects are followed and certificates checked, as a browser does: an
expired or missing ACME certificate fails the check.

## Commands

| Command | Does | Options |
|---|---|---|
| `fb http check <url>` | one GET: passes on any 2xx | `--status N` (exactly N instead), `--contains text` (the page must contain it), `--request-timeout-ms` (default 10 s) |
| `fb http wait <url>` | the same check until it passes; failures only mean "not yet" | the same, and `--timeout-ms` (default 2 minutes), `--interval-ms` (default 2 s) |

```bash
fb http check https://staging.zacharyrslade.com/
fb http check https://staging.stoating.com/ --contains Stoating
fb http wait https://staging.stoating.com/ --timeout-ms 300000
```

Real runs:

```
$ fb http check https://staging.zacharyrslade.com/
INFO    :GET https://staging.zacharyrslade.com/ -> 200

=== Bucket Value ===
{:url "https://staging.zacharyrslade.com/", :status 200}

$ fb http wait https://staging.stoating.com/ --timeout-ms 3000 --interval-ms 1000
INFO    :GET https://staging.stoating.com/ -> 502
error 1/1 (reported): https://staging.stoating.com/ healthy: still not done after 3.2 s (4 tries); last: GET https://staging.stoating.com/ -> 502: expected 2xx
```

## In Clojure

```clojure
(require '[fun-bucket.http.core :as http])

(http/check :url "https://staging.zacharyrslade.com/")
(http/wait :url "https://staging.stoating.com/" :contains "Stoating" :timeout-ms 300000)
```
