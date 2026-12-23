(ns fun-bucket.cli.impl.needs
  "A command's :needs: environment variables, programs and libraries."
  (:require [babashka.deps :as deps]
            [babashka.fs :as fs]
            [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log :as log]
            [clojure.string :as str]))

(defn environment
  "Tests replace it."
  [name]
  (System/getenv name))

(defn- missing-env-errors [names]
  (->> names
       (remove environment)
       (map (fn [name] (str name " is not set")))))

(defn- missing-program-errors [names]
  (->> names
       (remove fs/which)
       (map (fn [name] (str name " is not installed (not found on PATH)")))))

(defn- add-libraries
  [deps]
  (if (empty? deps)
    (b/grab nil)
    (let [[_ failure] (type/attempt (fn [] (deps/add-deps {:deps deps})))]
      (if failure
        (b/fail (b/grab nil) (str "could not add the libraries " (str/join ", " (keys deps)) ": " (ex-message failure)))
        (log/debug (b/grab nil) (str "added " (str/join ", " (keys deps))))))))

(defn check-needs
  "Fails when an env var or program is missing; otherwise adds the libraries."
  [needs]
  (let [missing (concat (missing-env-errors (:env needs))
                        (missing-program-errors (:programs needs)))]
    (if (seq missing)
      (apply b/fail (b/grab nil) missing)
      (add-libraries (:deps needs)))))
