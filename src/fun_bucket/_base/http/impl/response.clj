(ns fun-bucket.-base.http.impl.response
  "An HTTP answer as a bucket: the parsed JSON body, a log line, an error for a failed status."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [cheshire.core :as json]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]))

(defn parse-body
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe :string]] :any]}
  [text]
  (if (str/blank? text)
    nil
    (let [[parsed failure] (type/attempt (fn [] (json/parse-string text true)))]
      (if failure
        {:message text}
        parsed))))

(defn request-line
  {:trace :detail
   :malli/schema [:=> [:cat t/Method :string :int] :string]}
  [method path status]
  (str (str/upper-case (name method)) " " path " -> " status))

(defn- success?
  {:malli/schema [:=> [:cat :int] :boolean]} [status]
  (<= 200 status 299))

(defn- error-message
  {:malli/schema [:=> [:cat :any] :string]}
  [body]
  (if (map? body)
    (or (:message body) "no message")
    "no message"))

(defn answered
  {:malli/schema [:=> [:cat t/Method :string t/Response] t/Bucket]}
  [method path response]
  (let [status (:status response)
        body (parse-body (:body response))
        line (request-line method path status)]
    (if (success? status)
      (-> (b/grab body)
          (log/info line))
      (-> (b/grab nil)
          (log/info line)
          (b/fail {:message (str line ": " (error-message body))
                   :status status
                   :body body})))))

(defn unanswered
  {:malli/schema [:=> [:cat t/Method :string t/Thrown] t/Bucket]}
  [method path failure]
  (-> (b/grab nil)
      (b/fail {:message (str (str/upper-case (name method)) " " path
                             " got no answer: " (ex-message failure))
               :exception failure})))
