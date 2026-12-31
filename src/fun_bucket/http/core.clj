(ns fun-bucket.http.core
  "Is a site up: an HTTP GET judged by its status and page, once or until it passes. The command line: docs/http.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.http.impl.checks :as checks]
            [fun-bucket.http.impl.types :as types]))

(defn check
  "Checks a site once: GET it; the status it answered with, or why it doesn't pass.

   Options:
   - :url                 The address to GET, e.g. https://staging.stoating.com/ (required)
   - :status              The status it must answer with (default: any 2xx)
   - :contains            Text the page must contain
   - :request-timeout-ms  How long one request may take (default: 10 seconds)

   Returns: a bucket of Checked

   Types:
   ```clojure
   ;; CheckOptions
   [:map
    [:url :string]
    [:status {:optional true} [:maybe :int]]
    [:contains {:optional true} [:maybe :string]]
    [:request-timeout-ms {:optional true} [:maybe [:int {:min 1}]]]]

   ;; Checked
   [:map [:url :string] [:status :int]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/CheckOptions)] (t/bucket-of types/Checked)]}
  [& args]
  (checks/check (input/options "http/check" #{:url :status :contains :request-timeout-ms} args)))

(defn wait
  "Waits until a site passes the check; a failure, with the last reason, when the time runs out.

   Options:
   - :url                 The address to GET, e.g. https://staging.stoating.com/ (required)
   - :status              The status it must answer with (default: any 2xx)
   - :contains            Text the page must contain
   - :request-timeout-ms  How long one request may take (default: 10 seconds)
   - :timeout-ms          How long to keep trying (default: 2 minutes)
   - :interval-ms         How long between tries (default: 2 seconds)

   Returns: a bucket of Checked

   Types:
   ```clojure
   ;; WaitOptions
   [:map
    [:url :string]
    [:status {:optional true} [:maybe :int]]
    [:contains {:optional true} [:maybe :string]]
    [:request-timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:timeout-ms {:optional true} [:maybe [:int {:min 1}]]]
    [:interval-ms {:optional true} [:maybe [:int {:min 0}]]]]

   ;; Checked
   [:map [:url :string] [:status :int]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/WaitOptions)] (t/bucket-of types/Checked)]}
  [& args]
  (checks/wait-until-healthy (input/options "http/wait" #{:url :status :contains :request-timeout-ms
                                                         :timeout-ms :interval-ms}
                                            args)))
