(ns fun-bucket.digitalocean.impl.types
  "The DigitalOcean tool's types: its options (the token's keys written out in each, for bb types:sync)."
  (:require [fun-bucket.-base.types.core :as t]))

(def Id [:or :int :string])

(def Droplet
  "A droplet as the API gives it (:id, :name, :status, :networks, ...)."
  [:map [:id :int]])

(def Access
  "How a call reaches DigitalOcean: the token (or where to read it) and the API's address."
  [:map
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def AccountOptions
  [:map
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def ApiOptions
  [:map
   [:path {:description "The path after the API's address, e.g. /v2/droplets"} :string]
   [:method {:optional true :description "GET (default), POST, PUT, PATCH or DELETE"} [:maybe :string]]
   [:body {:optional true :description "The request body, as JSON text"} [:maybe :string]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def DropletsOptions
  [:map
   [:tag {:optional true :description "Only droplets with this tag"} [:maybe :string]]
   [:name {:optional true :description "Only droplets with this name"} [:maybe :string]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def DropletOptions
  [:map
   [:id {:description "The droplet's id"} Id]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def CreateDropletOptions
  [:map
   [:name {:description "Its name (and hostname)"} :string]
   [:region {:description "Where, e.g. fra1"} :string]
   [:size {:description "Its size, e.g. s-1vcpu-2gb"} :string]
   [:image {:description "What it starts as, e.g. ubuntu-24-04-x64"} :string]
   [:ssh-keys {:optional true :description "The SSH keys root may log in with: ids or fingerprints"}
    [:maybe [:sequential Id]]]
   [:tags {:optional true :description "Its tags"} [:maybe [:sequential :string]]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def ActionOptions
  [:map
   [:id {:description "The droplet's id"} Id]
   [:type {:description "What to do: power_off, power_on, shutdown, reboot, resize, ..."} :string]
   [:size {:optional true :description "For resize: the new size, e.g. s-1vcpu-1gb"} [:maybe :string]]
   [:disk {:optional true :description "For resize: grow the disk too, which can never be undone (default: no)"} t/Flag]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def WaitActionOptions
  [:map
   [:id {:description "The action's id"} Id]
   [:timeout-ms {:optional true :description "How long to wait (default: 5 minutes)"} [:maybe [:int {:min 1}]]]
   [:interval-ms {:optional true :description "How often to look (default: every 3 seconds)"} [:maybe [:int {:min 0}]]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def WaitDropletOptions
  [:map
   [:id {:description "The droplet's id"} Id]
   [:status {:optional true :description "The status to wait for (default: active)"} [:maybe :string]]
   [:timeout-ms {:optional true :description "How long to wait (default: 5 minutes)"} [:maybe [:int {:min 1}]]]
   [:interval-ms {:optional true :description "How often to look (default: every 3 seconds)"} [:maybe [:int {:min 0}]]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def Ipv4Options
  [:map
   [:id {:optional true :description "The droplet's id (or give :droplet)"} [:maybe Id]]
   [:droplet {:optional true :description "The droplet itself, as the API gave it"} [:maybe Droplet]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def Ipv4
  "A droplet's public IPv4: what a static network setup needs."
  [:map [:address :string] [:gateway :string] [:prefix-length :int]])

(def SshKeysOptions
  [:map
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def RecordsOptions
  [:map
   [:domain {:description "The domain, e.g. stoating.com"} :string]
   [:type {:optional true :description "Only records of this type, e.g. A"} [:maybe :string]]
   [:name {:optional true :description "Only records of this name: fra1-01, or @ for the domain itself"} [:maybe :string]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def SetRecordOptions
  [:map
   [:domain {:description "The domain, e.g. stoating.com"} :string]
   [:type {:description "The record's type, e.g. A"} :string]
   [:name {:description "Its name: fra1-01, or @ for the domain itself"} :string]
   [:data {:description "Its value, e.g. the address"} :string]
   [:ttl {:optional true :description "Seconds it may be cached (default: 300)"} [:maybe [:int {:min 30}]]]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])

(def DeleteRecordOptions
  [:map
   [:domain {:description "The domain, e.g. stoating.com"} :string]
   [:id {:description "The record's id"} Id]
   [:token {:optional true :description "The API token (default: DIGITALOCEAN_TOKEN)"} [:maybe t/Token]]
   [:credential-source {:optional true :description "Where the token is, as \"source:key\""} [:maybe t/Reference]]
   [:api-url {:optional true :description "The API's address (default: DIGITALOCEAN_API_URL, else https://api.digitalocean.com)"}
    [:maybe :string]]])
