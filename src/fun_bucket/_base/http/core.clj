(ns fun-bucket.-base.http.core
  "Calling a JSON API as a bucket. A token stays marked secret until `authorize`."
  (:require [babashka.http-client :as http]
            [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [fun-bucket.-base.http.impl.response :as response]
            [fun-bucket.-base.types.core :as t]))

(defn- build-request
  {:malli/schema [:=> [:cat t/Method :string t/RequestOptions] t/Request]}
  [method url {:keys [headers body query token]}]
  (cond-> {:method method
           :uri url
           :headers (or headers {})}
    token (assoc :token token)
    (some? body) (-> (assoc :body (json/generate-string body))
                     (assoc-in [:headers "Content-Type"] "application/json"))
    (seq query) (assoc :query-params query)))

(defn- authorize
  "Reveals the token into the header: kept out of traces."
  {:trace false
   :malli/schema [:=> [:cat t/Request] :map]}
  [request]
  (let [request-token (:token request)]
    (cond-> (dissoc request :token)
      request-token (assoc-in [:headers "Authorization"]
                              (str "Bearer " (secret/reveal request-token))))))

(defn send-request
  "The only network access; tests replace it."
  {:malli/schema [:=> [:cat t/Request] t/Response]}
  [request]
  (-> (http/request (-> request
                        authorize
                        (assoc :throw false)))
      (select-keys [:status :headers :body])))

(defn request
  "A bucket of the parsed answer to `method` `url`. Options: :headers, :body
   (sent as JSON), :query, :token (marked secret; sent as a Bearer token),
   :label (the call in the log; default the url)."
  {:malli/schema [:=> [:cat t/Method :string t/RequestOptions] t/Bucket]}
  [method url options]
  (let [label (or (:label options) url)
        [answer failure] (type/attempt (fn [] (send-request (build-request method url options))))]
    (if failure
      (response/unanswered method label failure)
      (response/answered method label answer))))

(defn json-text
  "A bucket of JSON `text` as data; nil gives nil."
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe :string]] t/Bucket]}
  [text]
  (if (nil? text)
    (b/grab nil)
    (let [[parsed failure] (type/attempt (fn [] (json/parse-string text true)))]
      (if failure
        (b/fail (b/grab nil) (str "not JSON: " (ex-message failure)))
        (b/grab parsed)))))
