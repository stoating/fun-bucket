(ns fun-bucket.ssh.impl.connection-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.ssh.impl.connection :as connection])
  (:import (java.nio.file Files LinkOption)
           (java.nio.file.attribute PosixFilePermissions)))

(def a-key "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIPE4e2XbxX/9sRQEeRmY+Y7ZN2xxAKpKEBKP/n1a82Yx")

(deftest host-key
  (is (= a-key (connection/host-key a-key)))
  (is (= a-key (connection/host-key (str "[127.0.0.1]:2222 " a-key))))
  (is (= a-key (connection/host-key (str a-key " root@fra1-01"))))
  (is (nil? (connection/host-key "not a key")))
  (is (nil? (connection/host-key nil))))

(deftest host-name
  (is (= "fra1-01" (connection/host-name "root@fra1-01")))
  (is (= "1.2.3.4" (connection/host-name "1.2.3.4"))))

(deftest ssh-options
  (is (= ["-o" "BatchMode=yes"] (connection/ssh-options {:host "h"} {})))
  (is (= ["-o" "BatchMode=yes" "-p" "2222" "-i" "/k" "-o" "IdentitiesOnly=yes" "-o" "ConnectTimeout=5"]
         (connection/ssh-options {:host "h" :port 2222 :identity "/k" :connect-timeout 5} {})))
  (testing "a key given as text wins over :identity"
    (is (= "/tmp/x/key" (nth (connection/ssh-options {:host "h" :identity "/k"} {:key "/tmp/x/key"}) 3))))
  (testing "a pinned key: only the file fb wrote is read"
    (is (= ["-o" "BatchMode=yes"
            "-o" "StrictHostKeyChecking=yes" "-o" "UserKnownHostsFile=/tmp/x/known_hosts"
            "-o" "GlobalKnownHostsFile=/dev/null" "-o" "HostKeyAlias=fb-pinned"]
           (connection/ssh-options {:host "h"} {:known-hosts "/tmp/x/known_hosts"})))))

(defn- permissions [path]
  (PosixFilePermissions/toString (Files/getPosixFilePermissions (.toPath (io/file path)) (make-array LinkOption 0))))

(deftest with-options
  (testing "nothing to write: just the options"
    (is (= ["-o" "BatchMode=yes"] (:value (connection/with-options {:host "h"} b/grab)))))
  (testing "the key and the pinned host are files, private, while it runs; gone after"
    (let [seen (atom nil)
          result (connection/with-options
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
                   (connection/with-options {:host "h" :host-key a-key}
                     (fn [options] (reset! seen (nth options 5)) (throw (ex-info "boom" {}))))))
      (is (not (.exists (io/file (subs @seen (count "UserKnownHostsFile="))))))))
  (testing "a :host-key that holds no key fails, before anything runs"
    (let [ran (atom false)
          result (connection/with-options {:host "h" :host-key "oops"} (fn [_] (reset! ran true) (b/grab nil)))]
      (is (b/failed? result))
      (is (= "not a host key (\"ssh-ed25519 AAAA...\"): oops" (-> result :errors first :message)))
      (is (not @ran)))))
