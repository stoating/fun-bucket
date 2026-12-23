(ns types-sync-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [types-sync :as sync]))

(def base-types
  "(ns fun-bucket.-base.types.core)
   (def Dir \"A folder.\" [:maybe :string])
   (def Bucket bt/Bucket)")

(def tool-types
  "(ns fun-bucket.tool.impl.types
     (:require [fun-bucket.-base.types.core :as t]))
   (def Item [:map [:name :string]])
   (def ToolOptions
     [:map
      [:name {:description \"The name\"} :string]
      [:dir {:optional true :description \"Where\"} t/Dir]])")

(def types
  (merge (sync/types-of base-types) (sync/types-of tool-types)))

(def front-door
  "(ns fun-bucket.tool.core
  (:require [fun-bucket.-base.types.core :as t]
            [fun-bucket.tool.impl.types :as types]))

(defn find-item
  \"Finds the item.\"
  {:malli/schema [:=> [:cat (t/options types/ToolOptions)] (t/bucket-of types/Item)]}
  [& args]
  args)

(defn- helper
  {:malli/schema [:=> [:cat :any] :any]}
  [x]
  x)
")

(deftest types-of
  (testing "standard: each type by its full name, as written"
    (is (= '[:maybe :string] (get-in types ['fun-bucket.-base.types.core/Dir :form])))
    (is (= '{t fun-bucket.-base.types.core}
           (get-in types ['fun-bucket.tool.impl.types/ToolOptions :context :aliases])))))

(deftest shown
  (testing "standard: types by their names, other names in full, no :description"
    (let [context (get-in types ['fun-bucket.tool.impl.types/ToolOptions :context])
          {:keys [form uses]} (sync/shown (get-in types ['fun-bucket.tool.impl.types/ToolOptions :form]) context types)]
      (is (= '[:map [:name :string] [:dir {:optional true} Dir]] form))
      (is (= '[fun-bucket.-base.types.core/Dir] uses)))))

(deftest layout
  (testing "standard: one line when it fits, else a child a line"
    (is (= "[:map [:a :int]]" (sync/layout [:map [:a :int]] 0)))
    (let [text (apply str (repeat 60 "x"))]
      (is (= (str "[:map\n [:a " (pr-str text) "]\n [:b " (pr-str text) "]]")
             (sync/layout [:map [:a text] [:b text]] 0))))))

(deftest sync-text
  (let [synced (sync/sync-text front-door types)]
    (testing "standard: a public function's docstring gets its options, return and types"
      (is (str/includes? synced (str "  \"Finds the item.\n\n"
                                     "   Options:\n"
                                     "   - :name  The name (required)\n"
                                     "   - :dir   Where\n\n"
                                     "   Returns: a bucket of Item\n\n"
                                     "   Types:\n"
                                     "   ```clojure\n"
                                     "   ;; ToolOptions\n"
                                     "   [:map [:name :string] [:dir {:optional true} Dir]]\n\n"
                                     "   ;; Dir\n"
                                     "   [:maybe :string]\n\n"
                                     "   ;; Item\n"
                                     "   [:map [:name :string]]\n"
                                     "   ```\""))))
    (testing "standard: a private function is left alone"
      (is (str/includes? synced "(defn- helper\n  {:malli/schema")))
    (testing "standard: syncing again changes nothing, the prose is kept"
      (is (= synced (sync/sync-text synced types))))
    (testing "edge: an option without a :description fails, naming it"
      (let [bare (sync/types-of (str/replace tool-types ":description \"Where\"" ""))]
        (is (thrown-with-msg? clojure.lang.ExceptionInfo #"fun-bucket.tool.core/find-item: give each option a :description in its type: :dir"
                              (sync/sync-text front-door (merge (sync/types-of base-types) bare))))))
    (testing "edge: a public function without a docstring fails"
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"find-item: write a docstring"
                            (sync/sync-text (str/replace front-door "  \"Finds the item.\"\n" "") types))))))

(deftest this-repository
  (testing "standard: every tool's front door, _base left out"
    (let [doors (set (sync/front-doors "."))]
      (is (contains? doors "src/fun_bucket/git/core.clj"))
      (is (not-any? (fn [path] (str/includes? path "_base")) doors))))
  (testing "standard: its docstrings are in step with its types (bb types:sync)"
    (is (= {} (sync/synced-sources ".")))))
