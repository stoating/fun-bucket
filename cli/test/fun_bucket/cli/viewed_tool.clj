(ns fun-bucket.cli.viewed-tool
  "A tool for the CLI's tests of {:bucket/show-return view} metadata."
  (:require [bucket :as b]
            [clojure.string :as str]))

(defn words
  {:bucket/show-return (fn [found] (mapv str/upper-case found))}
  [text]
  (b/grab (str/split text #" ")))

(defn letters
  {:bucket/show-return (fn [_] (throw (ex-info "no view" {})))}
  [text]
  (b/grab (count text)))

(defn count-words
  [& {:keys [text]}]
  (-> (words text)
      (b/stir-in count)
      (b/pass (fn [_] (letters text)))))
