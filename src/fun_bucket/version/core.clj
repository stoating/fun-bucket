(ns fun-bucket.version.core
  "Versions as buckets: checking one, finding and setting it in files. The command line: docs/version.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.version.impl.files :as files]
            [fun-bucket.version.impl.repository :as repository]
            [fun-bucket.version.impl.types :as types]))

(defn check
  "The :version, when it is one (1.2.0, 1.2.0-rc.1).

   Options:
   - :version  The version (required)

   Returns: a bucket of :string

   Types:
   ```clojure
   ;; CheckOptions
   [:map [:version :string]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/CheckOptions)] (t/bucket-of :string)]}
  [& args]
  (files/check (input/options "version/check" #{:version} args)))

(defn find-versions
  "The version in each of :files ({:path :before :after}, the text around it).

   Options:
   - :files  The files, and the text around the version in each (required)
   - :dir    The folder the paths are in (default: the current one)

   Returns: a bucket of [:vector FoundVersion]

   Types:
   ```clojure
   ;; FindOptions
   [:map [:files [:sequential VersionFile]] [:dir {:optional true} Dir]]

   ;; VersionFile
   [:map [:path :string] [:before :string] [:after :string]]

   ;; Dir
   [:maybe :string]

   ;; FoundVersion
   [:map [:path :string] [:version :string]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/FindOptions)] (t/bucket-of [:vector types/FoundVersion])]}
  [& args]
  (files/find-versions (input/options "version/find-versions" #{:files :dir} args)))

(defn write
  "Sets :version in each of :files; the paths that changed. Changes nothing when one holds no version where it says.

   Options:
   - :version  The new version (required)
   - :files    The files, and the text around the version in each (required)
   - :dir      The folder the paths are in (default: the current one)

   Returns: a bucket of [:vector :string]

   Types:
   ```clojure
   ;; WriteOptions
   [:map [:version :string] [:files [:sequential VersionFile]] [:dir {:optional true} Dir]]

   ;; VersionFile
   [:map [:path :string] [:before :string] [:after :string]]

   ;; Dir
   [:maybe :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/WriteOptions)] (t/bucket-of [:vector :string])]}
  [& args]
  (files/write (input/options "version/write" #{:version :files :dir} args)))

(defn published
  "Whether the :version of the :library is in a Maven repository (Clojars by default): true or false.

   Options:
   - :library         The library, group/artifact: io.github.stoating/bucket (required)
   - :version         The version (required)
   - :repository-url  The Maven repository (default: Clojars, https://repo.clojars.org)

   Returns: a bucket of :boolean

   Types:
   ```clojure
   ;; PublishedOptions
   [:map [:library :string] [:version :string] [:repository-url {:optional true} [:maybe :string]]]
   ```"
  {:malli/schema [:=> [:cat (t/options types/PublishedOptions)] (t/bucket-of :boolean)]}
  [& args]
  (repository/published (input/options "version/published" #{:library :version :repository-url} args)))
