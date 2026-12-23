# GitHub

`fb github` calls GitHub's REST API (never the `gh` program) and returns
a bucket: the value is GitHub's answer, parsed from JSON; the log has one
line per request (`POST /repos/o/r/issues -> 201`); an error status, or no
answer at all, is a bucket error with GitHub's message.

## The token and the address

- The token is `GITHUB_TOKEN`, or is read from a secret store with
  `--credential-source source:key` or `FB_CREDENTIAL_SOURCE`: the Linux keyring, the
  macOS Keychain, Windows Credential Manager or git's credential helper
  (see [Secrets](secrets.md)). In the devenv shell, `GITHUB_TOKEN=...` or
  `FB_CREDENTIAL_SOURCE=...` can go in a `.env` file at the repository's root (it
  is not committed). A fine-grained token needs the permission the call
  does: **Issues: Read and write** to open issues.
- The token is only ever sent in the Authorization header. It is kept
  marked secret, so it shows as `<redacted>` in logs, files and traces.
- Without a token, requests go out unauthenticated (enough to read public
  repositories) and a warning says so.
- The API's address is `GITHUB_API_URL` (set in GitHub Actions and on
  GitHub Enterprise Server), else `https://api.github.com`.
- The repository is `-R`/`--repo` (`:repo`), else `GITHUB_REPOSITORY`
  (set in GitHub Actions).

## Commands

| Command | Does | Options |
|---|---|---|
| `fb github issue create` | opens an issue; the value is `{:number :title :state :url}` | `-t`/`--title` (required), `-b`/`--body` (Markdown), `-l`/`--labels` (again for more), `-a`/`--assignees`, `-R`/`--repo`, `--credential-source` |
| `fb github api <path>` | any REST API call | `--method` (`GET` default, `POST`, `PATCH`, `PUT`, `DELETE`), `--body` (JSON), `--credential-source` |

Both also take the [output options](output.md).

```bash
fb github issue create -R owner/name -t "Broken link" -b "In the README..." -l bug
fb github api /repos/owner/name
fb github api /repos/owner/name/issues --method POST --body '{"title": "x"}'
```

```
... INFO    :POST /repos/stoating/fun-bucket/issues -> 201
... INFO    :opened issue #1: https://github.com/stoating/fun-bucket/issues/1

=== Bucket Value ===
{:number 1, :title "...", :state "open", :url "https://github.com/stoating/fun-bucket/issues/1"}
```

## In a GitHub Actions run

Four commands talk to the run itself, not the API, and need no token:

| Command | Does |
|---|---|
| `fb github output <name> <value>` | Sets a step output (`steps.<id>.outputs.<name>` for the steps after it). Any text, newlines too: each value goes between delimiters, so no value can end itself or set another output. |
| `fb github summary <markdown>` | Adds Markdown to the run's summary page. |
| `fb github run-info` | Where this runs: the repository and commit, and on GitHub Actions the run, its address, workflow, job, ref and runner. |
| `fb github workflow-commit` | In a reusable workflow, which one runs this job and at which commit: `{:repository :workflow :ref :sha}`. `--set-output` also sets the step outputs `repository` and `sha`. |

Off GitHub Actions (no `GITHUB_OUTPUT` or `GITHUB_STEP_SUMMARY`), `output`
and `summary` write nothing and say so in the log; they don't fail, so a
workflow runs the same on your machine:

```
$ fb github output tag v0.3.0
... INFO    :{:not-written "step outputs",
              :because "GITHUB_OUTPUT is not set: not running on GitHub Actions"}

=== Bucket Value ===
nil

$ fb github run-info

=== Bucket Value ===
{:repository "local",
 :sha "a048f34e72b4661065e04b3474635d5b1d30dbf0",
 :short-sha "a048f34",
 :bb "1.13.229",
 :java "25.0.5.1"}
```

GitHub tells a reusable workflow nothing about itself: the `github` context
is the caller's. `workflow-commit` reads it from the job's OIDC token
(`job_workflow_ref`, `job_workflow_sha`), so the job needs the permission
`id-token: write`; without it (or off GitHub Actions, or in a pull request
from a fork) it fails and says so. The token is marked secret from the
moment it arrives, and never logged or traced. A workflow can use it to
check out its own repository at the commit it was called at:

```yaml
- id: found
  run: fb github workflow-commit --set-output
- uses: actions/checkout@v6
  with:
    repository: ${{ steps.found.outputs.repository }}
    ref: ${{ steps.found.outputs.sha }}
```

In Clojure: `(github/set-output :outputs {:tag "v0.3.0" :notes "..."})` (or
`:name` and `:value`), `(github/add-summary :text "## Done")`,
`(github/run-info)`, `(github/workflow-commit)`.

## In Clojure

```clojure
(require '[fun-bucket.github.core :as github])

(github/create-issue :repo "owner/name" :title "Broken link" :body "In the README...")
(github/request :get "/repos/owner/name")                     ; any call, the body as data
(github/request :post "/repos/owner/name/issues" :body {:title "x"} :query {"page" 1})
(github/api :path "/repos/owner/name" :method "GET")          ; as the command line takes it
```

Each takes `:token` (a string, or a value marked with
`bucket.log.secret/mark`), `:credential-source` (`"source:key"`) and `:api-url`
to override the environment.
