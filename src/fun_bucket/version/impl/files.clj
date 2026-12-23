(ns fun-bucket.version.impl.files
  "Versions written in files, between the text before and after them."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.path.core :as paths]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.version.impl.types :as types])
  (:import [java.util.regex Matcher Pattern]))

(def version-text
  "What a version looks like: 1.2.3, or 1.2.3-rc.1."
  "\\d+\\.\\d+\\.\\d+(?:-[0-9A-Za-z.-]+)?")

(defn check
  {:malli/schema [:=> [:cat types/CheckOptions] (t/bucket-of :string)]}
  [{:keys [version]}]
  (if (and (string? version) (re-matches (re-pattern version-text) version))
    (b/grab version)
    (b/fail (b/grab nil) (str "not a version: " (pr-str version) " (a version is like 1.2.0, or 1.2.0-rc.1)"))))

(defn- marker-problem
  {:malli/schema [:=> [:cat :string :map] [:maybe :string]]}
  [dir {:keys [path before after] :as marker}]
  (cond
    (not (and (string? before) (not (str/blank? before)) (string? after)))
    (str "version file " (pr-str path) ": :before (not blank) and :after must be the text around the version, in "
         (pr-str marker))

    :else
    (paths/path-problem dir path true)))

(defn version-pattern
  {:trace :detail
   :malli/schema [:=> [:cat types/VersionFile] t/Regex]}
  [{:keys [before after]}]
  (re-pattern (str (Pattern/quote before) "(" version-text ")" (Pattern/quote after))))

(defn- found
  "Each marker with the versions between its texts in its file."
  {:malli/schema [:=> [:cat :string [:sequential types/VersionFile]] [:vector [:map [:path :string] [:versions [:vector :string]]]]]}
  [dir files]
  (mapv (fn [{:keys [path] :as marker}]
          (assoc marker :versions (mapv second (re-seq (version-pattern marker) (slurp (io/file dir path))))))
        files))

(defn- checked
  "A bucket of `files` with what each holds, or the reasons they can't be read: a bad marker, a file not there,
   no version where it says."
  {:malli/schema [:=> [:cat :string [:maybe [:sequential types/VersionFile]]] t/Bucket]}
  [dir files]
  (let [problems (keep (partial marker-problem dir) files)]
    (cond
      (empty? files)   (b/fail (b/grab nil) "give the version :files, a vector of {:path :before :after}")
      (seq problems)   (apply b/fail (b/grab nil) problems)
      :else
      (let [read (found dir files)
            missing (keep (fn [{:keys [path before after versions]}]
                            (when (empty? versions)
                              (str path ": no version between " (pr-str before) " and " (pr-str after))))
                          read)]
        (if (seq missing)
          (apply b/fail (b/grab nil) missing)
          (b/grab read))))))

(defn find-versions
  {:malli/schema [:=> [:cat types/FindOptions] (t/bucket-of [:vector types/FoundVersion])]}
  [{:keys [files dir]}]
  (b/stir-in (checked (or dir ".") files)
             (fn [read] (mapv (fn [{:keys [path versions]}] {:path path :version (first versions)}) read))))

(defn- set-in
  {:malli/schema [:=> [:cat :string types/VersionFile :string] :string]}
  [text marker version]
  (str/replace text (version-pattern marker)
               (Matcher/quoteReplacement (str (:before marker) version (:after marker)))))

(defn- written!
  "Sets `version` at every marker of `path`; whether the file changed."
  {:malli/schema [:=> [:cat :string [:tuple :string [:sequential types/VersionFile]] :string] [:map [:path :string] [:changed? :boolean]]]}
  [dir [path markers] version]
  (let [file (io/file dir path)
        before (slurp file)
        after (reduce (fn [text marker] (set-in text marker version)) before markers)]
    (when (not= before after)
      (spit file after))
    {:path path :changed? (not= before after)}))

(defn write
  {:malli/schema [:=> [:cat types/WriteOptions] (t/bucket-of [:vector :string])]}
  [{:keys [version files dir]}]
  (let [dir (or dir ".")]
    (-> (check {:version version})
        (b/pass (fn [_] (checked dir files)))
        (b/pass (fn [read]
                  (let [[results failure] (type/attempt (fn [] (mapv (fn [entry] (written! dir entry version))
                                                                     (group-by :path files))))]
                    (if failure
                      (b/fail (b/grab nil) {:message (str "writing the version failed: " (ex-message failure))
                                            :exception failure})
                      (let [changed (vec (keep (fn [{:keys [path changed?]}] (when changed? path)) results))]
                        (reduce log/log
                                (b/grab changed)
                                (map (fn [{:keys [path versions]}] {:file path :was (first versions) :now version})
                                     read))))))))))
