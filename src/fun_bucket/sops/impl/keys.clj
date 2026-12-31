(ns fun-bucket.sops.impl.keys
  "A host's age recipient from its SSH key (ssh-to-age), and re-encrypting files for .sops.yaml's recipients
   (sops updatekeys)."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.sops.impl.types :as types]))

(defn recipient
  {:malli/schema [:=> [:cat types/RecipientOptions] (t/bucket-of :string)]}
  [{:keys [public-key public-key-file]}]
  (cond
    (and public-key public-key-file) (b/fail (b/grab nil) "sops/recipient: give :public-key or :public-key-file, not both")
    public-key-file (b/pass (program/run ["ssh-to-age" "-i" public-key-file] nil)
                            (fn [lines] (b/grab (first lines))))
    public-key (b/pass (program/run ["ssh-to-age"] nil {:in (str (str/trim public-key) "\n")})
                       (fn [lines] (b/grab (first lines))))
    :else (b/fail (b/grab nil) "sops/recipient needs :public-key or :public-key-file")))

(defn- key-env
  "The age key goes to sops in its environment only; a marked one stays marked until the program starts."
  {:malli/schema [:=> [:cat types/UpdatekeysOptions] [:map-of :string [:maybe [:or :string t/Secret]]]]}
  [{:keys [age-key-file age-key]}]
  (cond-> {}
    age-key-file (assoc "SOPS_AGE_KEY_FILE" age-key-file)
    age-key (assoc "SOPS_AGE_KEY" age-key)))

(defn updatekeys
  "-y: sops would otherwise ask before changing each file."
  {:malli/schema [:=> [:cat types/UpdatekeysOptions] (t/bucket-of t/Lines)]}
  [{:keys [files dir] :as options}]
  (if (empty? files)
    (b/fail (b/grab nil) "sops/updatekeys needs :files")
    (program/run (into ["sops" "updatekeys" "-y"] files) dir {:env (key-env options)})))
