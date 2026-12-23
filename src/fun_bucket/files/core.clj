(ns fun-bucket.files.core
  "Files and folders as buckets: paths kept inside a folder, copies, emptying, EDN. The command line: docs/files.md."
  (:require [fun-bucket.-base.edn.core :as data]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.path.core :as paths]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.files.impl.copying :as copying]
            [fun-bucket.files.impl.types :as types]))

(defn check-paths
  "The :paths, when each stays inside :root (relative, no .., no links); with :exist, is there too.

   Options:
   - :paths  The paths (required)
   - :root   The folder they are in (default: the current one)
   - :exist  Each must be there too

   Returns: a bucket of Paths

   Types:
   ```clojure
   ;; CheckPathsOptions
   [:map [:paths Paths] [:root {:optional true} [:maybe :string]] [:exist {:optional true} Flag]]

   ;; Paths
   [:sequential :string]

   ;; Flag
   [:maybe :boolean]
   ```"
  {:malli/schema [:=> [:cat (t/options t/CheckPathsOptions)] (t/bucket-of t/Paths)]}
  [& args]
  (paths/check-paths (input/options "files/check-paths" #{:paths :root :exist} args)))

(defn copy
  "Copies :from to :to in :into (or each of :copies), after checking every source; nothing through links.

   Options:
   - :from     The file or folder to copy, inside :root
   - :to       Where in :into (default: its top)
   - :exclude  Paths inside :from to leave out
   - :copies   Several copies at once, instead of :from, :to and :exclude
   - :into     The folder to copy into (default: the current one)
   - :root     The folder the sources are in (default: the current one)
   - :dry-run  Only check, copy nothing

   Returns: a bucket of [:vector [:or Copied Copy]]

   Types:
   ```clojure
   ;; CopyOptions
   [:map
    [:from {:optional true} [:maybe :string]]
    [:to {:optional true} [:maybe :string]]
    [:exclude {:optional true} [:maybe Paths]]
    [:copies {:optional true} [:maybe [:sequential Copy]]]
    [:into {:optional true} [:maybe :string]]
    [:root {:optional true} [:maybe :string]]
    [:dry-run {:optional true} Flag]]

   ;; Paths
   [:sequential :string]

   ;; Copy
   [:map
    [:from :string]
    [:to {:optional true} [:maybe :string]]
    [:exclude {:optional true} [:maybe Paths]]]

   ;; Flag
   [:maybe :boolean]

   ;; Copied
   [:map [:from :string] [:to :string] [:files :int]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/CopyOptions)] (t/bucket-of [:vector [:or types/Copied types/Copy]])]}
  [& args]
  (copying/copy (input/options "files/copy" #{:from :to :exclude :copies :into :root :dry-run} args)))

(defn empty-dir
  "Deletes everything in :dir but the names in :keep.

   Options:
   - :dir   The folder (required)
   - :keep  Names to keep, e.g. .git

   Returns: a bucket of [:vector :string]

   Types:
   ```clojure
   ;; EmptyDirOptions
   [:map [:dir :string] [:keep {:optional true} [:maybe Paths]]]

   ;; Paths
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/EmptyDirOptions)] (t/bucket-of [:vector :string])]}
  [& args]
  (copying/empty-dir (input/options "files/empty-dir" #{:dir :keep} args)))

(defn read-edn
  "The EDN file at :path, read.

   Options:
   - :path  The file (required)

   Returns: a bucket

   Types:
   ```clojure
   ;; EdnOptions
   [:map [:path :string]]
   ```"
  {:malli/schema [:=> [:cat (t/options t/EdnOptions)] t/Bucket]}
  [& args]
  (data/read-edn (input/options "files/read-edn" #{:path} args)))
