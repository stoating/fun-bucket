(ns fun-bucket.git.impl.state
  "Where a repository is: its commit, branch, top folder, local changes and tags."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.git.impl.command :as command]
            [fun-bucket.git.impl.types :as types]))

(defn head
  {:malli/schema [:=> [:cat types/DirOptions] (t/bucket-of :string)]}
  [{:keys [dir]}]
  (b/stir-in (command/run dir ["rev-parse" "HEAD"]) first))

(defn branch
  {:malli/schema [:=> [:cat types/DirOptions] (t/bucket-of :string)]}
  [{:keys [dir]}]
  (b/stir-in (command/run dir ["rev-parse" "--abbrev-ref" "HEAD"]) first))

(defn root
  {:malli/schema [:=> [:cat types/DirOptions] (t/bucket-of :string)]}
  [{:keys [dir]}]
  (b/stir-in (command/run dir ["rev-parse" "--show-toplevel"]) first))

(defn status
  {:malli/schema [:=> [:cat types/StatusOptions] (t/bucket-of t/Lines)]}
  [{:keys [untracked-files dir]}]
  (b/stir-in (command/run dir
                          ["status" "--porcelain"]
                          (when untracked-files [(str "--untracked-files=" untracked-files)]))
             (fn [lines] (vec (remove str/blank? lines)))))

(defn tag-exists
  {:malli/schema [:=> [:cat types/TagExistsOptions] (t/bucket-of :boolean)]}
  [{:keys [name remote dir]}]
  (b/stir-in (if remote
               (command/run dir ["ls-remote" "--tags" remote] (program/after-dashes [(str "refs/tags/" name)]))
               (command/run dir ["tag" "--list"] (program/after-dashes [name])))
             (fn [lines] (boolean (seq (remove str/blank? lines))))))
