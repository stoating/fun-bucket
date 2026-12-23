(ns fun-bucket.version.core
  "Versions as buckets: checking one, finding and setting it in files. Options: see docs/version.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.version.impl.files :as files]
            [fun-bucket.version.impl.types :as types]))

(defn check
  "The :version, when it is one (1.2.0, 1.2.0-rc.1)."
  {:malli/schema [:=> [:cat (t/options types/CheckOptions)] (t/bucket-of :string)]}
  [& args]
  (files/check (input/options "version/check" #{:version} args)))

(defn find-versions
  "The version in each of :files ({:path :before :after}, the text around it)."
  {:malli/schema [:=> [:cat (t/options types/FindOptions)] (t/bucket-of [:vector types/FoundVersion])]}
  [& args]
  (files/find-versions (input/options "version/find-versions" #{:files :dir} args)))

(defn write
  "Sets :version in each of :files; the paths that changed. Changes nothing when one holds no version where it says."
  {:malli/schema [:=> [:cat (t/options types/WriteOptions)] (t/bucket-of [:vector :string])]}
  [& args]
  (files/write (input/options "version/write" #{:version :files :dir} args)))
