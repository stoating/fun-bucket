(ns fun-bucket.files.impl.copying
  "Copying files and folders into a folder, and emptying one: nothing through links."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.path.core :as paths]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.files.impl.types :as types])
  (:import [java.nio.file CopyOption Files StandardCopyOption]))

(defn- copy-problems
  {:malli/schema [:=> [:cat :string :string types/Copy] [:maybe [:sequential :string]]]}
  [root into {:keys [from to exclude] :as copy}]
  (if-let [problem (or (paths/path-problem root from true)
                       (when-not (paths/relative-path? (or to "."))
                         (str "copy " from ": :to must be a path inside " into))
                       (when-not (every? paths/relative-path? exclude)
                         (str "copy " from ": :exclude must be paths inside " from)))]
    [problem]
    (when-let [links (->> (paths/file-tree (io/file root from))
                          (filter paths/symlink?)
                          (remove (fn [file] (paths/excluded? exclude (paths/relative (io/file root from) file))))
                          seq)]
      [(str (:from copy) " holds links, which the copy would follow: " (str/join ", " (map str links))
            " (exclude them, or put the files themselves there)")])))

(defn- copy-file!
  {:malli/schema [:=> [:cat t/File t/File] :any]}
  [from to]
  (io/make-parents to)
  (Files/copy (.toPath from) (.toPath to)
              (into-array CopyOption [StandardCopyOption/REPLACE_EXISTING StandardCopyOption/COPY_ATTRIBUTES])))

(defn- copy-one!
  "Copies one copy into `into`; how many files."
  {:malli/schema [:=> [:cat :string :string types/Copy] :int]}
  [root into {:keys [from to exclude]}]
  (let [source (io/file root from)
        destination (io/file into (or to "."))]
    (if (.isDirectory source)
      (let [files (remove (fn [file] (paths/excluded? exclude (paths/relative source file)))
                          (paths/file-tree source))]
        (run! (fn [file] (copy-file! file (io/file destination (paths/relative source file)))) files)
        (count files))
      (do (copy-file! source (if (.isDirectory destination) (io/file destination (.getName source)) destination))
          1))))

(defn copy
  {:malli/schema [:=> [:cat types/CopyOptions] (t/bucket-of [:vector [:or types/Copied types/Copy]])]}
  [{:keys [from to exclude copies into root dry-run]}]
  (let [root (or root ".")
        into (or into ".")
        copies (or copies (when from [{:from from :to to :exclude exclude}]))
        problems (vec (mapcat (partial copy-problems root into) copies))]
    (cond
      (empty? copies) (b/fail (b/grab nil) "files/copy: give :from (and :to), or :copies")
      (seq problems)  (apply b/fail (b/grab nil) problems)
      dry-run         (log/log (b/grab (vec copies)) {:would-copy (count copies) :into into})
      :else
      (let [[counts failure] (type/attempt (fn [] (mapv (partial copy-one! root into) copies)))]
        (if failure
          (b/fail (b/grab nil) {:message (str "copying into " into " failed: " (ex-message failure)) :exception failure})
          (let [done (mapv (fn [{:keys [from to]} n] {:from from :to (or to ".") :files n}) copies counts)]
            (reduce log/log (b/grab done) (map (fn [one] (assoc one :copied-into into)) done))))))))

(defn- delete-tree!
  {:malli/schema [:=> [:cat t/File] :any]}
  [file]
  (when (and (.isDirectory file) (not (paths/symlink? file)))
    (run! delete-tree! (.listFiles file)))
  (io/delete-file file))

(defn- holds-here?
  {:malli/schema [:=> [:cat t/FileLike] :boolean]}
  [dir]
  (str/starts-with? (str (.getCanonicalFile (io/file ".")) "/") (str (.getCanonicalFile (io/file dir)) "/")))

(defn empty-dir
  {:malli/schema [:=> [:cat types/EmptyDirOptions] (t/bucket-of [:vector :string])]}
  [{:keys [dir keep]}]
  (cond
    (str/blank? dir)                  (b/fail (b/grab nil) "files/empty-dir: give the :dir")
    (not (.isDirectory (io/file dir))) (b/fail (b/grab nil) (str dir " is not a folder"))
    (holds-here? dir)                 (b/fail (b/grab nil) (str dir " holds the current folder: emptying it would delete it"))
    :else
    (let [removed (->> (.listFiles (io/file dir))
                       (remove (fn [file] (contains? (set keep) (.getName file))))
                       (sort-by (fn [file] (.getName file)))
                       vec)
          [_ failure] (type/attempt (fn [] (run! delete-tree! removed)))
          names (mapv (fn [file] (.getName file)) removed)]
      (if failure
        (b/fail (b/grab nil) {:message (str "emptying " dir " failed: " (ex-message failure)) :exception failure})
        (log/log (b/grab names) {:emptied dir :removed names :kept (vec keep)})))))
