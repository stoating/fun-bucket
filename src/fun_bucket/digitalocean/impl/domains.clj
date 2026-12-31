(ns fun-bucket.digitalocean.impl.domains
  "A domain's records: list, set (exactly one record of a name and type holds a value), delete."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.digitalocean.impl.client :as client]
            [fun-bucket.digitalocean.impl.types :as types]))

(def default-ttl 300)

(defn- missing
  {:malli/schema [:=> [:cat :string :map [:sequential :keyword]] [:maybe t/Bucket]]}
  [fn-name options required]
  (when-let [absent (seq (remove (fn [k] (some? (get options k))) required))]
    (b/fail (b/grab nil) (str fn-name " needs " (str/join ", " absent)))))

(defn full-name
  "The API filters by the full name: fra1-01 is fra1-01.stoating.com, @ the domain itself."
  {:trace :detail
   :malli/schema [:=> [:cat :string :string] :string]}
  [record-name domain]
  (if (= "@" record-name) domain (str record-name "." domain)))

(defn- records-path
  {:malli/schema [:=> [:cat :string] :string]}
  [domain]
  (str "/v2/domains/" domain "/records"))

(defn records
  {:malli/schema [:=> [:cat types/RecordsOptions] (t/bucket-of [:vector :map])]}
  [{:keys [domain type name] :as options}]
  (or (missing "digitalocean/records" options [:domain])
      (client/all-pages (records-path domain) :domain_records
                        (cond-> {}
                          type (assoc "type" type)
                          name (assoc "name" (full-name name domain)))
                        options)))

(defn- record-body
  {:malli/schema [:=> [:cat types/SetRecordOptions] :map]}
  [{:keys [type name data ttl]}]
  {:type type :name name :data data :ttl (or ttl default-ttl)})

(defn- unchanged?
  {:malli/schema [:=> [:cat :map :map] :boolean]}
  [record body]
  (and (= (:data record) (:data body)) (= (:ttl record) (:ttl body))))

(defn- line
  {:malli/schema [:=> [:cat types/SetRecordOptions] :string]}
  [{:keys [domain type name data]}]
  (str type " " (full-name name domain) " " data))

(defn set-record
  "Creates the record, updates the one there, or leaves it as it is; more than one of that name and type is for a
   person to sort out."
  {:malli/schema [:=> [:cat types/SetRecordOptions] (t/bucket-of :map)]}
  [{:keys [domain type name] :as options}]
  (or (missing "digitalocean/record-set" options [:domain :type :name :data])
      (b/pass (records (select-keys options [:domain :type :name :token :credential-source :api-url]))
              (fn [found]
                (let [body (record-body options)]
                  (case (count found)
                    0 (-> (client/request :post (records-path domain) {:body body} options)
                          (b/pass (fn [answer] (log/info (b/grab (:domain_record answer)) (str "created " (line options))))))
                    1 (let [[record] found]
                        (if (unchanged? record body)
                          (log/info (b/grab record) (str "unchanged " (line options)))
                          (-> (client/request :put (str (records-path domain) "/" (:id record)) {:body body} options)
                              (b/pass (fn [answer]
                                        (log/info (b/grab (:domain_record answer))
                                                  (str "updated " (line options) " (was " (:data record) ")")))))))
                    (b/fail (b/grab found)
                            (str (count found) " " type " records named " (full-name name domain)
                                 ": set expects at most one; delete the extra ones first"))))))))

(defn delete-record
  "The value is the deleted record's id."
  {:malli/schema [:=> [:cat types/DeleteRecordOptions] (t/bucket-of types/Id)]}
  [{:keys [domain id] :as options}]
  (or (missing "digitalocean/record-delete" options [:domain :id])
      (b/pass (client/request :delete (str (records-path domain) "/" id) {} options)
              (fn [_] (b/grab id)))))
