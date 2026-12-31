(ns fun-bucket.nix.impl.commands-test
  (:require [clojure.test :refer [deftest is testing]]
            [fun-bucket.nix.impl.commands :as commands]))

(deftest flake-check-command
  (is (= ["nix" "flake" "check" "."] (commands/flake-check-command {})))
  (is (= ["nix" "flake" "check" "/srv/nixos" "--no-build"]
         (commands/flake-check-command {:flake "/srv/nixos" :no-build true}))))

(deftest anywhere-ssh-args
  (is (= ["--ssh-option" "BatchMode=yes" "-p" "2222" "-i" "/k" "--ssh-option" "IdentitiesOnly=yes"]
         (commands/anywhere-ssh-args ["-o" "BatchMode=yes" "-p" "2222" "-i" "/k" "-o" "IdentitiesOnly=yes"]))))

(deftest anywhere-command
  (testing "nixos-anywhere from the flake's nixpkgs; a throwaway known_hosts, every key taken as it comes"
    (is (= ["nix" "run" "--inputs-from" "." "nixpkgs#nixos-anywhere" "--"
            "--flake" ".#fra1-01"
            "--ssh-option" "BatchMode=yes"
            "--ssh-option" "UserKnownHostsFile=/tmp/kh" "--ssh-option" "StrictHostKeyChecking=accept-new"
            "root@203.0.113.7"]
           (commands/anywhere-command {:node "fra1-01" :target "root@203.0.113.7"} ["-o" "BatchMode=yes"] "/tmp/kh"))))
  (testing "every option"
    (is (= ["nix" "run" "--inputs-from" "/f" "github:nix-community/nixos-anywhere" "--"
            "--flake" "/f#n" "--extra-files" "/tmp/files" "--phases" "disko,install,reboot" "--build-on-remote"
            "--ssh-option" "UserKnownHostsFile=/kh" "--ssh-option" "StrictHostKeyChecking=accept-new" "root@h"]
           (commands/anywhere-command {:node "n" :target "root@h" :flake "/f" :extra-files "/tmp/files"
                                       :phases ["disko" "install" "reboot"] :build-on-remote true
                                       :package "github:nix-community/nixos-anywhere"}
                                      [] "/kh")))))

(deftest deploy-command
  (testing "deploy-rs from the flake's lock; ssh options always given, so it never prompts"
    (is (= ["nix" "run" "--inputs-from" "." "deploy-rs" "--" ".#fra1-01" "--ssh-opts" "-o BatchMode=yes"]
           (commands/deploy-command {:node "fra1-01"} ["-o" "BatchMode=yes"]))))
  (testing "every option; magic rollback can be turned off"
    (is (= ["nix" "run" "--inputs-from" "." "deploy-rs" "--" ".#n"
            "--hostname" "203.0.113.7" "--ssh-user" "ci" "--skip-checks" "--dry-activate"
            "--magic-rollback" "false" "--confirm-timeout" "60" "--no-emoji" "--ssh-opts" "-o BatchMode=yes -i /k"]
           (commands/deploy-command {:node "n" :hostname "203.0.113.7" :ssh-user "ci" :skip-checks true
                                     :dry-activate true :magic-rollback false :confirm-timeout 60 :plain true}
                                    ["-o" "BatchMode=yes" "-i" "/k"])))))
