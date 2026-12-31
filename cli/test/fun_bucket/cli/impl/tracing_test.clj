(ns fun-bucket.cli.impl.tracing-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.tracing :as tracing]))

(deftest trace-level
  (is (= :steps (tracing/trace-level {:trace true})))
  (is (= :calls (tracing/trace-level {:trace "calls"})))
  (is (= :all (tracing/trace-level {:trace "all" :file [:traces]})))
  (is (= :steps (tracing/trace-level {:file [:logs :traces]})))
  (is (= :steps (tracing/trace-level {:stdout [:traces]})))
  (is (nil? (tracing/trace-level {:trace false :file [:traces]})))
  (is (nil? (tracing/trace-level {:stdout [:logs]})))
  (is (nil? (tracing/trace-level {}))))

(deftest traced-vars
  (require 'fun-bucket.github.core 'fun-bucket.git.core)
  (let [traced (set (map str (tracing/traced-vars :all 'fun-bucket.github.core/create-issue)))]
    (testing "all: the library's functions, private ones included"
      (is (contains? traced "#'fun-bucket.github.core/create-issue"))
      (is (contains? traced "#'fun-bucket.github.impl.issues/issue-body"))
      (is (contains? traced "#'fun-bucket.github.impl.client/request"))
      (is (contains? traced "#'fun-bucket.-base.http.core/send-request")))
    (testing "not the CLI's or the tests', nor those opting out, nor values"
      (is (not-any? (fn [name] (str/starts-with? name "#'fun-bucket.cli.")) traced))
      (is (not-any? (fn [name] (str/starts-with? name "#'fun-bucket.helpers.fake-github")) traced))
      (is (not (contains? traced "#'fun-bucket.-base.input.core/environment")))
      (is (not (contains? traced "#'fun-bucket.-base.http.core/authorize")))
      (is (not (contains? traced "#'fun-bucket.github.impl.settings/default-api-url")))
      (is (not (contains? traced "#'fun-bucket.github.impl.client/headers")))))
  (let [steps (set (map str (tracing/traced-vars :steps 'fun-bucket.git.core/config)))]
    (testing "steps: the public functions"
      (is (contains? steps "#'fun-bucket.git.core/config"))
      (is (contains? steps "#'fun-bucket.git.impl.settings/config"))
      (is (contains? steps "#'fun-bucket.-base.program.core/run")))
    (testing "steps: not private ones, nor those marked {:trace :detail}"
      (is (not (contains? steps "#'fun-bucket.git.impl.settings/get-setting")))
      (is (not (contains? steps "#'fun-bucket.-base.program.core/finished")))
      (is (not (contains? steps "#'fun-bucket.-base.program.core/flag")))
      (is (not (contains? steps "#'fun-bucket.-base.input.core/options"))))
    (is (= steps (set (map str (tracing/traced-vars :calls 'fun-bucket.git.core/config)))))))

(deftest traced-namespaces
  (require 'fun-bucket.github.core 'fun-bucket.git.core)
  (is (= ['fun-bucket.-base.http.core 'fun-bucket.-base.http.impl.response 'fun-bucket.-base.input.core
          'fun-bucket.-base.program.core 'fun-bucket.-base.program.impl.process 'fun-bucket.-base.secret.core
          'fun-bucket.-base.secret.impl.reference 'fun-bucket.-base.secret.impl.sources 'fun-bucket.-base.secret.impl.windows
          'fun-bucket.github.core 'fun-bucket.github.impl.actions 'fun-bucket.github.impl.api
          'fun-bucket.github.impl.client 'fun-bucket.github.impl.issues 'fun-bucket.github.impl.settings
          'fun-bucket.github.impl.workflow]
         (map ns-name (tracing/traced-namespaces 'fun-bucket.github.core/create-issue))))
  (is (= ['fun-bucket.-base.input.core 'fun-bucket.-base.program.core 'fun-bucket.-base.program.impl.process
          'fun-bucket.git.core
          'fun-bucket.git.impl.changes 'fun-bucket.git.impl.command 'fun-bucket.git.impl.history
          'fun-bucket.git.impl.settings 'fun-bucket.git.impl.state]
         (map ns-name (tracing/traced-namespaces 'fun-bucket.git.core/add)))))

(deftest in-library?
  (is (@#'tracing/in-library? "fun-bucket" (the-ns 'fun-bucket.cli.impl.tracing)))
  (is (not (@#'tracing/in-library? "fun-bucket" (the-ns 'clojure.string)))))

(deftest library-requires
  (require 'fun-bucket.git.core)
  (is (= #{'fun-bucket.-base.input.core 'fun-bucket.git.impl.changes 'fun-bucket.git.impl.history
           'fun-bucket.git.impl.settings 'fun-bucket.git.impl.state}
         (set (map ns-name (@#'tracing/library-requires "fun-bucket" (the-ns 'fun-bucket.git.core)))))))

(deftest library-root
  (is (= "fun-bucket" (@#'tracing/library-root 'fun-bucket.git.core/add))))

(deftest traceable?
  (is (@#'tracing/traceable? :steps #'tracing/traced-call))
  (is (not (@#'tracing/traceable? :all #'tracing/level-limits)))
  (is (@#'tracing/traceable? :all #'tracing/library-root))
  (is (not (@#'tracing/traceable? :steps #'tracing/library-root))))

(deftest record-fn
  (let [entries [{:kind :args :fn "f" :depth 1 :value [1]}
                 {:kind :output :fn "f" :depth 1 :value "a line"}
                 {:kind :return :fn "f" :depth 1 :value 2}]
        kinds (fn [level] (map :kind (keep (tracing/record-fn level) entries)))]
    (testing "steps and all: everything"
      (is (= [:args :output :return] (kinds :steps)))
      (is (= [:args :output :return] (kinds :all))))
    (testing "calls: no args or returns"
      (is (= [:output] (kinds :calls))))))

(deftest trace-limits
  (testing "a number cuts both args: and returning:"
    (is (= {:args {:max-lines 2} :return {:max-lines 2}} (tracing/trace-limits :all 2)))
    (is (= {:max-lines 2 :max-depth 3} (:return (tracing/trace-limits :steps 2))))
    (is (= {:max-lines nil :max-depth nil} (:return (tracing/trace-limits :steps "all")))))
  (is (= (:steps tracing/level-limits) (tracing/trace-limits :steps nil)) "nil: the level's own"))
