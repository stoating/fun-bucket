(ns fun-bucket.git.impl.history
  "git commit, git tag and git push."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.git.impl.command :as command]
            [fun-bucket.git.impl.types :as types]))

(defn message-args
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe types/Message]] [:sequential :string]]}
  [message]
  (->> (if (sequential? message) message [message])
       (remove nil?)
       (mapcat (fn [paragraph] ["-m" paragraph]))))

(defn identity-of
  "A committer, {:name :email} or \"Name <email>\", as {:name :email}; nil when it is neither."
  {:trace :detail
   :malli/schema [:=> [:cat :any] [:maybe types/Identity]]}
  [committer]
  (if (map? committer)
    (when (and (string? (:name committer)) (string? (:email committer)))
      (select-keys committer [:name :email]))
    (when-let [[_ name email] (and (string? committer) (re-matches #"\s*(.+?)\s*<([^<>]+)>\s*" committer))]
      {:name name :email email})))

(defn committer-args
  "git's -c settings that make `committer` the commit's author and committer, without changing the repository's config."
  {:trace :detail
   :malli/schema [:=> [:cat [:maybe types/Committer]] [:maybe [:vector :string]]]}
  [committer]
  (when-let [{:keys [name email]} (identity-of committer)]
    ["-c" (str "user.name=" name) "-c" (str "user.email=" email)]))

(defn committer-problem
  "Why `committer` can't be used by git `command`; nil when it can (or is not given)."
  {:trace :detail
   :malli/schema [:=> [:cat :string :any] [:maybe :string]]}
  [command committer]
  (when (and committer (nil? (identity-of committer)))
    (str "git " command ": :committer must be \"Name <email>\" or {:name :email}, got " (pr-str committer))))

(defn commit
  {:malli/schema [:=> [:cat types/CommitOptions] (t/bucket-of t/Lines)]}
  [{:keys [message all amend allow-empty author committer dir]}]
  (if-let [problem (committer-problem "commit" committer)]
    (b/fail (b/grab nil) problem)
    (command/run dir
                 (committer-args committer)
                 ["commit"]
                 (message-args message)
                 (program/flag all "--all")
                 (program/flag amend "--amend")
                 (program/flag allow-empty "--allow-empty")
                 (program/option "--author" author))))

(defn tag
  {:malli/schema [:=> [:cat types/TagOptions] (t/bucket-of t/Lines)]}
  [{:keys [name message committer dir]}]
  (cond
    (str/blank? name) (b/fail (b/grab nil) "git tag: give the tag's :name")
    (committer-problem "tag" committer) (b/fail (b/grab nil) (committer-problem "tag" committer))
    :else
    (command/run dir
                 (committer-args committer)
                 ["tag"]
                 (when message ["-a" "-m" message])
                 (program/after-dashes [name]))))

(defn push
  {:malli/schema [:=> [:cat types/PushOptions] (t/bucket-of t/Lines)]}
  [{:keys [remote branch set-upstream force-with-lease force tags dry-run dir]}]
  (command/run dir
               ["push"]
               (program/flag set-upstream "--set-upstream")
               (program/flag force-with-lease "--force-with-lease")
               (program/flag force "--force")
               (program/flag tags "--tags")
               (program/flag dry-run "--dry-run")
               (when remote [remote])
               (when (and remote branch) [branch])))
