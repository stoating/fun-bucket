(ns fun-bucket.cli.impl.output-test
  (:require [bucket :as b]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.cli.impl.output :as output]))

(deftest spill-options
  (testing "by default the logs, errors and value on screen as text, no files"
    (is (= {:stdout {:parts [:logs :errors :value] :format :text}
            :file {:parts [] :format :json-lines}}
           (-> (output/spill-options {})
               (select-keys [:stdout :file])
               (update :file dissoc :path)))))
  (testing "what was given"
    (let [options (output/spill-options {:stdout [] :file [:logs :traces] :file-format :otel
                                         :out-dir "out" :out-name "run" :timestamp false})]
      (is (= {:stdout {:parts [] :format :text} :file {:parts [:logs :traces] :format :otel}}
             (-> options
                 (select-keys [:stdout :file])
                 (update :file dissoc :path))))
      (is (= "out/run-logs.jsonl" ((get-in options [:file :path]) {:bucket {:id "x"} :part :logs :ext "jsonl"}))
          "--out-dir, --out-name and --no-timestamp name the files")))
  (testing "always a log function and an error function"
    (is (fn? (:log-fn (output/spill-options {}))))
    (is (fn? (:error-fn (output/spill-options {}))))))

(deftest path-options
  (is (= {} (output/path-options {})))
  (is (= {:dir "out" :name "run" :timestamp? false}
         (output/path-options {:out-dir "out" :out-name "run" :timestamp false}))))

(deftest log-fn
  (let [logs [{:kind :enter :fn "f" :depth 0 :level :info :value nil}
              {:kind :args :fn "f" :depth 1 :level :info :value [1 2]}
              {:kind :skip :fn "g" :depth 0 :level :warning :value "skipped pass g: the bucket has 1 error"}
              {:kind :exit :fn "f" :depth 0 :level :info :value nil}]
        messages (fn [log-fn] (map :value (log-fn logs)))]
    (testing "untraced or traced, never the skipped steps"
      (is (= ["--> f" "args: [1 2]" "<-- f"]
             (messages (output/log-fn nil nil nil)))))
    (testing "--spacing sets the indent of text lines"
      (is (= [0 2 0] (map :indent ((output/log-fn nil nil 2) logs))))
      (is (= [0 4 0] (map :indent ((output/log-fn nil nil nil) logs)))))))

(defn- thrown []
  (try
    (throw (ex-info "boom" {}))
    (catch Exception exception exception)))

(deftest stack-frames
  (let [failed (b/fail (b/grab nil) (thrown))
        printed (fn [stack-frames]
                  (with-out-str (output/spill! failed {:stack-frames stack-frames})))]
    (testing "a number cuts each stack trace, saying how many more"
      (is (re-find #"\.\.\. \d+ more frames" (printed 2))))
    (testing "all keeps every frame"
      (is (not (str/includes? (printed "all") "more frames"))))
    (testing "5 by default"
      (is (re-find #"\.\.\. \d+ more frames" (printed nil))))))
