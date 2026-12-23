(ns fun-bucket.files.core
  "Files and folders as buckets: paths kept inside a folder, copies, emptying, EDN. Options: see docs/files.md."
  (:require [fun-bucket.-base.edn.core :as data]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.path.core :as paths]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.files.impl.copying :as copying]
            [fun-bucket.files.impl.types :as types]))

(defn check-paths
  "The :paths, when each stays inside :root (relative, no .., no links); with :exist, is there too."
  {:malli/schema [:=> [:cat (t/options t/CheckPathsOptions)] (t/bucket-of t/Paths)]}
  [& args]
  (paths/check-paths (input/options "files/check-paths" #{:paths :root :exist} args)))

(defn copy
  "Copies :from to :to in :into (or each of :copies), after checking every source; nothing through links."
  {:malli/schema [:=> [:cat (t/options types/CopyOptions)] (t/bucket-of [:vector [:or types/Copied types/Copy]])]}
  [& args]
  (copying/copy (input/options "files/copy" #{:from :to :exclude :copies :into :root :dry-run} args)))

(defn empty-dir
  "Deletes everything in :dir but the names in :keep."
  {:malli/schema [:=> [:cat (t/options types/EmptyDirOptions)] (t/bucket-of [:vector :string])]}
  [& args]
  (copying/empty-dir (input/options "files/empty-dir" #{:dir :keep} args)))

(defn read-edn
  {:malli/schema [:=> [:cat (t/options t/EdnOptions)] t/Bucket]}
  [& args]
  (data/read-edn (input/options "files/read-edn" #{:path} args)))
