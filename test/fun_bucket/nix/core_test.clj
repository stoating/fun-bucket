(ns fun-bucket.nix.core-test
  (:require [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.program.core :as program]
            [fun-bucket.helpers.test-dirs :as dirs]
            [fun-bucket.nix.core :as nix]
            [schema-check :refer [misusing]]))

(defn- message [result]
  (-> result :errors first :message))

(deftest unknown-options
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"nix/flake-check" (misusing (fn [] (nix/flake-check :flak ".")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"nix/build" (misusing (fn [] (nix/build :installable ["."])))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"nix/anywhere" (misusing (fn [] (nix/anywhere :host "h")))))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"nix/deploy" (misusing (fn [] (nix/deploy :host-keys "k"))))))

(deftest required-options
  (is (= "nix/build needs :installables" (message (misusing (fn [] (nix/build))))))
  (is (= "nix/anywhere needs :target" (message (misusing (fn [] (nix/anywhere :node "n"))))))
  (is (= "nix/deploy needs :node" (message (misusing (fn [] (nix/deploy)))))))

(deftest a-bad-host-key-fails-before-nix-runs
  (let [result (nix/deploy :node "n" :host-key "oops")]
    (is (= "not a host key (\"ssh-ed25519 AAAA...\"): oops" (message result)))
    (is (empty? (:logs result)))))

(def ^:private tiny-flake
  "A flake with no inputs (nothing to download): one package that writes hi."
  "{
  outputs = { self }:
    let
      systems = [ \"x86_64-linux\" \"aarch64-linux\" \"x86_64-darwin\" \"aarch64-darwin\" ];
      each = f: builtins.listToAttrs (map (system: { name = system; value = f system; }) systems);
      hi = system: derivation {
        name = \"fb-test\";
        inherit system;
        builder = \"/bin/sh\";
        args = [ \"-c\" \"echo hi > $out\" ];
      };
    in {
      packages = each (system: { default = hi system; });
    };
}
")

(deftest with-real-nix
  (if-not (program/installed? "nix")
    (println "fun-bucket.nix.core-test/with-real-nix: SKIPPED, nix is not installed")
    (dirs/with-dir {"flake.nix" tiny-flake}
      (fn [dir]
        (testing "flake-check passes a good flake"
          (let [result (nix/flake-check :dir dir :no-build true)]
            (is (not (b/failed? result)) (message result))
            (is (= "$ nix flake check . --no-build" (-> result :logs first :value)))))
        (testing "build: the store path is the value"
          (let [result (nix/build :dir dir :installables [".#default"])
                [path] (:value result)]
            (is (not (b/failed? result)) (message result))
            (is (str/ends-with? path "-fb-test"))
            (is (= "hi\n" (slurp path)))))
        (testing "a broken flake fails, with nix's error"
          (dirs/write-files! dir {"flake.nix" "{ outputs = oops"})
          (let [result (nix/flake-check :dir dir :no-build true)]
            (is (b/failed? result))
            (is (str/includes? (message result) "error"))))))))
