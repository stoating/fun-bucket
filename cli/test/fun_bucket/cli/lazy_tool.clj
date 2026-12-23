(ns fun-bucket.cli.lazy-tool
  "A tool for the CLI's tests: they check it is loaded only when its
   command runs and its needs are met."
  (:require [bucket :as b]))

(defn shout
  "A bucket of `word` in capitals."
  [& {:keys [word]}]
  (b/grab (.toUpperCase (str word))))
