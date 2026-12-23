# Secrets

A secret is named by a source and a key, as `source:key`. fb reads it with
the tool each store already has (no Clojure library, so it runs in
babashka) and keeps it marked secret: it shows as `<redacted>` in logs,
files and `--trace`, and only the header that needs it ever holds it.

| Reference | The key is | Read with |
|---|---|---|
| `env:GITHUB_TOKEN` | an environment variable | the environment |
| `git-credential:github.com` | a host, or a URL (`https://github.com/owner/repo`) | `git credential fill`: whatever helper git uses (Git Credential Manager, the macOS keychain, libsecret, ...) |
| `keyring:fun-bucket-github` | the `service` attribute of a Linux keyring entry (GNOME Keyring, KWallet) | `secret-tool` (in the devenv shell on Linux) |
| `keychain:fun-bucket-github` | the service of a macOS Keychain item | `security` |
| `windows:fun-bucket-github` | the target of a generic credential in Windows Credential Manager | `powershell.exe` (natively, or from WSL) |

Reading never prompts: git is run with its terminal prompt, askpass
helpers and Git Credential Manager's dialogs turned off, so a missing
secret is an error, not a window or a hang.

## Which sources work here

```bash
fb secret sources
```

```
=== Bucket Value ===
{:env {:program nil, :installed true},
 :git-credential {:program "git", :installed true},
 :keychain {:program "security", :installed false},
 :keyring {:program "secret-tool", :installed true},
 :windows {:program "powershell.exe", :installed false}}
```

(That is a Linux machine: no macOS `security`, no Windows `powershell.exe`.)

## Check a secret

```bash
fb secret check keyring:fun-bucket-github
```

```
... INFO    :reading secret keyring:fun-bucket-github

=== Bucket Value ===
{:found true, :length 40}
```

It never prints the secret. When it can't be read, the error says why
(`no keyring entry with service fun-bucket-github`, `GITHUB_TOKEN is not
set`, ...) and the command exits 1.

## Using one for GitHub

A GitHub command takes its token from, in order: `:token` (Clojure only);
`--credential-source source:key` (`:credential-source`); the `FB_CREDENTIAL_SOURCE` environment
variable, which can hold a reference for every call (put it in `.env`);
and otherwise `GITHUB_TOKEN`.

```bash
fb github issue create -R owner/name -t "Title" --credential-source keyring:fun-bucket-github
FB_CREDENTIAL_SOURCE=git-credential:github.com fb github api /user
```

```clojure
(github/create-issue :repo "owner/name" :title "Title" :credential-source "windows:fun-bucket-github")
(fun-bucket.-base.secret.core/lookup "keychain:fun-bucket-github")   ; a bucket of the marked secret
(fun-bucket.secret.core/check :reference "keychain:fun-bucket-github") ; {:found true :length 40}
```

## Storing a token

Each of these asks for the secret instead of taking it as an argument, so
it doesn't end up in your shell history.

- **Linux keyring**: `secret-tool store --label="fun-bucket GitHub" service fun-bucket-github`
- **macOS Keychain**: `security add-generic-password -s fun-bucket-github -a "$USER" -w`
- **Windows Credential Manager**: Control Panel → Credential Manager →
  Windows Credentials → Add a generic credential, with the address
  `fun-bucket-github` and the token as the password; or
  `cmdkey /generic:fun-bucket-github /user:token /pass` (from WSL:
  `cmd.exe /c cmdkey ...`), which asks for it.
- **git's credential helper**: signing in once through Git Credential
  Manager stores a GitHub token; `git-credential:github.com` then reads
  it. That token has the scopes Git Credential Manager asked for.

The keychain and Windows sources have tests for the commands they run and
how they read the answer, but have not yet been run on macOS or Windows.
