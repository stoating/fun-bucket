(ns fun-bucket.git.core
  "git commands as buckets: they run the git program. Options: see docs/git.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.git.impl.changes :as changes]
            [fun-bucket.git.impl.history :as history]
            [fun-bucket.git.impl.settings :as settings]))

;;; changes (impl/changes.clj)

(defn add
  [& args]
  (changes/add (input/options "git/add" #{:paths :all :update :dir} args)))

(defn diff
  [& args]
  (changes/diff (input/options "git/diff" #{:staged :stat :name-only :name-status :paths :dir} args)))

;;; settings (impl/settings.clj)

(defn config
  [& args]
  (settings/config (input/options "git/config" #{:key :value :unset :list :global :dir} args)))

;;; history (impl/history.clj)

(defn commit
  [& args]
  (history/commit (input/options "git/commit" #{:message :all :amend :allow-empty :author :dir} args)))

(defn push
  [& args]
  (history/push (input/options "git/push"
                             #{:remote :branch :set-upstream :force-with-lease :force :tags :dry-run :dir}
                             args)))
