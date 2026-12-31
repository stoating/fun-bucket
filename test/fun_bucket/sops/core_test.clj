(ns fun-bucket.sops.core-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.sops.core :as sops]
            [fun-bucket.ssh.core :as ssh]
            [schema-check :refer [misusing]]))

(defn- message [result] (-> result :errors first :message))

(defn- sh! [dir env & args]
  (let [{:keys [exit out err]} (apply shell/sh (concat args [:dir dir :env (merge (into {} (System/getenv)) env)]))]
    (when-not (zero? exit) (throw (ex-info (str (first args) " failed: " err) {:args args})))
    out))

(defn- age-key! [dir]
  (.mkdirs (java.io.File. dir))
  (sh! dir {} "age-keygen" "-o" "keys.txt")
  (second (re-find #"(?m)^# public key: (age1\w+)" (slurp (str dir "/keys.txt")))))

(defn- sops-yaml [& recipients]
  (str "creation_rules:\n  - path_regex: ^secrets/.*\\.yaml$\n    age: >-\n      " (str/join "," recipients) "\n"))

(deftest recipient
  (dirs/with-dir {}
    (fn [dir]
      (let [{:keys [public host-key]} (:value (ssh/keygen :path (str dir "/host")))
            from-file (sops/recipient :public-key-file public)
            from-text (sops/recipient :public-key host-key)]
        (is (re-matches #"age1[a-z0-9]+" (:value from-file)) (message from-file))
        (is (= (:value from-file) (:value from-text)))
        (is (= "sops/recipient needs :public-key or :public-key-file" (message (misusing (fn [] (sops/recipient))))))))))

(deftest updatekeys
  (dirs/with-dir {"secrets/host.yaml" "token: s3cr3t-value\n"}
    (fn [dir]
      (let [mine (age-key! dir)
            env {"SOPS_AGE_KEY_FILE" (str dir "/keys.txt")}]
        (spit (str dir "/.sops.yaml") (sops-yaml mine))
        (sh! dir env "sops" "-e" "-i" "secrets/host.yaml")
        (let [host (:value (sops/recipient :public-key (:host-key (:value (ssh/keygen :path (str dir "/hostkey"))))))]
          (testing "a new recipient in .sops.yaml: the file is re-encrypted for it too"
            (is (not (str/includes? (slurp (str dir "/secrets/host.yaml")) host)))
            (spit (str dir "/.sops.yaml") (sops-yaml mine host))
            (let [result (sops/updatekeys :files ["secrets/host.yaml"] :dir dir :age-key-file (str dir "/keys.txt"))]
              (is (not (b/failed? result)) (message result))
              (is (str/includes? (slurp (str dir "/secrets/host.yaml")) host))
              (is (some (fn [entry] (str/includes? (:value entry) "Syncing keys")) (:logs result)))
              (is (= "token: s3cr3t-value\n" (sh! dir env "sops" "-d" "secrets/host.yaml")))))
          (testing "the age key given itself, marked: it works and shows nowhere"
            (let [key-text (str/trim (last (str/split-lines (slurp (str dir "/keys.txt")))))
                  result (sops/updatekeys :files ["secrets/host.yaml"] :dir dir :age-key (secret/mark key-text))]
              (is (not (b/failed? result)) (message result))
              (is (not (str/includes? (pr-str result) key-text)))))
          (testing "without the key it can't decrypt: sops's own reason"
            (spit (str dir "/.sops.yaml") (sops-yaml mine host (age-key! (str dir "/other"))))
            (let [result (sops/updatekeys :files ["secrets/host.yaml"] :dir dir :age-key-file (str dir "/none.txt"))]
              (is (b/failed? result))
              (is (str/starts-with? (message result) "sops updatekeys exited with ")))))))))
