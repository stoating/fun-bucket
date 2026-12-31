(ns fun-bucket.digitalocean.impl.droplets
  "Droplets: list, get, create, delete; their actions (power, resize) and waiting for them; the public address."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.-base.wait.core :as wait]
            [fun-bucket.digitalocean.impl.client :as client]
            [fun-bucket.digitalocean.impl.types :as types]))

(def default-timeout-ms (* 5 60 1000))

(def default-interval-ms 3000)

(defn- missing
  {:malli/schema [:=> [:cat :string :map [:sequential :keyword]] [:maybe t/Bucket]]}
  [fn-name options required]
  (when-let [absent (seq (remove (fn [k] (some? (get options k))) required))]
    (b/fail (b/grab nil) (str fn-name " needs " (str/join ", " absent)))))

(defn- answer-of
  "The part of an answer that matters: (:droplet answer), (:action answer)."
  {:malli/schema [:=> [:cat t/Bucket :keyword] t/Bucket]}
  [bucket key]
  (if (b/failed? bucket) bucket (update bucket :value key)))

(defn droplets
  {:malli/schema [:=> [:cat types/DropletsOptions] (t/bucket-of [:vector types/Droplet])]}
  [{:keys [tag name] :as options}]
  (client/all-pages "/v2/droplets" :droplets (cond-> {} tag (assoc "tag_name" tag) name (assoc "name" name)) options))

(defn droplet
  {:malli/schema [:=> [:cat types/DropletOptions] (t/bucket-of types/Droplet)]}
  [{:keys [id] :as options}]
  (or (missing "digitalocean/droplet" options [:id])
      (answer-of (client/request :get (str "/v2/droplets/" id) {} options) :droplet)))

(defn- key-ref
  "From the command line every key is text: an id must go as a number, a fingerprint as text."
  {:malli/schema [:=> [:cat types/Id] types/Id]}
  [k]
  (if (and (string? k) (re-matches #"\d+" k)) (parse-long k) k))

(defn create-body
  {:trace :detail
   :malli/schema [:=> [:cat types/CreateDropletOptions] :map]}
  [{:keys [name region size image ssh-keys tags]}]
  (cond-> {:name name :region region :size size :image image}
    (seq ssh-keys) (assoc :ssh_keys (mapv key-ref ssh-keys))
    (seq tags) (assoc :tags (vec tags))))

(defn create
  {:malli/schema [:=> [:cat types/CreateDropletOptions] (t/bucket-of types/Droplet)]}
  [options]
  (or (missing "digitalocean/droplet-create" options [:name :region :size :image])
      (answer-of (client/request :post "/v2/droplets" {:body (create-body options)} options) :droplet)))

(defn delete
  "The value is the deleted droplet's id."
  {:malli/schema [:=> [:cat types/DropletOptions] (t/bucket-of types/Id)]}
  [{:keys [id] :as options}]
  (or (missing "digitalocean/droplet-delete" options [:id])
      (b/pass (client/request :delete (str "/v2/droplets/" id) {} options)
              (fn [_] (b/grab id)))))

(defn action-body
  "A resize never grows the disk unless asked: that can't be undone, and the smaller sizes are then out of reach."
  {:trace :detail
   :malli/schema [:=> [:cat types/ActionOptions] :map]}
  [{:keys [type size disk]}]
  (cond-> {:type type}
    size (assoc :size size)
    (= "resize" type) (assoc :disk (boolean disk))))

(defn action
  {:malli/schema [:=> [:cat types/ActionOptions] (t/bucket-of :map)]}
  [{:keys [id] :as options}]
  (or (missing "digitalocean/droplet-action" options [:id :type])
      (answer-of (client/request :post (str "/v2/droplets/" id "/actions") {:body (action-body options)} options)
                 :action)))

(defn- waited
  {:malli/schema [:=> [:cat :map :string] t/WaitOptions]}
  [{:keys [timeout-ms interval-ms]} what]
  {:what what
   :timeout-ms (or timeout-ms default-timeout-ms)
   :interval-ms (or interval-ms default-interval-ms)})

(defn- errored
  "An action that went wrong is a failure, not something to wait longer for."
  {:malli/schema [:=> [:cat t/Bucket] t/Bucket]}
  [bucket]
  (if (= "errored" (get-in bucket [:value :status]))
    (b/fail bucket (str "action " (get-in bucket [:value :id]) " (" (get-in bucket [:value :type]) ") errored"))
    bucket))

(defn wait-for-action
  {:malli/schema [:=> [:cat types/WaitActionOptions] (t/bucket-of :map)]}
  [{:keys [id] :as options}]
  (or (missing "digitalocean/wait-for-action" options [:id])
      (wait/until (fn [] (errored (answer-of (client/request :get (str "/v2/actions/" id) {} options) :action)))
                  (fn [found] (= "completed" (:status found)))
                  (waited options (str "action " id)))))

(defn wait-for-droplet
  {:malli/schema [:=> [:cat types/WaitDropletOptions] (t/bucket-of types/Droplet)]}
  [{:keys [id status] :as options}]
  (let [wanted (or status "active")]
    (or (missing "digitalocean/wait-for-droplet" options [:id])
        (wait/until (fn [] (droplet options))
                    (fn [found] (= wanted (:status found)))
                    (waited options (str "droplet " id " " wanted))))))

(defn prefix-length
  "255.255.240.0 is 20."
  {:trace :detail
   :malli/schema [:=> [:cat :string] :int]}
  [netmask]
  (->> (str/split netmask #"\.")
       (map (fn [octet] (Integer/bitCount (Integer/parseInt octet))))
       (reduce +)))

(defn public-ipv4-of
  {:trace :detail
   :malli/schema [:=> [:cat types/Droplet] [:maybe types/Ipv4]]}
  [the-droplet]
  (when-let [{:keys [ip_address gateway netmask]} (->> (get-in the-droplet [:networks :v4])
                                                       (filter (fn [network] (= "public" (:type network))))
                                                       first)]
    {:address ip_address :gateway gateway :prefix-length (prefix-length netmask)}))

(defn public-ipv4
  {:malli/schema [:=> [:cat types/Ipv4Options] (t/bucket-of types/Ipv4)]}
  [{:keys [id] :as options}]
  (let [found (if-let [given (:droplet options)]
                (b/grab given)
                (or (missing "digitalocean/public-ipv4" options [:id]) (droplet options)))]
    (b/pass found
            (fn [the-droplet]
              (if-let [address (public-ipv4-of the-droplet)]
                (log/info (b/grab address) (str "droplet " (:id the-droplet) ": " (:address address) "/"
                                                (:prefix-length address) " via " (:gateway address)))
                (b/fail (b/grab nil) (str "droplet " (or (:id the-droplet) id) " has no public IPv4 yet")))))))
