(ns fun-bucket.-base.path.core
  "Paths inside a folder: relative, without .., not links (which reading or writing would follow out of it)."
  (:require [bucket :as b]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t])
  (:import [java.nio.file Files]))

(defn relative-path?
  "A path that stays inside the folder it is read from: relative, without .."
  {:trace :detail
   :malli/schema [:=> [:cat :any] :boolean]}
  [path]
  (and (string? path)
       (not (str/blank? path))
       (not (.isAbsolute (io/file path)))
       (not-any? #{".."} (str/split path #"[/\\]"))))

(defn symlink?
  {:trace :detail
   :malli/schema [:=> [:cat t/FileLike] :boolean]}
  [file]
  (Files/isSymbolicLink (.toPath (io/file file))))

(defn file-tree
  "`file`, or every file under it when it is a folder; links are files here, never followed."
  {:trace :detail
   :malli/schema [:=> [:cat t/File] [:sequential t/File]]}
  [file]
  (if (and (.isDirectory file) (not (symlink? file)))
    (mapcat file-tree (sort (.listFiles file)))
    [file]))

(defn relative
  "`file`'s path from `root`, with / between the parts."
  {:trace :detail
   :malli/schema [:=> [:cat t/FileLike t/FileLike] :string]}
  [root file]
  (str/replace (str (.relativize (.toPath (io/file root)) (.toPath (io/file file)))) "\\" "/"))

(defn excluded?
  "Is `path` one of `exclude`, or inside one?"
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe t/Paths] :string] :boolean]}
  [exclude path]
  (boolean (some (fn [ex]
                   (let [ex (str/replace ex #"/+$" "")]
                     (or (= path ex) (str/starts-with? path (str ex "/")))))
                 exclude)))

(defn path-problem
  "Why `path` in `root` can't be used as it is, or nil: not a path inside it, a link, led out of it by a link, or,
   with `exist?`, not there."
  {:malli/schema [:=> [:cat :string :any t/Flag] [:maybe :string]]}
  [root path exist?]
  (if-not (relative-path? path)
    (str (pr-str path) " is not a path inside " root " (relative, without ..)")
    (let [file (io/file root path)
          inside (str (.getCanonicalFile (io/file root)) "/")]
      (cond
        (symlink? file)
        (str path " is a link")

        (not (str/starts-with? (str (.getCanonicalFile file) "/") inside))
        (str path " leads out of " root " through a link")

        (and exist? (not (.exists file)))
        (str "there is no " path " in " root)))))

(defn check-paths
  {:malli/schema [:=> [:cat t/CheckPathsOptions] (t/bucket-of t/Paths)]}
  [{:keys [paths root exist]}]
  (let [root (or root ".")
        problems (vec (keep (fn [path] (path-problem root path exist)) paths))]
    (if (seq problems)
      (apply b/fail (b/grab nil) problems)
      (b/grab (vec paths)))))
