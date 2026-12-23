(ns fun-bucket.-base.secret.impl.sources-test
  (:require [bucket :as b]
            [clojure.java.io :as io]
            [bucket.log.secret :as secret]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.secret-store :as store]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.impl.sources :as sources]
            [fun-bucket.-base.secret.impl.windows :as windows]
            [fun-bucket.helpers.test-dirs :as dirs]))

(defn- error-message [bucket]
  (-> bucket :errors first :message))

(defn- answering
  "Calls `thunk` with every command answered by `result`; [value commands]."
  [result thunk]
  (let [commands (atom [])]
    (with-redefs [sources/shell-out (fn [command options]
                                      (swap! commands conj [command options])
                                      result)]
      [(thunk) @commands])))

(deftest from-env
  (with-redefs [input/environment (fn [name] (get {"MY_TOKEN" "s3cret"} name))]
    (is (= "s3cret" (secret/reveal (:value (sources/from-env "MY_TOKEN")))))
    (is (= "<redacted>" (pr-str (:value (sources/from-env "MY_TOKEN")))))
    (is (= "OTHER is not set" (error-message (sources/from-env "OTHER"))))))

(deftest from-git-credential
  (store/with-git-credentials ["https://ann:gh-s3cret@github.com"]
    (fn []
      (testing "git's credential helper answers for the host, or a URL"
        (is (= "gh-s3cret" (secret/reveal (:value (sources/from-git-credential "github.com")))))
        (is (= "gh-s3cret" (secret/reveal (:value (sources/from-git-credential "https://github.com/o/r"))))))
      (testing "nothing stored: an error, never a prompt"
        (let [result (sources/from-git-credential "example.com")]
          (is (b/failed? result))
          (is (str/starts-with? (error-message result) "git exited with 128")))))))

(deftest never-a-password-window
  (dirs/with-dir {}
    (fn [dir]
      (let [marker (io/file dir "asked")
            askpass (io/file dir "askpass")]
        (spit askpass (str "#!/bin/sh\ntouch '" marker "'\necho nope\n"))
        (.setExecutable askpass true)
        (store/with-git-credentials [] {"SSH_ASKPASS" (str askpass) "GIT_ASKPASS" (str askpass)}
          (fn []
            (is (b/failed? (sources/from-git-credential "example.com")))
            (is (not (.exists marker)) "an askpass helper in the environment was run")))))))

(deftest from-keyring
  (let [[result [[command]]] (answering {:exit 0 :out "s3cret" :err ""}
                                        (fn [] (sources/from-keyring "fun-bucket-github")))]
    (is (= ["secret-tool" "lookup" "service" "fun-bucket-github"] command))
    (is (= "s3cret" (secret/reveal (:value result)))))
  (testing "nothing stored: secret-tool exits 1 and prints nothing"
    (is (= "no keyring entry with service x"
           (error-message (first (answering {:exit 1 :out "" :err ""} (fn [] (sources/from-keyring "x")))))))))

(deftest from-keychain
  (let [[result [[command]]] (answering {:exit 0 :out "s3cret\n" :err ""}
                                        (fn [] (sources/from-keychain "fun-bucket-github")))]
    (is (= ["security" "find-generic-password" "-s" "fun-bucket-github" "-w"] command))
    (is (= "s3cret" (secret/reveal (:value result))))))

(deftest from-windows
  (let [[result [[command options]]] (answering {:exit 0 :out "s3cret" :err ""}
                                                (fn [] (sources/from-windows "fun-bucket-github")))]
    (is (= ["powershell.exe" "-NoProfile" "-NonInteractive" "-Command" "-"] command))
    (is (= windows/script (:in options)))
    (is (= "fun-bucket-github" (get-in options [:env "FUN_BUCKET_CREDENTIAL"])))
    (is (= "s3cret" (secret/reveal (:value result))))))

(deftest read-secret
  (testing "a missing program"
    (is (re-find #"no-such-store could not be run \(is it installed and on PATH\?\)"
                 (:failure (@#'sources/read-secret ["no-such-store"] {} identity)))))
  (testing "an empty entry"
    (is (= "secret-tool found the entry, but it is empty"
           (:failure (with-redefs [sources/shell-out (constantly {:exit 0 :out "\n" :err ""})]
                       (@#'sources/read-secret ["secret-tool"] {} str/trim-newline)))))))

(deftest password-line
  (is (= "x=y" (@#'sources/password-line "protocol=https\nhost=h\nusername=u\npassword=x=y\n")))
  (is (nil? (@#'sources/password-line "protocol=https\n"))))

(deftest credential-request
  (is (= "protocol=https\nhost=github.com\n\n" (@#'sources/credential-request "github.com")))
  (is (= "url=https://h/o/r\n\n" (@#'sources/credential-request "https://h/o/r"))))

(deftest untraced
  (doseq [a-var [#'sources/shell-out #'sources/read-secret #'sources/password-line]]
    (is (false? (:trace (meta a-var))) (str a-var))))
