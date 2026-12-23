(ns fun-bucket.git.core
  "git commands as buckets: they run the git program. Options: see docs/git.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.git.impl.changes :as changes]
            [fun-bucket.git.impl.history :as history]
            [fun-bucket.git.impl.settings :as settings]
            [fun-bucket.git.impl.state :as state]
            [fun-bucket.git.impl.types :as types]))

(defn add
  {:malli/schema [:=> [:cat (t/options types/AddOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (changes/add (input/options "git/add" #{:paths :all :update :dir} args)))

(defn diff
  {:malli/schema [:=> [:cat (t/options types/DiffOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (changes/diff (input/options "git/diff" #{:staged :stat :name-only :name-status :paths :dir} args)))

(defn config
  {:malli/schema [:=> [:cat (t/options types/ConfigOptions)] (t/bucket-of types/Setting)]}
  [& args]
  (settings/config (input/options "git/config" #{:key :value :unset :list :global :dir} args)))

(defn commit
  {:malli/schema [:=> [:cat (t/options types/CommitOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (history/commit (input/options "git/commit" #{:message :all :amend :allow-empty :author :committer :dir} args)))

(defn tag
  "Tags the current commit; with :message, an annotated tag."
  {:malli/schema [:=> [:cat (t/options types/TagOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (history/tag (input/options "git/tag" #{:name :message :dir} args)))

(defn head
  "The current commit's full sha."
  {:malli/schema [:=> [:cat (t/options types/Dir)] (t/bucket-of :string)]}
  [& args]
  (state/head (input/options "git/head" #{:dir} args)))

(defn branch
  "The current branch's name (HEAD when detached)."
  {:malli/schema [:=> [:cat (t/options types/Dir)] (t/bucket-of :string)]}
  [& args]
  (state/branch (input/options "git/branch" #{:dir} args)))

(defn root
  "The repository's top folder."
  {:malli/schema [:=> [:cat (t/options types/Dir)] (t/bucket-of :string)]}
  [& args]
  (state/root (input/options "git/root" #{:dir} args)))

(defn status
  "The local changes, git's porcelain lines; none when clean."
  {:malli/schema [:=> [:cat (t/options types/StatusOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (state/status (input/options "git/status" #{:untracked-files :dir} args)))

(defn tag-exists
  "Whether the tag exists here, or with :remote, there."
  {:malli/schema [:=> [:cat (t/options types/TagExistsOptions)] (t/bucket-of :boolean)]}
  [& args]
  (state/tag-exists (input/options "git/tag-exists" #{:name :remote :dir} args)))

(defn push
  {:malli/schema [:=> [:cat (t/options types/PushOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (history/push (input/options "git/push"
                             #{:remote :branch :set-upstream :force-with-lease :force :tags :dry-run :dir}
                             args)))
