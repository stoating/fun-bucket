(ns fun-bucket.helpers.secret-store
  "A throwaway git credential store, so tests never touch real credentials."
  (:require [clojure.java.io :as io]
            [fun-bucket.-base.secret.impl.sources :as sources]
            [fun-bucket.helpers.test-dirs :as dirs]))

(defn with-git-credentials
  "Calls `thunk` with git's credential helper reading `stored` (lines like
   https://user:token@github.com) from a temporary store. `extra-env` goes
   under what fb sets itself, as the user's own environment does."
  ([stored thunk]
   (with-git-credentials stored {} thunk))
  ([stored extra-env thunk]
  (dirs/with-dir {}
    (fn [dir]
      (let [store (str (io/file dir "credentials"))
            config (str (io/file dir "gitconfig"))
            real-shell-out sources/shell-out]
        (spit store (apply str (map (fn [line] (str line "\n")) stored)))
        (spit config (str "[credential]\n\thelper = store --file=" store "\n"))
        (with-redefs [sources/shell-out (fn [command options]
                                          (let [test-env (merge extra-env {"GIT_CONFIG_GLOBAL" config
                                                                           "GIT_CONFIG_NOSYSTEM" "1"
                                                                           "HOME" dir})]
                                            (real-shell-out command (update options :env (partial merge test-env)))))]
          (thunk)))))))
