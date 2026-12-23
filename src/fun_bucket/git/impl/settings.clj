(ns fun-bucket.git.impl.settings
  "git config."
  (:require [bucket :as b]
            [clojure.string :as str]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.git.impl.command :as command]
            [fun-bucket.git.impl.types :as types]))

(defn settings-map
  "`git config --list` lines as a map; the last value of a key wins, as in git."
  {:malli/schema [:=> [:cat t/Lines] [:map-of :string :string]]}
  [lines]
  (->> lines
       (map (fn [line] (str/split line #"=" 2)))
       (into (sorted-map))))

(defn unset-exit?
  "`git config --get` exits 1 when the key is not set."
  {:trace :detail
   :malli/schema [:=> [:cat t/ErrorEntry] :boolean]}
  [error-entry]
  (= 1 (:exit error-entry)))

(defn- get-setting
  {:malli/schema [:=> [:cat t/Dir [:maybe [:vector :string]] :string] (t/bucket-of :string)]}
  [dir scope key]
  (-> (command/run dir ["config"] scope ["--get" key])
      (b/stir-in first)
      (b/recover (fn [_] (b/fail (b/grab nil) (str "git config: " key " is not set")))
                 :recover-if unset-exit?)))

(defn config
  {:malli/schema [:=> [:cat types/ConfigOptions] (t/bucket-of types/Setting)]}
  [{:keys [key value unset global dir] list? :list}]
  (let [scope (program/flag global "--global")]
    (cond
      list?         (b/stir-in (command/run dir ["config"] scope ["--list"]) settings-map)
      (nil? key)    (b/fail (b/grab nil) "git config: give a :key, or :list true")
      unset         (command/run dir ["config"] scope ["--unset" key])
      (some? value) (command/run dir ["config"] scope [key value])
      :else         (get-setting dir scope key))))
