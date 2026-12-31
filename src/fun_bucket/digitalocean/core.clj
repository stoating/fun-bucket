(ns fun-bucket.digitalocean.core
  "DigitalOcean's API as buckets (never the doctl program). The command line: docs/digitalocean.md."
  (:require [bucket :as b]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.digitalocean.impl.account :as account]
            [fun-bucket.digitalocean.impl.domains :as domains]
            [fun-bucket.digitalocean.impl.droplets :as droplets]
            [fun-bucket.digitalocean.impl.types :as types]))

(def ^:private access-keys #{:token :credential-source :api-url})

(defn- with-token
  "Calls (f options) with :token read from :credential-source, when given."
  {:malli/schema [:=> [:cat types/Access t/AnyFn] t/Bucket]}
  [options f]
  (if-let [reference (and (not (:token options)) (:credential-source options))]
    (b/pass (secret/lookup reference)
            (fn [token] (f (assoc (dissoc options :credential-source) :token token))))
    (f (dissoc options :credential-source))))

(defn account
  "Checks the token: the account it belongs to (GET /v2/account).

   Options:
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of :map

   Types:
   ```clojure
   ;; AccountOptions
   [:map
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/AccountOptions)] (t/bucket-of :map)]}
  [& args]
  (with-token (input/options "digitalocean/account" (into access-keys #{}) args) account/account))

(defn api
  "Calls any DigitalOcean API path, the body given as JSON text; the answer, parsed from JSON.

   Options:
   - :path               The path after the API's address, e.g. /v2/droplets (required)
   - :method             GET (default), POST, PUT, PATCH or DELETE
   - :body               The request body, as JSON text
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket

   Types:
   ```clojure
   ;; ApiOptions
   [:map
    [:path :string]
    [:method {:optional true} [:maybe :string]]
    [:body {:optional true} [:maybe :string]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:fun-bucket/once :unless-get
   :malli/schema [:=> [:cat (t/options types/ApiOptions)] t/Bucket]}
  [& args]
  (with-token (input/options "digitalocean/api" (into access-keys #{:path :method :body}) args) account/call))

(defn droplets
  "The droplets, every page of them (GET /v2/droplets).

   Options:
   - :tag                Only droplets with this tag
   - :name               Only droplets with this name
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of [:vector Droplet]

   Types:
   ```clojure
   ;; DropletsOptions
   [:map
    [:tag {:optional true} [:maybe :string]]
    [:name {:optional true} [:maybe :string]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Droplet
   [:map [:id :int]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DropletsOptions)] (t/bucket-of [:vector types/Droplet])]}
  [& args]
  (with-token (input/options "digitalocean/droplets" (into access-keys #{:tag :name}) args) droplets/droplets))

(defn droplet
  "One droplet (GET /v2/droplets/:id).

   Options:
   - :id                 The droplet's id (required)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of Droplet

   Types:
   ```clojure
   ;; DropletOptions
   [:map
    [:id Id]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Droplet
   [:map [:id :int]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DropletOptions)] (t/bucket-of types/Droplet)]}
  [& args]
  (with-token (input/options "digitalocean/droplet" (into access-keys #{:id}) args) droplets/droplet))

(defn droplet-create
  "Creates a droplet (POST /v2/droplets); the new droplet, still starting (wait-for-droplet).

   Options:
   - :name               Its name (and hostname) (required)
   - :region             Where, e.g. fra1 (required)
   - :size               Its size, e.g. s-1vcpu-2gb (required)
   - :image              What it starts as, e.g. ubuntu-24-04-x64 (required)
   - :ssh-keys           The SSH keys root may log in with: ids or fingerprints
   - :tags               Its tags
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of Droplet

   Types:
   ```clojure
   ;; CreateDropletOptions
   [:map
    [:name :string]
    [:region :string]
    [:size :string]
    [:image :string]
    [:ssh-keys {:optional true} [:maybe [:sequential Id]]]
    [:tags {:optional true} [:maybe [:sequential :string]]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Droplet
   [:map [:id :int]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:fun-bucket/once true
   :malli/schema [:=> [:cat (t/options types/CreateDropletOptions)] (t/bucket-of types/Droplet)]}
  [& args]
  (with-token (input/options "digitalocean/droplet-create" (into access-keys #{:name :region :size :image :ssh-keys :tags}) args) droplets/create))

(defn droplet-delete
  "Deletes a droplet and its disk, for good (DELETE /v2/droplets/:id); its id.

   Options:
   - :id                 The droplet's id (required)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of Id

   Types:
   ```clojure
   ;; DropletOptions
   [:map
    [:id Id]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DropletOptions)] (t/bucket-of types/Id)]}
  [& args]
  (with-token (input/options "digitalocean/droplet-delete" (into access-keys #{:id}) args) droplets/delete))

(defn droplet-action
  "Asks a droplet to power off, power on, resize, ... (POST /v2/droplets/:id/actions); the action, under way (wait-for-action).

   Options:
   - :id                 The droplet's id (required)
   - :type               What to do: power_off, power_on, shutdown, reboot, resize, ... (required)
   - :size               For resize: the new size, e.g. s-1vcpu-1gb
   - :disk               For resize: grow the disk too, which can never be undone (default: no)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of :map

   Types:
   ```clojure
   ;; ActionOptions
   [:map
    [:id Id]
    [:type :string]
    [:size {:optional true} [:maybe :string]]
    [:disk {:optional true} Flag]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Flag
   [:maybe :boolean]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/ActionOptions)] (t/bucket-of :map)]}
  [& args]
  (with-token (input/options "digitalocean/droplet-action" (into access-keys #{:id :type :size :disk}) args) droplets/action))

(defn wait-for-action
  "Waits until an action has completed; a failure when it errored or the time ran out.

   Options:
   - :id                 The action's id (required)
   - :timeout-ms         How long to wait (default: 5 minutes)
   - :interval-ms        How often to look (default: every 3 seconds)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of :map

   Types:
   ```clojure
   ;; WaitActionOptions
   [:map
    [:id Id]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:interval-ms {:optional true} [:maybe [:int {:min 0}]]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/WaitActionOptions)] (t/bucket-of :map)]}
  [& args]
  (with-token (input/options "digitalocean/wait-for-action" (into access-keys #{:id :timeout-ms :interval-ms}) args) droplets/wait-for-action))

(defn wait-for-droplet
  "Waits until a droplet has a status (default: active); the droplet.

   Options:
   - :id                 The droplet's id (required)
   - :status             The status to wait for (default: active)
   - :timeout-ms         How long to wait (default: 5 minutes)
   - :interval-ms        How often to look (default: every 3 seconds)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of Droplet

   Types:
   ```clojure
   ;; WaitDropletOptions
   [:map
    [:id Id]
    [:status {:optional true} [:maybe :string]]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:interval-ms {:optional true} [:maybe [:int {:min 0}]]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Droplet
   [:map [:id :int]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/WaitDropletOptions)] (t/bucket-of types/Droplet)]}
  [& args]
  (with-token (input/options "digitalocean/wait-for-droplet" (into access-keys #{:id :status :timeout-ms :interval-ms}) args) droplets/wait-for-droplet))

(defn public-ipv4
  "A droplet's public IPv4: address, gateway and prefix length (what a static NixOS network needs).

   Options:
   - :id                 The droplet's id (or give :droplet)
   - :droplet            The droplet itself, as the API gave it
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of Ipv4

   Types:
   ```clojure
   ;; Ipv4Options
   [:map
    [:id {:optional true} [:maybe Id]]
    [:droplet {:optional true} [:maybe Droplet]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Droplet
   [:map [:id :int]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Ipv4
   [:map [:address :string] [:gateway :string] [:prefix-length :int]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/Ipv4Options)] (t/bucket-of types/Ipv4)]}
  [& args]
  (with-token (input/options "digitalocean/public-ipv4" (into access-keys #{:id :droplet}) args) droplets/public-ipv4))

(defn ssh-keys
  "The account's SSH keys, the ones a new droplet can let root log in with (GET /v2/account/keys).

   Options:
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of [:vector :map]

   Types:
   ```clojure
   ;; SshKeysOptions
   [:map
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/SshKeysOptions)] (t/bucket-of [:vector :map])]}
  [& args]
  (with-token (input/options "digitalocean/ssh-keys" (into access-keys #{}) args) account/ssh-keys))

(defn records
  "A domain's records, every page (GET /v2/domains/:domain/records).

   Options:
   - :domain             The domain, e.g. stoating.com (required)
   - :type               Only records of this type, e.g. A
   - :name               Only records of this name: fra1-01, or @ for the domain itself
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of [:vector :map]

   Types:
   ```clojure
   ;; RecordsOptions
   [:map
    [:domain :string]
    [:type {:optional true} [:maybe :string]]
    [:name {:optional true} [:maybe :string]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/RecordsOptions)] (t/bucket-of [:vector :map])]}
  [& args]
  (with-token (input/options "digitalocean/records" (into access-keys #{:domain :type :name}) args) domains/records))

(defn record-set
  "Makes one record of a name and type hold a value: creates it, updates it, or leaves it; the record.

   Options:
   - :domain             The domain, e.g. stoating.com (required)
   - :type               The record's type, e.g. A (required)
   - :name               Its name: fra1-01, or @ for the domain itself (required)
   - :data               Its value, e.g. the address (required)
   - :ttl                Seconds it may be cached (default: 300)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of :map

   Types:
   ```clojure
   ;; SetRecordOptions
   [:map
    [:domain :string]
    [:type :string]
    [:name :string]
    [:data :string]
    [:ttl {:optional true} [:maybe [:int {:min 30}]]]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/SetRecordOptions)] (t/bucket-of :map)]}
  [& args]
  (with-token (input/options "digitalocean/record-set" (into access-keys #{:domain :type :name :data :ttl}) args) domains/set-record))

(defn record-delete
  "Deletes a record (DELETE /v2/domains/:domain/records/:id); its id.

   Options:
   - :domain             The domain, e.g. stoating.com (required)
   - :id                 The record's id (required)
   - :token              The API token (default: DIGITALOCEAN_TOKEN)
   - :credential-source  Where the token is, as \"source:key\"
   - :api-url            The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)

   Returns: a bucket of Id

   Types:
   ```clojure
   ;; DeleteRecordOptions
   [:map
    [:domain :string]
    [:id Id]
    [:token {:optional true} [:maybe Token]]
    [:credential-source {:optional true} [:maybe Reference]]
    [:api-url {:optional true} [:maybe :string]]]

   ;; Id
   [:or :int :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DeleteRecordOptions)] (t/bucket-of types/Id)]}
  [& args]
  (with-token (input/options "digitalocean/record-delete" (into access-keys #{:domain :id}) args) domains/delete-record))
