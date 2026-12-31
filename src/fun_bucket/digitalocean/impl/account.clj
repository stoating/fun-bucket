(ns fun-bucket.digitalocean.impl.account
  "The account (is the token good?), its SSH keys, and any API call given as text (for `fb digitalocean api`)."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.digitalocean.impl.client :as client]
            [fun-bucket.digitalocean.impl.types :as types]))

(defn account
  {:malli/schema [:=> [:cat types/AccountOptions] (t/bucket-of :map)]}
  [options]
  (b/pass (client/request :get "/v2/account" {} options)
          (fn [answer] (b/grab (:account answer)))))

(defn ssh-keys
  {:malli/schema [:=> [:cat types/SshKeysOptions] (t/bucket-of [:vector :map])]}
  [options]
  (client/all-pages "/v2/account/keys" :ssh_keys nil options))

(defn call
  {:malli/schema [:=> [:cat types/ApiOptions] t/Bucket]}
  [{:keys [path method body] :as options}]
  (if (str/blank? path)
    (b/fail (b/grab nil) "digitalocean api: give the path to call, like /v2/droplets")
    (b/pass (http/json-text body)
            (fn [parsed]
              (client/request (-> (or method "GET") str/lower-case keyword) path
                              (cond-> {} (some? parsed) (assoc :body parsed))
                              options)))))
