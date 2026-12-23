(ns fun-bucket.github.impl.api
  "Any API call, given as text (for `fb github api`)."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.client :as client]
            [fun-bucket.github.impl.types :as types]))

(defn call
  {:malli/schema [:=> [:cat types/ApiOptions] t/Bucket]}
  [{:keys [path method body] :or {method "GET"} :as options}]
  (let [method-key (-> method str/lower-case keyword)
        passed (select-keys options [:token :api-url])]
    (if (str/blank? path)
      (b/fail (b/grab nil) "github api: give the path to call, like /repos/owner/name")
      (-> (http/json-text body)
          (b/pass (fn [parsed]
                    (client/request method-key path (cond-> passed
                                                      (some? parsed) (assoc :body parsed)))))
          (client/warn-when-anonymous passed)))))
