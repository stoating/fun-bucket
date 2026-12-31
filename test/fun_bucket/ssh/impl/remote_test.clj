(ns fun-bucket.ssh.impl.remote-test
  (:require [clojure.test :refer [deftest is]]
            [fun-bucket.ssh.impl.remote :as remote]))

(deftest rsh-word
  (is (= "-p" (remote/rsh-word "-p")))
  (is (= "'/my keys/k'" (remote/rsh-word "/my keys/k")))
  (is (= "\"/it's/k\"" (remote/rsh-word "/it's/k"))))

(deftest rsync-command
  (is (= ["rsync" "--archive" "--compress" "--rsh" "ssh -o BatchMode=yes" "--" "a.jar" "dir/" "root@h:/srv/r"]
         (remote/rsync-command {:host "root@h" :sources ["a.jar" "dir/"] :dest "/srv/r"} ["-o" "BatchMode=yes"])))
  (is (= ["rsync" "--archive" "--compress" "--delete" "--exclude" "*.log" "--exclude" "tmp/"
          "--rsh" "ssh -i '/my keys/k'" "--" "a" "h:/r"]
         (remote/rsync-command {:host "h" :sources ["a"] :dest "/r" :delete true :exclude ["*.log" "tmp/"]}
                               ["-i" "/my keys/k"]))))

(deftest keyscan-command
  (is (= ["ssh-keyscan" "-t" "ed25519" "fra1-01"] (remote/keyscan-command {:host "root@fra1-01"})))
  (is (= ["ssh-keyscan" "-t" "ed25519,rsa" "-p" "2222" "-T" "3" "h"]
         (remote/keyscan-command {:host "h" :port 2222 :types ["ed25519" "rsa"] :connect-timeout 3}))))
