(ns fun-bucket.-base.secret.impl.reference-test
  (:require [clojure.test :refer [deftest is]]
            [fun-bucket.-base.secret.impl.reference :as reference]))

(deftest parse
  (is (= {:source :keyring :key "fun-bucket-github"} (reference/parse "keyring:fun-bucket-github")))
  (is (= {:source :git-credential :key "https://github.com/o/r"} (reference/parse "git-credential:https://github.com/o/r")))
  (is (= {:source :env :key "X"} (reference/parse {:source :env :key "X"})))
  (is (re-find #"^unknown secret source in \"vault:x\"; the sources are env, git-credential, keychain, keyring, windows"
               (:problem (reference/parse "vault:x"))))
  (is (re-find #"^no key" (:problem (reference/parse "env:")))))

(deftest text
  (is (= "env:X" (reference/text {:source :env :key "X"}))))
