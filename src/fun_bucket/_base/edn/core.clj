(ns fun-bucket.-base.edn.core
  "Reading an EDN file as a bucket."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [fun-bucket.-base.types.core :as t]))

(defn read-edn
  {:malli/schema [:=> [:cat t/EdnOptions] t/Bucket]}
  [{:keys [path]}]
  (if-not (.isFile (io/file (str path)))
    (b/fail (b/grab nil) (str "no file at " path))
    (let [[data failure] (type/attempt (fn [] (edn/read-string (slurp path))))]
      (if failure
        (b/fail (b/grab nil) {:message (str path " is not readable EDN: " (ex-message failure)) :exception failure})
        (b/grab data)))))
