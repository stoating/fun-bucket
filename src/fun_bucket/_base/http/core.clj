(ns fun-bucket.-base.http.core
  "Calling a JSON API as a bucket. A token stays marked secret until `authorize`; an answer that is a secret
   (:secret-answer) is marked from the moment it arrives."
  (:require [babashka.http-client :as http]
            [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [fun-bucket.-base.http.impl.response :as response]
            [fun-bucket.-base.types.core :as t]))

(defn- build-request
  {:malli/schema [:=> [:cat t/Method :string t/RequestOptions] t/Request]}
  [method url {:keys [headers body query token] :as options}]
  (cond-> {:method method
           :uri url
           :headers (or headers {})}
    token (assoc :token token)
    (:secret-answer options) (assoc :secret-answer true)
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
  "The only network access; tests replace it. With :secret-answer, the body comes back marked secret."
  {:malli/schema [:=> [:cat t/Request] t/Response]}
  [request]
  (-> (http/request (-> request
                        (dissoc :secret-answer)
                        authorize
                        (assoc :throw false)))
      (select-keys [:status :headers :body])
      (cond-> (:secret-answer request) (update :body secret/mark))))

(defn- answered-secretly
  "Like response/answered, for a body marked secret: revealed only here, to be parsed; the value marked again."
  {:trace false
   :malli/schema [:=> [:cat t/Method :string t/Response] t/Bucket]}
  [method label {:keys [status body]}]
  (let [line (response/request-line method label status)
        [parsed failure] (type/attempt (fn [] (some-> body secret/reveal (json/parse-string true))))]
    (cond
      (not (<= 200 status 299)) (-> (b/grab nil)
                                    (log/info line)
                                    (b/fail {:message (str line ": " (or (when (map? parsed) (:message parsed))
                                                                        "no message"))
                                             :status status}))
      failure (-> (b/grab nil)
                  (log/info line)
                  (b/fail (str line ": the answer is not JSON")))
      :else (-> (b/grab (secret/mark parsed))
                (log/info line)))))

(defn request
  "A bucket of the parsed answer to `method` `url`. Options: :headers, :body
   (sent as JSON), :query, :token (marked secret; sent as a Bearer token),
   :label (the call in the log; default the url), :secret-answer (the answer
   is a secret: its value comes marked, never logged or traced)."
  {:malli/schema [:=> [:cat t/Method :string t/RequestOptions] t/Bucket]}
  [method url options]
  (let [label (or (:label options) url)
        [answer failure] (type/attempt (fn [] (send-request (build-request method url options))))]
    (if failure
      (response/unanswered method label failure)
      (if (:secret-answer options)
        (answered-secretly method label answer)
        (response/answered method label answer)))))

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
