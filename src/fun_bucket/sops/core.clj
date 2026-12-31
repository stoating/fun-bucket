(ns fun-bucket.sops.core
  "sops and ssh-to-age as buckets: a host's age recipient, re-encrypting secrets for new recipients. The command
   line: docs/sops.md."
  (:require [bucket :as b]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.core :as secret]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.sops.impl.keys :as keys]
            [fun-bucket.sops.impl.types :as types]))

(defn recipient
  "A host's age recipient (age1...) from its SSH public key: ssh-to-age; what goes in .sops.yaml.

   Options:
   - :public-key       An SSH public key, \"ssh-ed25519 AAAA...\" (or give :public-key-file)
   - :public-key-file  A .pub file holding it

   Returns: a bucket of :string

   Types:
   ```clojure
   ;; RecipientOptions
   [:map
    [:public-key {:optional true} [:maybe :string]]
    [:public-key-file {:optional true} [:maybe :string]]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/RecipientOptions)] (t/bucket-of :string)]}
  [& args]
  (keys/recipient (input/options "sops/recipient" #{:public-key :public-key-file} args)))

(defn updatekeys
  "Re-encrypts files for the recipients .sops.yaml now names: sops updatekeys -y; what sops said.

   Options:
   - :files           The encrypted files to re-encrypt for the recipients .sops.yaml now names (required)
   - :dir             The repository's folder, where .sops.yaml is (default: the current one)
   - :age-key-file    Your age key file, to decrypt them (default: sops's, e.g. ~/.config/sops/age/keys.txt)
   - :age-key         Your age key itself, best marked secret
   - :age-key-source  Where your age key is, as \"source:key\"

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; UpdatekeysOptions
   [:map
    [:files Paths]
    [:dir {:optional true} Dir]
    [:age-key-file {:optional true} [:maybe :string]]
    [:age-key {:optional true} [:maybe Token]]
    [:age-key-source {:optional true} [:maybe Reference]]]

   ;; Paths
   [:sequential :string]

   ;; Dir
   [:maybe :string]

   ;; Token
   [:or :string Secret]

   ;; Reference
   [:or :string [:map [:source [:or :keyword :string]] [:key :string]]]

   ;; Lines
   [:sequential :string]

   ;; Secret
   [:fn bucket.log.secret/secret?]
   ```"
  {:malli/schema [:=> [:cat (t/options types/UpdatekeysOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (let [options (input/options "sops/updatekeys" #{:files :dir :age-key-file :age-key :age-key-source} args)]
    (if-let [reference (:age-key-source options)]
      (b/pass (secret/lookup reference)
              (fn [age-key] (keys/updatekeys (assoc (dissoc options :age-key-source) :age-key age-key))))
      (keys/updatekeys options))))
