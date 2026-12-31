(ns fun-bucket.-base.types.core
  "The types every tool shares, as malli schemas written as plain data (bucket.types' style; reading them needs no
   library). Each function carries its own as {:malli/schema [:=> [:cat args...] ret]}; the tests check every call."
  (:require [bucket.log.secret :as secret]
            [bucket.types :as bt]))

(defn file?
  {:malli/schema [:=> [:cat :any] :boolean]}
  [x]
  (instance? java.io.File x))

(defn options
  "The keyword arguments a front door takes: :key value pairs, or the map alone, of type `options-map`."
  {:malli/schema [:=> [:cat [:vector :any]] [:vector :any]]}
  [options-map]
  (if (next options-map)
    (bt/keyword-options options-map)
    [:? :map]))

(defn- options-map
  {:malli/schema [:=> [:cat [:vector :any]] [:vector :any]]}
  [fn-schema]
  (let [options (-> fn-schema second last)]
    (if (= :alt (first options))
      (-> options last second)
      [:map])))

(defn- described-key
  {:malli/schema [:=> [:cat [:vector :any]] [:maybe [:tuple :keyword :string]]]}
  [[k properties]]
  (when-let [description (and (map? properties) (:description properties))]
    [k description]))

(defn option-descriptions
  "The :description of each option a front door's schema ([:=> [:cat ... (options m)] ret]) takes, by key."
  {:malli/schema [:=> [:cat [:vector :any]] [:map-of :keyword :string]]}
  [fn-schema]
  (->> (options-map fn-schema)
       rest
       (keep described-key)
       (into {})))

(defn bucket-of
  "A Bucket holding a `value`, or nil once it failed."
  {:malli/schema [:=> [:cat :any] [:vector :any]]}
  [value]
  (bt/bucket-of value))

(def Bucket bt/Bucket)

(def AnyFn bt/AnyFn)

(def Thrown bt/Thrown)

(def Regex bt/Regex)

(def ErrorEntry bt/ErrorEntry)

(def Dir
  "The folder a command runs in; nil: here."
  [:maybe :string])

(def Paths [:sequential :string])

(def Lines
  "What a program printed, a line each."
  [:sequential :string])

(def Command
  "A program and its arguments, no shell."
  [:sequential :string])

(def Flag
  "An option that is on or off; nil: not given, off."
  [:maybe :boolean])

(def File [:fn file?])

(def FileLike
  "A path, or the file it names."
  [:or :string File])

(def Secret
  "A value marked secret (bucket.log.secret/mark): it prints as <redacted>."
  [:fn secret/secret?])

(def Token
  "A token, best marked secret."
  [:or :string Secret])

(def Reference
  "Where a secret is: \"source:key\", or {:source :key}."
  [:or :string [:map [:source [:or :keyword :string]] [:key :string]]])

(def Ran
  "What a finished program left: its exit, what it printed; :timed-out when it was stopped."
  [:map [:exit :int] [:out :string] [:err :string] [:timed-out {:optional true} :boolean]])

(def Port [:int {:min 1 :max 65535}])

(def HostKey
  "A host's public key, \"ssh-ed25519 AAAA...\"; a known_hosts or .pub line holding one will do."
  :string)

(def SshConnection
  "How to reach a host over SSH, beyond its address: what _base ssh takes."
  [:map
   [:port {:optional true} [:maybe Port]]
   [:identity {:optional true} [:maybe :string]]
   [:key {:optional true} [:maybe Token]]
   [:key-source {:optional true} [:maybe Reference]]
   [:host-key {:optional true} [:maybe HostKey]]
   [:accept-new-host-key {:optional true} Flag]
   [:connect-timeout {:optional true} [:maybe [:int {:min 1}]]]])

(def WaitOptions
  "_base wait's until: how long, how often, for what (the log's words)."
  [:map
   [:what :string]
   [:timeout-ms [:int {:min 1}]]
   [:interval-ms {:optional true} [:int {:min 0}]]
   [:retry-failures {:optional true} :boolean]])

(def RetryOptions
  "_base retry's retrying: how many more tries, and how long between them."
  [:map
   [:times [:int {:min 0}]]
   [:interval-ms {:optional true} [:int {:min 0}]]])

(def ProgramOptions
  "_base program's run options."
  [:map
   [:env {:optional true :description "Variables set over the inherited environment (nil: removed); values may be marked secret"}
    [:map-of :string [:maybe [:or :string Secret]]]]
   [:in {:optional true :description "Text given to the program on stdin (may be marked secret)"} [:or :string Secret]]
   [:timeout-ms {:optional true :description "Stop the program after this many milliseconds, failing the bucket"} [:int {:min 1}]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} Flag]
   [:plain {:optional true :description "Strip terminal colours and other escape codes from what is kept (not from what streams)"}
    Flag]])

(def Method
  "An HTTP method: :get, :post, ..."
  :keyword)

(def RequestOptions
  "_base http's request options."
  [:map
   [:headers {:optional true} [:maybe [:map-of :string :string]]]
   [:body {:optional true} :any]
   [:query {:optional true} [:maybe [:map-of [:or :keyword :string] :any]]]
   [:token {:optional true} [:maybe Token]]
   [:label {:optional true} :string]
   [:secret-answer {:optional true} :boolean]])

(def Request
  "An HTTP request as babashka's http-client takes it, before `authorize`."
  [:map
   [:method Method]
   [:uri :string]
   [:headers [:map-of :string :string]]
   [:token {:optional true} Token]
   [:body {:optional true} :string]
   [:query-params {:optional true} :map]
   [:timeout {:optional true} [:int {:min 1}]]
   [:secret-answer {:optional true} :boolean]])

(def Response
  [:map [:status :int] [:headers {:optional true} :map] [:body {:optional true} [:maybe :any]]])

(def CheckPathsOptions
  [:map
   [:paths {:description "The paths"} Paths]
   [:root {:optional true :description "The folder they are in (default: the current one)"} [:maybe :string]]
   [:exist {:optional true :description "Each must be there too"} Flag]])

(def EdnOptions [:map [:path {:description "The file"} :string]])

(def Found
  "What reading a secret found: the secret, or why not."
  [:or [:map [:secret Secret]] [:map [:failure :string]]])
