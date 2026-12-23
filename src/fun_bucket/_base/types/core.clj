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
  "What clojure.java.shell/sh returns."
  [:map [:exit :int] [:out :string] [:err :string]])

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
   [:label {:optional true} :string]])

(def Request
  "An HTTP request as babashka's http-client takes it, before `authorize`."
  [:map
   [:method Method]
   [:uri :string]
   [:headers [:map-of :string :string]]
   [:token {:optional true} Token]
   [:body {:optional true} :string]
   [:query-params {:optional true} :map]])

(def Response
  [:map [:status :int] [:headers {:optional true} :map] [:body {:optional true} [:maybe :any]]])

(def CheckPathsOptions
  [:map
   [:paths Paths]
   [:root {:optional true} [:maybe :string]]
   [:exist {:optional true} Flag]])

(def EdnOptions [:map [:path :string]])

(def Found
  "What reading a secret found: the secret, or why not."
  [:or [:map [:secret Secret]] [:map [:failure :string]]])
