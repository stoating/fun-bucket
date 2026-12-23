(ns fun-bucket.helpers.test-repos
  "Real git repositories (and bare remotes) in temporary directories."
  (:require [clojure.java.shell :as shell]
            [fun-bucket.helpers.test-dirs :as dirs]))

(defn sh!
  [dir & args]
  (let [{:keys [exit out err]} (apply shell/sh "git" (concat args [:dir dir]))]
    (when-not (zero? exit)
      (throw (ex-info (str "git " (first args) " failed: " err) {:args args})))
    out))

(defn init!
  [dir]
  (sh! dir "init" "--quiet" "--initial-branch=main")
  (sh! dir "config" "user.name" "Test")
  (sh! dir "config" "user.email" "test@example.com")
  (sh! dir "config" "commit.gpgsign" "false"))

(defn with-repo
  [files f]
  (dirs/with-dir files
    (fn [dir]
      (init! dir)
      (sh! dir "add" "--all")
      (sh! dir "commit" "--quiet" "--allow-empty" "-m" "initial")
      (f dir))))

(defn with-remote
  [files f]
  (dirs/with-dir {}
    (fn [remote]
      (sh! remote "init" "--quiet" "--bare" "--initial-branch=main")
      (with-repo files
        (fn [dir]
          (sh! dir "remote" "add" "origin" remote)
          (sh! dir "push" "--quiet" "origin" "main")
          (f dir remote))))))
