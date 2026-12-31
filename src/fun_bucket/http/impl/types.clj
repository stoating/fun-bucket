(ns fun-bucket.http.impl.types
  "The http tool's types: its options (the check's keys written out in each, for bb types:sync).")

(def Checked
  "A check that passed: the address and the status it answered with."
  [:map [:url :string] [:status :int]])

(def CheckOptions
  [:map
   [:url {:description "The address to GET, e.g. https://staging.stoating.com/"} :string]
   [:status {:optional true :description "The status it must answer with (default: any 2xx)"} [:maybe :int]]
   [:contains {:optional true :description "Text the page must contain"} [:maybe :string]]
   [:request-timeout-ms {:optional true :description "How long one request may take (default: 10 seconds)"}
    [:maybe [:int {:min 1}]]]])

(def WaitOptions
  [:map
   [:url {:description "The address to GET, e.g. https://staging.stoating.com/"} :string]
   [:status {:optional true :description "The status it must answer with (default: any 2xx)"} [:maybe :int]]
   [:contains {:optional true :description "Text the page must contain"} [:maybe :string]]
   [:request-timeout-ms {:optional true :description "How long one request may take (default: 10 seconds)"}
    [:maybe [:int {:min 1}]]]
   [:timeout-ms {:optional true :description "How long to keep trying (default: 2 minutes)"} [:maybe [:int {:min 1}]]]
   [:interval-ms {:optional true :description "How long between tries (default: 2 seconds)"} [:maybe [:int {:min 0}]]]])
