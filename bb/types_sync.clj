(ns types-sync
  "Keeps the end of each tool front door's docstring in step with its type. A
   front door's {:malli/schema [:=> [:cat (t/options Options)] ret]} and the
   option types it names (each key carrying a :description) are the one
   source; from them, every public function of src/fun_bucket/<tool>/core.clj
   gets, from an Options: line on, its options (described, the required ones
   marked), what it returns, and every type those use, all the way down.
   bb types:sync writes them; bb types:check fails when one is stale."
  (:require [babashka.fs :as fs]
            [clojure.string :as str]
            [rewrite-clj.parser :as p]
            [rewrite-clj.zip :as z]))

(def marker
  "The line a front door's generated docstring part starts with: everything after it is rewritten."
  "Options:")

(def width
  "How wide a type is printed before it is broken over lines."
  100)

(defn- parse [text]
  (z/of-string text {:track-position? true}))

(defn- top-forms [text]
  (->> (parse text) (iterate z/right) (take-while some?)))

(defn- require-aliases
  "{alias namespace} of a (:require ...) clause."
  [clause]
  (->> (rest clause)
       (filter vector?)
       (keep (fn [[lib & more]]
               (let [{:keys [as]} (apply hash-map more)]
                 (when as [as lib]))))
       (into {})))

(defn namespace-of
  "{:ns name :aliases {alias namespace}} from the text of a namespace's file."
  [text]
  (let [ns-form (z/sexpr (first (top-forms text)))]
    {:ns (second ns-form)
     :aliases (->> ns-form
                   (filter seq?)
                   (filter (fn [clause] (= :require (first clause))))
                   (map require-aliases)
                   (apply merge {}))}))

(defn- type-name? [sym]
  (and (symbol? sym) (Character/isUpperCase (char (first (name sym))))))

(defn types-of
  "{qualified-name {:form schema :context namespace-of}} for each type
   (def Name \"doc\"? schema) of the text of a types namespace."
  [text]
  (let [context (namespace-of text)]
    (->> (top-forms text)
         (map z/sexpr)
         (filter (fn [form] (and (seq? form) (= 'def (first form)) (type-name? (second form)))))
         (map (fn [form] [(symbol (str (:ns context)) (name (second form)))
                          {:form (last form) :context context}]))
         (into {}))))

(defn qualify
  "`sym` as written in `context`: through its alias, else in that namespace when a type of `types` is there."
  [sym {:keys [ns aliases]} types]
  (cond
    (namespace sym) (symbol (str (get aliases (symbol (namespace sym)) (namespace sym))) (name sym))
    (contains? types (symbol (str ns) (name sym))) (symbol (str ns) (name sym))
    :else sym))

(defn shown
  "`form` (a schema as written in `context`) as a docstring shows it: a
   type of `types` by its name, other names in full, no :description; and
   the types it names."
  [form context types]
  (cond
    (symbol? form) (let [full (qualify form context types)]
                     (if (contains? types full)
                       {:form (symbol (name full)) :uses [full]}
                       {:form full :uses []}))
    (map? form) {:form (dissoc form :description) :uses []}
    (or (vector? form) (seq? form))
    (let [parts (map (fn [part] (shown part context types)) form)
          kept (remove (fn [part] (= {} (:form part))) parts)
          children (map :form kept)]
      {:form (if (vector? form) (vec children) (apply list children))
       :uses (vec (distinct (mapcat :uses kept)))})
    :else {:form form :uses []}))

(defn layout
  "`form` printed: on one line when it fits in `width` from column `indent`, else a vector's children a line each."
  [form indent]
  (let [one-line (pr-str form)]
    (if (or (<= (+ indent (count one-line)) width) (not (vector? form)) (< (count form) 2))
      one-line
      (let [pad (apply str "\n" (repeat (inc indent) " "))]
        (str "[" (layout (first form) (inc indent))
             (apply str (map (fn [child] (str pad (layout child (inc indent)))) (rest form)))
             "]")))))

(defn where
  "Every type the qualified names `start` use, all the way down, breadth first, each once."
  [start types]
  (loop [queue (vec start)
         seen #{}
         found []]
    (if (empty? queue)
      found
      (let [[sym & more] queue]
        (if (contains? seen sym)
          (recur (vec more) seen found)
          (let [{:keys [form context]} (get types sym)]
            (recur (into (vec more) (:uses (shown form context types)))
                   (conj seen sym)
                   (conj found sym))))))))

(defn- options-call? [form context types]
  (and (seq? form) (= 'fun-bucket.-base.types.core/options (qualify (first form) context types))))

(defn- bucket-of-call? [form context types]
  (and (seq? form) (= 'fun-bucket.-base.types.core/bucket-of (qualify (first form) context types))))

(defn options-type
  "{:name qualified-or-nil :form schema :context} of the options map a front door's schema takes."
  [schema context types]
  (let [options (-> schema second last)]
    (when (options-call? options context types)
      (let [arg (second options)]
        (if (symbol? arg)
          (let [full (qualify arg context types)]
            (assoc (get types full) :name full))
          {:name nil :form arg :context context})))))

(defn- entries [map-form]
  (->> (rest map-form)
       (filter vector?)
       (map (fn [[k & more]]
              (let [properties (if (map? (first more)) (first more) {})]
                {:key k
                 :required (not (:optional properties))
                 :description (:description properties)})))))

(defn- wrap-words
  "`text` broken into lines of at most `size` characters, between words."
  [text size]
  (reduce (fn [lines word]
            (let [line (peek lines)]
              (if (and (seq line) (> (+ (count line) 1 (count word)) size))
                (conj lines word)
                (conj (pop lines) (if (seq line) (str line " " word) word)))))
          [""]
          (str/split text #" ")))

(defn options-lines
  "A line per option: its key, its description, (required) when it is."
  [fn-name options]
  (let [all (entries (:form options))
        key-width (apply max 0 (map (comp count str :key) all))]
    (when-let [undescribed (seq (remove :description all))]
      (throw (ex-info (str fn-name ": give each option a :description in its type: "
                           (str/join ", " (map :key undescribed)))
                      {})))
    (if (empty? all)
      ["none"]
      (mapcat (fn [{:keys [key required description]}]
                (let [label (str "- " (format (str "%-" key-width "s") key) "  ")
                      text (str description (when required " (required)"))
                      [first-line & more] (wrap-words text (- 110 (count label)))]
                  (cons (str label first-line)
                        (map (fn [line] (str (apply str (repeat (count label) " ")) line)) more))))
              all))))

(defn returns-line
  [ret context types]
  (cond
    (bucket-of-call? ret context types) (str "a bucket of " (layout (:form (shown (second ret) context types)) 0))
    (= 'fun-bucket.-base.types.core/Bucket (qualify ret context types)) "a bucket"
    :else (layout (:form (shown ret context types)) 0)))

(defn- type-section [title form context types]
  (str ";; " title "\n" (layout (:form (shown form context types)) 0)))

(defn generated
  "The generated part of front door `fn-name`'s docstring, from its `schema` (as written in `context`)."
  [fn-name arglist schema context types]
  (let [options (options-type schema context types)
        positional (->> schema second rest butlast)
        ret (last schema)
        arg-names (take-while (fn [arg] (not= '& arg)) arglist)
        plain-bucket? (= 'fun-bucket.-base.types.core/Bucket (and (symbol? ret) (qualify ret context types)))
        top-uses (concat (:uses (when options (shown (:form options) (:context options) types)))
                         (mapcat (fn [arg] (:uses (shown arg context types))) positional)
                         (when-not plain-bucket? (:uses (shown ret context types))))
        named (where top-uses types)
        names (map name named)
        clash (->> (frequencies (cond-> names (:name options) (conj (name (:name options)))))
                   (filter (fn [[_ n]] (> n 1)))
                   (map key))
        options-shown (when (and options (seq (entries (:form options))))
                        [(type-section (if (:name options) (name (:name options)) "options")
                                       (:form options) (:context options) types)])
        sections (concat options-shown
                         (map (fn [sym] (let [{:keys [form context]} (get types sym)]
                                          (type-section (name sym) form context types)))
                              (remove #{(:name options)} named)))]
    (when (nil? options)
      (throw (ex-info (str fn-name ": its schema takes no (t/options ...)") {})))
    (when (seq clash)
      (throw (ex-info (str fn-name ": two types named " (str/join ", " clash) ": rename one") {})))
    (str/join "\n"
              (concat (when (seq positional)
                        (concat ["Arguments:"]
                                (map (fn [arg-name arg]
                                       (str "- " (format (str "%-" (apply max (map (comp count str) arg-names)) "s")
                                                         arg-name)
                                            "  " (layout (:form (shown arg context types)) 0)))
                                     arg-names positional)
                                [""]))
                      [marker]
                      (options-lines fn-name options)
                      ["" (str "Returns: " (returns-line ret context types))]
                      (when (seq sections)
                        (concat ["" "Types:" "```clojure"]
                                [(str/join "\n\n" sections)]
                                ["```"]))))))

(defn- escape [text]
  (-> text (str/replace "\\" "\\\\") (str/replace "\"" "\\\"")))

(defn- indent [text]
  (->> (str/split-lines text)
       (map (fn [line] (if (str/blank? line) "" (str "   " line))))
       (str/join "\n")))

(def ^:private generated-start
  "Where a docstring's generated part starts: an Arguments: or Options: line."
  #"\n[ \t]*(?:Arguments|Options):\n")

(defn docstring-source
  "The source of a docstring (with its quotes) whose source so far is `old`: its prose, then `part`."
  [old part]
  (let [inner (subs old 1 (dec (count old)))
        prose (-> (str/split inner generated-start 2) first str/trimr)]
    (str "\"" prose "\n\n" (-> part escape indent) "\"")))

(defn- public-defn
  "{:name :doc-loc :schema :arglist} of a public (defn name \"doc\" {:malli/schema ...} [args] ...), else nil."
  [form]
  (let [parts (->> (some-> form z/down) (iterate z/right) (take-while some?))
        [head name-loc doc-loc] parts]
    (when (and (= :list (z/tag form)) (= 'defn (some-> head z/sexpr)))
      (let [sexprs (map z/sexpr parts)
            attr (first (filter map? sexprs))
            arglist (first (filter vector? sexprs))]
        (when-not (string? (some-> doc-loc z/sexpr))
          (throw (ex-info (str (z/sexpr name-loc) ": write a docstring, a line saying what it does") {})))
        {:name (z/sexpr name-loc) :doc-loc doc-loc :schema (:malli/schema attr) :arglist arglist}))))

(defn sync-text
  "The source `text` of a front door with each public function's docstring regenerated over `types`."
  [text types]
  (let [context (namespace-of text)]
    (loop [form (parse text)]
      (let [form (if-let [{:keys [name doc-loc schema arglist]} (public-defn form)]
                   (let [fn-name (str (:ns context) "/" name)
                         part (generated fn-name arglist schema context types)]
                     (z/up (z/replace doc-loc (p/parse-string (docstring-source (z/string doc-loc) part)))))
                   form)]
        (if-let [next-form (z/right form)]
          (recur next-form)
          (z/root-string form))))))

(defn type-files [root]
  (->> (concat [(fs/path root "src/fun_bucket/_base/types/core.clj")]
               (fs/glob (fs/path root "src/fun_bucket") "*/impl/types.clj"))
       (map str)
       sort))

(defn front-doors
  "The tools' front doors: src/fun_bucket/<tool>/core.clj, _base left out."
  [root]
  (->> (fs/glob (fs/path root "src/fun_bucket") "*/core.clj")
       (map str)
       (remove (fn [path] (str/includes? path "/_base/")))
       sort))

(defn all-types [root]
  (->> (type-files root)
       (map (comp types-of slurp))
       (apply merge)))

(defn synced-sources
  "{path new-text} of each front door under `root` whose docstrings are stale."
  [root]
  (let [types (all-types root)]
    (->> (front-doors root)
         (keep (fn [path]
                 (let [text (slurp path)
                       synced (sync-text text types)]
                   (when (not= text synced) [path synced]))))
         (into {}))))

(defn -main
  "Write what is stale; with --check, only say what is and exit 1."
  [& args]
  (let [check? (= ["--check"] args)
        stale (synced-sources ".")]
    (doseq [[path text] stale]
      (if check?
        (println "stale:" path)
        (do (spit path text)
            (println "wrote" path))))
    (when (and check? (seq stale))
      (println "run bb types:sync to update them")
      (System/exit 1))))
