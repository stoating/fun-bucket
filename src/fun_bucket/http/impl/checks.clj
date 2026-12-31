(ns fun-bucket.http.impl.checks
  "Is a site up? One GET, judged by its status and (optionally) its page; and waiting until it is."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.-base.wait.core :as wait]
            [fun-bucket.http.impl.types :as types]))

(def default-request-timeout-ms 10000)

(def default-timeout-ms (* 2 60 1000))

(def default-interval-ms 2000)

(defn problem
  "Why an answer doesn't pass, or nil when it does."
  {:trace :detail
   :malli/schema [:=> [:cat types/CheckOptions t/Response] [:maybe :string]]}
  [{:keys [status contains]} response]
  (let [got (:status response)
        body (str (:body response))]
    (cond
      (and status (not= status got)) (str "expected " status)
      (and (nil? status) (not (<= 200 got 299))) "expected 2xx"
      (and contains (not (str/includes? body contains))) (str "the page doesn't contain " (pr-str contains)))))

(defn check
  "Redirects are followed and certificates checked, as a browser does."
  {:malli/schema [:=> [:cat types/CheckOptions] (t/bucket-of types/Checked)]}
  [{:keys [url request-timeout-ms] :as options}]
  (if (str/blank? url)
    (b/fail (b/grab nil) "http/check needs :url")
    (let [[response failure] (type/attempt (fn [] (http/send-request {:method :get
                                                                         :uri url
                                                                         :headers {"User-Agent" "fun-bucket"}
                                                                         :timeout (or request-timeout-ms
                                                                                      default-request-timeout-ms)})))]
      (if failure
        (b/fail (b/grab nil) {:message (str "GET " url " got no answer: " (or (ex-message failure) (str (type failure))))
                              :exception failure})
        (let [line (str "GET " url " -> " (:status response))]
          (if-let [why (problem options response)]
            (b/fail (log/info (b/grab nil) line) {:message (str line ": " why) :status (:status response)})
            (log/info (b/grab {:url url :status (:status response)}) line)))))))

(defn wait-until-healthy
  {:malli/schema [:=> [:cat types/WaitOptions] (t/bucket-of types/Checked)]}
  [{:keys [url timeout-ms interval-ms] :as options}]
  (wait/until (fn [] (check (select-keys options [:url :status :contains :request-timeout-ms])))
              some?
              {:what (str url " healthy")
               :timeout-ms (or timeout-ms default-timeout-ms)
               :interval-ms (or interval-ms default-interval-ms)
               :retry-failures true}))
