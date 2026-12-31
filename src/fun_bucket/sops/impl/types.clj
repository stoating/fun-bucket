(ns fun-bucket.sops.impl.types
  "The sops tool's types: its options."
  (:require [fun-bucket.-base.types.core :as t]))

(def RecipientOptions
  [:map
   [:public-key {:optional true :description "An SSH public key, \"ssh-ed25519 AAAA...\" (or give :public-key-file)"}
    [:maybe :string]]
   [:public-key-file {:optional true :description "A .pub file holding it"} [:maybe :string]]])

(def UpdatekeysOptions
  [:map
   [:files {:description "The encrypted files to re-encrypt for the recipients .sops.yaml now names"} t/Paths]
   [:dir {:optional true :description "The repository's folder, where .sops.yaml is (default: the current one)"} t/Dir]
   [:age-key-file {:optional true
                   :description "Your age key file, to decrypt them (default: sops's, e.g. ~/.config/sops/age/keys.txt)"}
    [:maybe :string]]
   [:age-key {:optional true :description "Your age key itself, best marked secret"} [:maybe t/Token]]
   [:age-key-source {:optional true :description "Where your age key is, as \"source:key\""} [:maybe t/Reference]]])
