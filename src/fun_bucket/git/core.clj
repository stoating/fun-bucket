(ns fun-bucket.git.core
  "git commands as buckets: they run the git program. The command line: docs/git.md."
  (:require [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.git.impl.changes :as changes]
            [fun-bucket.git.impl.history :as history]
            [fun-bucket.git.impl.settings :as settings]
            [fun-bucket.git.impl.state :as state]
            [fun-bucket.git.impl.types :as types]))

(defn add
  "Stages changes: git add; what git said.

   Options:
   - :paths   Paths to stage
   - :all     Every change, deletions included
   - :update  Only files git already tracks
   - :dir     The repository's directory (default: the current one)

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; AddOptions
   [:map
    [:paths {:optional true} [:maybe Paths]]
    [:all {:optional true} Flag]
    [:update {:optional true} Flag]
    [:dir {:optional true} Dir]]

   ;; Paths
   [:sequential :string]

   ;; Flag
   [:maybe :boolean]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/AddOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (changes/add (input/options "git/add" #{:paths :all :update :dir} args)))

(defn diff
  "The changes: git diff, a line each.

   Options:
   - :staged       The staged changes
   - :stat         A summary per file
   - :name-only    Only the names of changed files
   - :name-status  The names and how each changed
   - :paths        Paths to limit it to
   - :dir          The repository's directory (default: the current one)

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; DiffOptions
   [:map
    [:staged {:optional true} Flag]
    [:stat {:optional true} Flag]
    [:name-only {:optional true} Flag]
    [:name-status {:optional true} Flag]
    [:paths {:optional true} [:maybe Paths]]
    [:dir {:optional true} Dir]]

   ;; Flag
   [:maybe :boolean]

   ;; Paths
   [:sequential :string]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DiffOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (changes/diff (input/options "git/diff" #{:staged :stat :name-only :name-status :paths :dir} args)))

(defn config
  "Reads or writes a setting: git config; the value, every setting with :list, or what git said.

   Options:
   - :key     The setting, e.g. user.name
   - :value   Its new value
   - :unset   Remove the setting
   - :list    Every setting
   - :global  Your own settings, not the repository's
   - :dir     The repository's directory (default: the current one)

   Returns: a bucket of Setting

   Types:
   ```clojure
   ;; ConfigOptions
   [:map
    [:key {:optional true} :string]
    [:value {:optional true} [:maybe :string]]
    [:unset {:optional true} Flag]
    [:list {:optional true} Flag]
    [:global {:optional true} Flag]
    [:dir {:optional true} Dir]]

   ;; Flag
   [:maybe :boolean]

   ;; Dir
   [:maybe :string]

   ;; Setting
   [:or :string [:map-of :string :string] Lines]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/ConfigOptions)] (t/bucket-of types/Setting)]}
  [& args]
  (settings/config (input/options "git/config" #{:key :value :unset :list :global :dir} args)))

(defn commit
  "Records the staged changes: git commit; what git said.

   Options:
   - :message      The message, or its paragraphs
   - :all          Stage every change to tracked files first
   - :amend        Replace the last commit
   - :allow-empty  Commit even without changes
   - :author       \"Name <email>\"
   - :committer    Commit as them, the repository's config unchanged
   - :dir          The repository's directory (default: the current one)

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; CommitOptions
   [:map
    [:message {:optional true} [:maybe Message]]
    [:all {:optional true} Flag]
    [:amend {:optional true} Flag]
    [:allow-empty {:optional true} Flag]
    [:author {:optional true} [:maybe :string]]
    [:committer {:optional true} [:maybe Committer]]
    [:dir {:optional true} Dir]]

   ;; Message
   [:or :string [:sequential [:maybe :string]]]

   ;; Flag
   [:maybe :boolean]

   ;; Committer
   [:or :string [:map [:name :string] [:email :string]]]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/CommitOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (history/commit (input/options "git/commit" #{:message :all :amend :allow-empty :author :committer :dir} args)))

(defn tag
  "Tags the current commit; with :message, an annotated tag.

   Options:
   - :name       The tag, e.g. v1.2.0 (required)
   - :message    Make it an annotated tag with this message
   - :committer  Tag as them, the repository's config unchanged
   - :dir        The repository's directory (default: the current one)

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; TagOptions
   [:map
    [:name :string]
    [:message {:optional true} [:maybe :string]]
    [:committer {:optional true} [:maybe Committer]]
    [:dir {:optional true} Dir]]

   ;; Committer
   [:or :string [:map [:name :string] [:email :string]]]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/TagOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (history/tag (input/options "git/tag" #{:name :message :committer :dir} args)))

(defn head
  "The current commit's full sha.

   Options:
   - :dir  The repository's directory, or one inside it (default: the current one)

   Returns: a bucket of :string

   Types:
   ```clojure
   ;; DirOptions
   [:map [:dir {:optional true} Dir]]

   ;; Dir
   [:maybe :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DirOptions)] (t/bucket-of :string)]}
  [& args]
  (state/head (input/options "git/head" #{:dir} args)))

(defn branch
  "The current branch's name (HEAD when detached).

   Options:
   - :dir  The repository's directory, or one inside it (default: the current one)

   Returns: a bucket of :string

   Types:
   ```clojure
   ;; DirOptions
   [:map [:dir {:optional true} Dir]]

   ;; Dir
   [:maybe :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DirOptions)] (t/bucket-of :string)]}
  [& args]
  (state/branch (input/options "git/branch" #{:dir} args)))

(defn root
  "The repository's top folder.

   Options:
   - :dir  The repository's directory, or one inside it (default: the current one)

   Returns: a bucket of :string

   Types:
   ```clojure
   ;; DirOptions
   [:map [:dir {:optional true} Dir]]

   ;; Dir
   [:maybe :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/DirOptions)] (t/bucket-of :string)]}
  [& args]
  (state/root (input/options "git/root" #{:dir} args)))

(defn status
  "The local changes, git's porcelain lines; none when clean.

   Options:
   - :untracked-files  Whether to list untracked files: no, normal or all
   - :dir              The repository's directory (default: the current one)

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; StatusOptions
   [:map
    [:untracked-files {:optional true} [:maybe [:enum \"no\" \"normal\" \"all\"]]]
    [:dir {:optional true} Dir]]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/StatusOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (state/status (input/options "git/status" #{:untracked-files :dir} args)))

(defn tag-exists
  "Whether the tag exists here, or with :remote, there.

   Options:
   - :name    The tag, e.g. v1.2.0 (required)
   - :remote  Ask this remote instead, e.g. origin
   - :dir     The repository's directory (default: the current one)

   Returns: a bucket of :boolean

   Types:
   ```clojure
   ;; TagExistsOptions
   [:map [:name :string] [:remote {:optional true} [:maybe :string]] [:dir {:optional true} Dir]]

   ;; Dir
   [:maybe :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/TagExistsOptions)] (t/bucket-of :boolean)]}
  [& args]
  (state/tag-exists (input/options "git/tag-exists" #{:name :remote :dir} args)))

(defn push
  "Sends commits to a remote: git push; what git said.

   Options:
   - :remote            The remote, e.g. origin
   - :branch            The branch or refspec
   - :set-upstream      Remember the remote branch
   - :force-with-lease  Overwrite, unless someone else pushed
   - :force             Overwrite the remote branch
   - :tags              Push tags too
   - :dry-run           Only show what would be pushed
   - :dir               The repository's directory (default: the current one)

   Returns: a bucket of Lines

   Types:
   ```clojure
   ;; PushOptions
   [:map
    [:remote {:optional true} [:maybe :string]]
    [:branch {:optional true} [:maybe :string]]
    [:set-upstream {:optional true} Flag]
    [:force-with-lease {:optional true} Flag]
    [:force {:optional true} Flag]
    [:tags {:optional true} Flag]
    [:dry-run {:optional true} Flag]
    [:dir {:optional true} Dir]]

   ;; Flag
   [:maybe :boolean]

   ;; Dir
   [:maybe :string]

   ;; Lines
   [:sequential :string]
   ```"
  {:malli/schema [:=> [:cat (t/options types/PushOptions)] (t/bucket-of t/Lines)]}
  [& args]
  (history/push (input/options "git/push"
                             #{:remote :branch :set-upstream :force-with-lease :force :tags :dry-run :dir}
                             args)))
