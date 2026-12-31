(ns fun-bucket.-base.ssh.impl.files
  "The files ssh is given (a private key, known hosts), in a private temporary folder only while it runs."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log.secret :as secret]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t])
  (:import (java.nio.file Files)
           (java.nio.file.attribute FileAttribute PosixFilePermissions)))

(defn- private-dir
  {:malli/schema [:=> [:cat] :any]}
  []
  (Files/createTempDirectory "fb-ssh" (into-array FileAttribute
                                                  [(PosixFilePermissions/asFileAttribute
                                                    (PosixFilePermissions/fromString "rwx------"))])))

(defn write-key!
  "{:trace false}: it reveals the key. ssh refuses a key file others can read, and one without its last newline."
  {:trace false
   :malli/schema [:=> [:cat :any t/Token] :string]}
  [dir key]
  (let [file (io/file (str dir) "key")
        text (secret/reveal key)]
    (spit file (if (str/ends-with? text "\n") text (str text "\n")))
    (Files/setPosixFilePermissions (.toPath file) (PosixFilePermissions/fromString "rw-------"))
    (str file)))

(defn write-known-hosts!
  {:malli/schema [:=> [:cat :any :string] :string]}
  [dir text]
  (let [file (io/file (str dir) "known_hosts")]
    (spit file text)
    (str file)))

(defn- delete-dir!
  {:malli/schema [:=> [:cat :any] :nil]}
  [dir]
  (doseq [file (reverse (file-seq (io/file (str dir))))]
    (io/delete-file file true))
  nil)

(defn with-private-dir
  "Calls (f dir) with a folder only you can read, removed after (also when f throws)."
  {:malli/schema [:=> [:cat t/AnyFn] t/Bucket]}
  [f]
  (let [[dir failure] (type/attempt private-dir)]
    (if failure
      (b/fail (b/grab nil) {:message (str "could not make a private folder for the ssh files: " (ex-message failure))
                            :exception failure})
      (try
        (f dir)
        (finally (delete-dir! dir))))))
