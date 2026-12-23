(ns fun-bucket.-base.secret.impl.windows-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.secret.impl.windows :as windows]))

(deftest script
  (testing "standard: reads the name from the environment"
    (is (str/includes? windows/script "$target = $env:FUN_BUCKET_CREDENTIAL"))
    (is (str/includes? windows/script "[FunBucketCredential]::Read($target)"))
    (is (str/includes? windows/script "CredRead(string target"))
    (is (str/ends-with? windows/script "[Console]::Out.Write($secret)\n"))))

(deftest environment
  (testing "standard: the name, and WSLENV passing it on"
    (is (= {"FUN_BUCKET_CREDENTIAL" "fun-bucket-github" "WSLENV" "FUN_BUCKET_CREDENTIAL"}
           (windows/environment "fun-bucket-github" nil))))
  (testing "standard: an existing WSLENV is kept"
    (is (= "PATH/l:FUN_BUCKET_CREDENTIAL"
           (get (windows/environment "x" "PATH/l") "WSLENV"))))
  (testing "edge: quotes PowerShell reads as string ends stay in the value, never in the script"
    (doseq [target ["it's" "a’; Remove-Item x; ‘" "$(whoami)"]]
      (is (= target (get (windows/environment target nil) "FUN_BUCKET_CREDENTIAL")))
      (is (not (str/includes? windows/script target))))))
