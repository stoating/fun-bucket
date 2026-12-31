(ns fun-bucket.digitalocean.impl.client
  "One DigitalOcean API call over _base http: its address and token; a list over all its pages."
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.digitalocean.impl.types :as types]))

(def default-api-url "https://api.digitalocean.com")

(def per-page 200)

(def max-pages
  "A guard against an API that never stops answering with a next page."
  50)

(defn token
  "Marked secret, so it never shows in logs or traces."
  {:malli/schema [:=> [:cat types/Access] [:maybe t/Secret]]}
  [options]
  (some-> (or (secret/reveal (:token options))
              (input/environment "DIGITALOCEAN_TOKEN"))
          secret/mark))

(defn api-url
  {:malli/schema [:=> [:cat types/Access] :string]}
  [options]
  (-> (or (:api-url options)
          (input/environment "DIGITALOCEAN_API_URL")
          default-api-url)
      (str/replace #"/+$" "")))

(defn path?
  "Starts with /: appended to the API's address, so the token never goes to another host."
  {:trace :detail
   :malli/schema [:=> [:cat :any] :boolean]}
  [path]
  (and (string? path) (str/starts-with? path "/")))

(defn request
  {:malli/schema [:=> [:cat t/Method :any [:map [:body {:optional true} :any] [:query {:optional true} [:maybe :map]]]
                       types/Access]
                  t/Bucket]}
  [method path {:keys [body query]} access]
  (let [the-token (token access)]
    (cond
      (not (path? path))
      (b/fail (b/grab nil) (str "digitalocean: the path must start with /, like /v2/droplets; got " (pr-str path)))

      (nil? the-token)
      (b/fail (b/grab nil) "digitalocean: no token (set DIGITALOCEAN_TOKEN, or give :token or :credential-source)")

      :else
      (http/request method (str (api-url access) path)
                    {:label path
                     :headers {"User-Agent" "fun-bucket"}
                     :body body
                     :query query
                     :token the-token}))))

(defn- next-page?
  {:malli/schema [:=> [:cat :any] :boolean]}
  [answer]
  (boolean (get-in answer [:links :pages :next])))

(defn all-pages
  "Every item of a list: `key` of each page's answer, page after page, as long as the API says there is a next one."
  {:malli/schema [:=> [:cat :string :keyword [:maybe :map] types/Access] (t/bucket-of [:vector :any])]}
  [path key query access]
  (loop [page 1
         items []
         logs []]
    (let [answer (request :get path {:query (merge query {"page" page "per_page" per-page})} access)
          logs (into logs (:logs answer))]
      (cond
        (b/failed? answer) (assoc answer :logs logs)
        (and (next-page? (:value answer)) (< page max-pages)) (recur (inc page) (into items (get (:value answer) key)) logs)
        :else (assoc (b/grab (into items (get (:value answer) key))) :logs logs)))))
