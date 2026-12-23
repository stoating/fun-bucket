(ns fun-bucket.-base.secret.core
  "Reading secrets from env, git-credential, keyring, keychain or windows,
   always marked. The `fb secret` tool is fun-bucket.secret.core."
  (:require [bucket :as b]
            [bucket.log :as log]
            [fun-bucket.-base.secret.impl.reference :as reference]
            [fun-bucket.-base.secret.impl.sources :as sources]
            [fun-bucket.-base.types.core :as t]))

(def ^:private readers
  "Vars, not functions, so --trace sees the calls."
  {:env #'sources/from-env
   :git-credential #'sources/from-git-credential
   :keyring #'sources/from-keyring
   :keychain #'sources/from-keychain
   :windows #'sources/from-windows})

(defn lookup
  "A bucket of the secret `reference` names (\"source:key\"), marked."
  {:malli/schema [:=> [:cat t/Reference] (t/bucket-of t/Secret)]}
  [reference]
  (let [{:keys [problem source key] :as parsed} (reference/parse reference)]
    (if problem
      (b/fail (b/grab nil) problem)
      (-> (b/grab nil)
          (log/info (str "reading secret " (reference/text parsed)))
          (b/pass (fn [_] ((get readers source) key)))))))
