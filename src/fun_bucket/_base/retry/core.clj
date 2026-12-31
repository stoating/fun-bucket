(ns fun-bucket.-base.retry.core
  "Trying a function again when it fails, for any tool, the CLI's --retry and the flows. A function that must run only
   once (it would make a second droplet, a second issue) carries {:fun-bucket/once true}, or :unless-get for an API
   call that is safe to repeat only as a GET; retrying refuses it."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.-base.wait.core :as wait]))

(def default-interval-ms 2000)

(defn- options-of
  "Keyword args, or the map alone, as a map."
  {:malli/schema [:=> [:cat [:maybe [:sequential :any]]] :map]}
  [args]
  (cond
    (and (= 1 (count args)) (map? (first args))) (first args)
    (even? (count args)) (apply hash-map args)
    :else {}))

(defn- fn-name
  {:malli/schema [:=> [:cat :any] :string]}
  [f]
  (if (var? f)
    (let [{:keys [ns name]} (meta f)] (str (ns-name ns) "/" name))
    "the function"))

(defn refusal
  "Why `f` must not be retried with `args`, or nil: its {:fun-bucket/once} mark (a var's; a plain fn carries none)."
  {:malli/schema [:=> [:cat :any [:maybe [:sequential :any]]] [:maybe :string]]}
  [f args]
  (let [once (when (var? f) (:fun-bucket/once (meta f)))
        method (some-> (:method (options-of args)) name str/upper-case)]
    (cond
      (true? once) (str (fn-name f) " runs once: retrying it could do it twice")
      (and (= :unless-get once) method (not= "GET" method))
      (str (fn-name f) " with method " method " runs once: retrying it could do it twice (only a GET is retried)"))))

(defn- note
  {:malli/schema [:=> [:cat :int :int t/Bucket] :string]}
  [n times result]
  (str "try " n " of " (inc times) " failed (" (-> result :errors first :message) "); trying again"))

(defn retrying
  "(apply f args), and again while it fails, up to `times` more, `interval-ms` apart. The last try's value and errors;
   every try's logs, with a line before each retry."
  {:malli/schema [:=> [:cat :any [:maybe [:sequential :any]] t/RetryOptions] t/Bucket]}
  [f args {:keys [times interval-ms]}]
  (if-let [why (refusal f args)]
    (b/fail (b/grab nil) why)
    (loop [n 1
           logs []]
      (let [result (apply f args)]
        (if (or (not (b/failed? result)) (> n times))
          (update result :logs (fn [own] (into logs own)))
          (let [noted (log/warning (b/grab nil) (note n times result))]
            (wait/pause! (or interval-ms default-interval-ms))
            (recur (inc n) (-> logs (into (:logs result)) (into (:logs noted))))))))))
