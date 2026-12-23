(ns fun-bucket.helpers.test-dirs
  "Temporary directories."
  (:require [clojure.java.io :as io])
  (:import (java.nio.file Files)
           (java.nio.file.attribute FileAttribute)))

(defn- delete-tree [file]
  (when (.isDirectory file)
    (run! delete-tree (.listFiles file)))
  (io/delete-file file true))

(defn write-files!
  [dir files]
  (doseq [[path text] files]
    (let [file (io/file dir path)]
      (io/make-parents file)
      (spit file text))))

(defn with-dir
  [files f]
  (let [dir (.toFile (Files/createTempDirectory "fun-bucket" (make-array FileAttribute 0)))]
    (try
      (write-files! dir files)
      (f (str dir))
      (finally (delete-tree dir)))))

(defn link!
  "Makes `link` a symbolic link to `target`."
  [link target]
  (Files/createSymbolicLink (.toPath (io/file link)) (.toPath (io/file target)) (make-array FileAttribute 0)))
