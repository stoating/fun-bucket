(ns fun-bucket.ssh.core-test
  (:require [bucket :as b]
            [bucket.log.secret :as secret]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.helpers.test-sshd :as sshd]
            [fun-bucket.ssh.core :as ssh]
            [schema-check :refer [misusing]]))

(defn- reach
  "How to reach the test server: pinned, with its key file."
  [{:keys [port host-key identity]}]
  {:host "127.0.0.1" :port port :host-key host-key :identity identity :connect-timeout 5})

(defn- message [result]
  (-> result :errors first :message))

(deftest unknown-options
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"ssh/run" (misusing (fn [] (ssh/run :hots "h")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"ssh/rsync" (misusing (fn [] (ssh/rsync :src ["a"])))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"ssh/keyscan" (misusing (fn [] (ssh/keyscan :hst "h"))))))

(deftest required-options
  (is (= "ssh/run needs :command" (message (misusing (fn [] (ssh/run :host "h"))))))
  (is (= "ssh/rsync needs :host, :dest" (message (misusing (fn [] (ssh/rsync :sources ["a"]))))))
  (is (= "ssh/keyscan needs :host" (message (misusing (fn [] (ssh/keyscan)))))))

(deftest against-a-real-sshd
  (sshd/with-sshd
    (fn [{:keys [port host-key key dir] :as server}]
      (testing "run: what the command printed; the command line logged"
        (let [result (ssh/run (assoc (reach server) :command ["echo" "hi" "$((1+1))"]))]
          (is (= ["hi 2"] (:value result)))
          (is (str/starts-with? (-> result :logs first :value) "$ ssh -o BatchMode=yes -p "))))
      (testing "a non-zero exit fails, with the exit"
        (let [result (ssh/run (assoc (reach server) :command ["exit" "3"]))]
          (is (b/failed? result))
          (is (= 3 (-> result :errors first :exit)))))
      (testing ":in is the remote command's stdin"
        (is (= ["from stdin"] (:value (ssh/run (assoc (reach server) :command ["cat"] :in "from stdin\n"))))))
      (testing "a key given as text, marked: it logs in, and shows nowhere"
        (let [result (ssh/run (-> (reach server) (dissoc :identity) (assoc :key (secret/mark key) :command ["true"])))]
          (is (not (b/failed? result)))
          (is (not (str/includes? (pr-str result) "PRIVATE KEY")))))
      (testing "a different pinned key is refused"
        (let [other "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIPE4e2XbxX/9sRQEeRmY+Y7ZN2xxAKpKEBKP/n1a82Yx"
              result (ssh/run (assoc (reach server) :host-key other :command ["true"]))]
          (is (b/failed? result))
          (is (str/includes? (message result) "Host key verification failed"))))
      (testing "keyscan gives the host's key, and pinning it works"
        (let [scanned (ssh/keyscan :host "127.0.0.1" :port port :connect-timeout 5)]
          (is (= [(str "[127.0.0.1]:" port " " host-key)] (:value scanned)))
          (is (= ["ok"] (:value (ssh/run (assoc (reach server) :host-key (first (:value scanned))
                                                :command ["echo" "ok"])))))))
      (testing "rsync sends files (:mkpath makes releases/abc); :delete removes what the sources don't have"
        (dirs/with-dir {"app/app.jar" "jar" "app/conf/a.edn" "{}" "app/skip.log" "log"}
          (fn [local]
            (let [dest (str (io/file dir "releases" "abc"))
                  sent (ssh/rsync (assoc (reach server) :sources [(str local "/app/")] :dest dest :mkpath true
                                               :exclude ["*.log"]))]
              (is (not (b/failed? sent)) (message sent))
              (is (= "jar" (slurp (io/file dest "app.jar"))))
              (is (.exists (io/file dest "conf" "a.edn")))
              (is (not (.exists (io/file dest "skip.log"))))
              (io/delete-file (io/file local "app" "conf" "a.edn"))
              (ssh/rsync (assoc (reach server) :sources [(str local "/app/")] :dest dest :delete true))
              (is (not (.exists (io/file dest "conf" "a.edn")))))))))))

(deftest unreachable
  (testing "nothing listening: a failure, not a hang or a prompt"
    (let [result (ssh/run :host "127.0.0.1" :port 1 :connect-timeout 2 :command ["true"]
                          :host-key "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIPE4e2XbxX/9sRQEeRmY+Y7ZN2xxAKpKEBKP/n1a82Yx")]
      (is (b/failed? result))
      (is (= 255 (-> result :errors first :exit)))))
  (testing "keyscan: no key is a failure"
    (is (= "no host key from 127.0.0.1"
           (message (ssh/keyscan :host "127.0.0.1" :port 1 :connect-timeout 2))))))
