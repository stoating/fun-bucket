(ns fun-bucket.-base.ssh.core-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.ssh.core :as ssh])
  (:import (java.nio.file Files LinkOption)
           (java.nio.file.attribute PosixFilePermissions)))

(def a-key "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIPE4e2XbxX/9sRQEeRmY+Y7ZN2xxAKpKEBKP/n1a82Yx")

(deftest host-key
  (is (= a-key (ssh/host-key a-key)))
  (is (= a-key (ssh/host-key (str "[127.0.0.1]:2222 " a-key))))
  (is (= a-key (ssh/host-key (str a-key " root@fra1-01"))))
  (is (nil? (ssh/host-key "not a key")))
  (is (nil? (ssh/host-key nil))))

(deftest host-name
  (is (= "fra1-01" (ssh/host-name "root@fra1-01")))
  (is (= "1.2.3.4" (ssh/host-name "1.2.3.4"))))

(deftest ssh-options
  (is (= ["-o" "BatchMode=yes"] (ssh/ssh-options {:host "h"} {})))
  (is (= ["-o" "BatchMode=yes" "-p" "2222" "-i" "/k" "-o" "IdentitiesOnly=yes" "-o" "ConnectTimeout=5"]
         (ssh/ssh-options {:host "h" :port 2222 :identity "/k" :connect-timeout 5} {})))
  (testing "a key given as text wins over :identity"
    (is (= "/tmp/x/key" (nth (ssh/ssh-options {:host "h" :identity "/k"} {:key "/tmp/x/key"}) 3))))
  (testing "a pinned key: only the file fb wrote is read"
    (is (= ["-o" "BatchMode=yes"
            "-o" "StrictHostKeyChecking=yes" "-o" "UserKnownHostsFile=/tmp/x/known_hosts"
            "-o" "GlobalKnownHostsFile=/dev/null" "-o" "HostKeyAlias=fb-pinned"]
           (ssh/ssh-options {:host "h"} {:known-hosts "/tmp/x/known_hosts"})))))

(defn- permissions [path]
  (PosixFilePermissions/toString (Files/getPosixFilePermissions (.toPath (io/file path)) (make-array LinkOption 0))))

(deftest accept-new-host-key
  (testing "a throwaway known_hosts that takes the key shown"
    (let [seen (atom nil)]
      (ssh/with-options {:accept-new-host-key true}
        (fn [options] (reset! seen options) (b/grab nil)))
      (is (= ["-o" "BatchMode=yes" "-o" "StrictHostKeyChecking=accept-new"] (take 4 @seen)))
      (is (= "-o" (nth @seen 4)))
      (is (str/starts-with? (nth @seen 5) "UserKnownHostsFile="))
      (is (= ["-o" "GlobalKnownHostsFile=/dev/null"] (drop 6 @seen)))
      (is (not (.exists (io/file (subs (nth @seen 5) (count "UserKnownHostsFile="))))))))
  (testing "not with a pinned key too"
    (is (= "give :host-key (pin it) or :accept-new-host-key (trust what it shows), not both"
           (-> (ssh/with-options {:accept-new-host-key true :host-key a-key} (fn [_] (b/grab nil))) :errors first :message)))))

(deftest with-throwaway-known-hosts
  (let [seen (atom nil)
        result (ssh/with-throwaway-known-hosts (fn [path] (reset! seen [path (slurp path)]) (b/grab :ran)))]
    (is (= :ran (:value result)))
    (is (= "" (second @seen)))
    (is (not (.exists (io/file (first @seen)))))))

(deftest with-key
  (testing "no :key-source: the options as they are"
    (is (= {:key "k"} (:value (ssh/with-key {:key "k"} b/grab)))))
  (testing "a bad reference fails before f runs"
    (let [ran (atom false)
          result (ssh/with-key {:key-source "nowhere"} (fn [_] (reset! ran true) (b/grab nil)))]
      (is (b/failed? result))
      (is (not @ran)))))

(deftest with-options
  (testing "nothing to write: just the options"
    (is (= ["-o" "BatchMode=yes"] (:value (ssh/with-options {:host "h"} b/grab)))))
  (testing "the key and the pinned host are files, private, while it runs; gone after"
    (let [seen (atom nil)
          result (ssh/with-options
                   {:host "h" :key (secret/mark "PRIVATE KEY") :host-key a-key}
                   (fn [options]
                     (let [key-file (nth options 3)
                           known-hosts (subs (nth options 9) (count "UserKnownHostsFile="))]
                       (reset! seen {:key-file key-file
                                     :key (slurp key-file)
                                     :key-permissions (permissions key-file)
                                     :dir-permissions (permissions (.getParent (io/file key-file)))
                                     :known-hosts (slurp known-hosts)})
                       (b/grab :ran))))]
      (is (= :ran (:value result)))
      (is (= "PRIVATE KEY\n" (:key @seen)))
      (is (= "rw-------" (:key-permissions @seen)))
      (is (= "rwx------" (:dir-permissions @seen)))
      (is (= (str "fb-pinned " a-key "\n") (:known-hosts @seen)))
      (is (not (.exists (io/file (:key-file @seen)))))))
  (testing "they are removed when it throws too"
    (let [seen (atom nil)]
      (is (thrown? Exception
                   (ssh/with-options {:host "h" :host-key a-key}
                     (fn [options] (reset! seen (nth options 5)) (throw (ex-info "boom" {}))))))
      (is (not (.exists (io/file (subs @seen (count "UserKnownHostsFile="))))))))
  (testing "a :host-key that holds no key fails, before anything runs"
    (let [ran (atom false)
          result (ssh/with-options {:host "h" :host-key "oops"} (fn [_] (reset! ran true) (b/grab nil)))]
      (is (b/failed? result))
      (is (= "not a host key (\"ssh-ed25519 AAAA...\"): oops" (-> result :errors first :message)))
      (is (not @ran)))))
