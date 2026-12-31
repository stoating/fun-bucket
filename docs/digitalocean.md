# DigitalOcean

`fb digitalocean` calls DigitalOcean's REST API with a token, never the
`doctl` program. What fun-bucket adds is the bucket:

- the **value** is the part of the answer that matters (the droplet, the
  action, the list of records), as the API gives it (its own `snake_case`
  keys);
- the **logs** show each call (`GET /v2/droplets -> 200`) and what changed
  (`updated A staging.stoating.com 203.0.113.7 (was 46.101.208.94)`);
- a **failure** (a refused token, a missing droplet, an action that errored,
  a wait that ran out) is a bucket error holding DigitalOcean's own message.

A list follows the API's pages to the end. The token is `DIGITALOCEAN_TOKEN`,
or `--credential-source source:key` (a [secret](secrets.md)), or `:token` in
Clojure; it shows as `<redacted>` in logs and `--trace`. Locally,
`DIGITALOCEAN_TOKEN="$(doctl auth token)" fb digitalocean ...` reuses doctl's
login without printing it.

## Commands

| Command | Does | Options |
|---|---|---|
| `fb digitalocean account` | the account the token belongs to: is it good? | |
| `fb digitalocean api <path>` | any call | `--method`, `--body` (JSON text) |
| `fb digitalocean droplet list` | the droplets | `--tag`, `--name` |
| `fb digitalocean droplet get <id>` | one droplet | |
| `fb digitalocean droplet create <name>` | a new droplet, still starting | `--region`, `--size`, `--image`, `--ssh-keys` (an id or fingerprint, again for more), `--tags` (again for more) |
| `fb digitalocean droplet delete <id>` | **deletes it and its disk, for good** | |
| `fb digitalocean droplet action <id> <type>` | `power_off`, `power_on`, `shutdown`, `reboot`, `resize`, ...: the action, under way | `--size`, `--disk` (resize grows the disk only when asked: that can't be undone) |
| `fb digitalocean droplet wait <id>` | until it has a status | `--status` (default `active`), `--timeout-ms` (default 5 minutes), `--interval-ms` (default 3 s) |
| `fb digitalocean droplet ipv4 <id>` | its public IPv4: address, gateway, prefix length (what a static NixOS network needs) | |
| `fb digitalocean action wait <id>` | until the action has completed; an error if it errored | `--timeout-ms`, `--interval-ms` |
| `fb digitalocean ssh-key list` | the account's SSH keys | |
| `fb digitalocean record list <domain>` | the domain's records | `--type`, `--name` (`fra1-01`, or `@` for the domain itself) |
| `fb digitalocean record set <domain> <type> <name> <data>` | makes exactly one record of that name and type hold `data`: creates it, updates it, or leaves it; refuses when there are several | `--ttl` (default 300) |
| `fb digitalocean record delete <domain> <id>` | deletes a record | |

```bash
fb digitalocean droplet create fra1-02 --region fra1 --size s-1vcpu-2gb --image ubuntu-24-04-x64 --ssh-keys 12345 --tags nixos
fb digitalocean droplet wait 635309043
fb digitalocean droplet ipv4 635309043
fb digitalocean droplet action 635309043 resize --size s-1vcpu-1gb
fb digitalocean record set stoating.com A staging 164.92.237.226
```

A real run:

```
$ fb digitalocean droplet ipv4 635309043
INFO    :GET /v2/droplets/635309043 -> 200
INFO    :droplet 635309043: 164.92.237.226/20 via 164.92.224.1

=== Bucket Value ===
{:address "164.92.237.226", :gateway "164.92.224.1", :prefix-length 20}
```

## In Clojure

```clojure
(require '[fun-bucket.digitalocean.core :as ocean])

(let [created (ocean/droplet-create :name "fra1-02" :region "fra1" :size "s-1vcpu-2gb"
                                    :image "ubuntu-24-04-x64" :ssh-keys [12345] :tags ["nixos"])
      id (:id (:value created))]
  (ocean/wait-for-droplet :id id)
  (ocean/public-ipv4 :id id))

(ocean/record-set :domain "stoating.com" :type "A" :name "staging" :data "164.92.237.226" :ttl 300)
```

## Tests

The tests never reach DigitalOcean: they run against an in-memory one
(`test/fun_bucket/helpers/fake_digitalocean.clj`) whose droplets boot and
actions finish on the second look, with pages and a token it checks.
