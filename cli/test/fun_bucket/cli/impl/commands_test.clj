(ns fun-bucket.cli.impl.commands-test
  (:require [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.commands :as commands]))

(deftest commands
  (testing "the groups, in the order of commands.edn, each word in front"
    (is (= [["git" "add"] ["git" "diff"] ["git" "config"] ["git" "commit"] ["git" "push"]
            ["git" "tag"] ["git" "head"] ["git" "branch"] ["git" "root"] ["git" "status"] ["git" "tag-exists"]
            ["github" "api"] ["github" "issue" "create"] ["github" "output"] ["github" "summary"] ["github" "run-info"]
            ["github" "workflow-commit"]
            ["files" "check-paths"] ["files" "copy"] ["files" "empty-dir"] ["files" "read-edn"]
            ["version" "check"] ["version" "find"] ["version" "write"] ["version" "published"]
            ["checks" "run"] ["checks" "check"]
            ["secret" "check"] ["secret" "sources"]
            ["ssh" "run"] ["ssh" "wait"] ["ssh" "rsync"] ["ssh" "keyscan"] ["ssh" "keygen"]
            ["nix" "flake-check"] ["nix" "build"] ["nix" "anywhere"] ["nix" "deploy"]
            ["digitalocean" "account"] ["digitalocean" "api"]
            ["digitalocean" "droplet" "list"] ["digitalocean" "droplet" "get"] ["digitalocean" "droplet" "create"]
            ["digitalocean" "droplet" "delete"] ["digitalocean" "droplet" "action"] ["digitalocean" "droplet" "wait"]
            ["digitalocean" "droplet" "ipv4"] ["digitalocean" "action" "wait"] ["digitalocean" "ssh-key" "list"]
            ["digitalocean" "record" "list"] ["digitalocean" "record" "set"] ["digitalocean" "record" "delete"]
            ["http" "check"] ["http" "wait"]
            ["sops" "recipient"] ["sops" "updatekeys"]]
           (map :cmds (commands/commands)))))
  (testing "every row names a function, its words and a doc"
    (doseq [command (commands/commands)]
      (is (symbol? (:fn command)))
      (is (every? string? (:cmds command)))
      (is (string? (:doc command)))))
  (testing "no two commands share their words"
    (is (apply distinct? (map :cmds (commands/commands))))))

(deftest group-commands
  (is (= ["git" "add"]
         (->> (@#'commands/group-commands {:word "git" :commands "fun_bucket/cli/commands/git.edn"})
              first
              :cmds))))

(deftest read-resource
  (is (vector? (@#'commands/read-resource commands/commands-index)))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"fb: fun_bucket/cli/commands/missing.edn is not on the classpath"
                        (@#'commands/read-resource "fun_bucket/cli/commands/missing.edn"))))

(deftest find-command
  (let [commands [{:cmds ["git"]} {:cmds ["git" "add"]} {:cmds ["github" "api"]}]]
    (is (= ["git" "add"] (:cmds (commands/find-command commands ["git" "add" "x"]))))
    (is (= ["git"] (:cmds (commands/find-command commands ["git" "diff"]))))
    (is (nil? (commands/find-command commands ["gti" "add"])))))

(deftest under?
  (is (commands/under? ["git"] {:cmds ["git" "add"]}))
  (is (commands/under? [] {:cmds ["git" "add"]}))
  (is (not (commands/under? ["github"] {:cmds ["git" "add"]}))))

(deftest leading-words
  (is (= ["git"] (@#'commands/leading-words ["git" "--file" "logs"]))))

(deftest known-words
  (let [commands [{:cmds ["git" "add"]} {:cmds ["github" "api"]}]]
    (is (= ["git"] (commands/known-words commands ["git" "status" "--x"])))
    (is (= [] (commands/known-words commands ["nope"])))))
