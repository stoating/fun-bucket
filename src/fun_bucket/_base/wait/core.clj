(ns fun-bucket.-base.wait.core
  "Waiting for something, for any tool: an attempt again and again, until it is done or the time is up."
  (:require [bucket :as b]
            [bucket.log :as log]
            [fun-bucket.-base.types.core :as t]))

(defn- ms-since
  {:malli/schema [:=> [:cat :int] :int]}
  [started]
  (quot (- (System/nanoTime) started) 1000000))

(defn- seconds
  {:malli/schema [:=> [:cat :int] :double]}
  [ms]
  (/ (Math/round (/ ms 100.0)) 10.0))

(defn pause!
  "Tests replace it."
  {:trace :detail
   :malli/schema [:=> [:cat :int] :nil]}
  [ms]
  (when (pos? ms) (Thread/sleep (long ms)))
  nil)

(defn until
  "Calls (attempt) until (done? value) holds, `interval-ms` apart, for at most `timeout-ms`. A failed attempt ends it,
   unless :retry-failures. The last attempt's bucket, its logs only, and a line on how long it took."
  {:malli/schema [:=> [:cat t/AnyFn t/AnyFn t/WaitOptions] t/Bucket]}
  [attempt done? {:keys [what timeout-ms interval-ms retry-failures] :or {interval-ms 2000}}]
  (let [started (System/nanoTime)]
    (loop [tries 1]
      (let [result (attempt)
            failed? (b/failed? result)
            elapsed (ms-since started)]
        (cond
          (and (not failed?) (done? (:value result)))
          (log/info result (str what ": done after " tries (if (= 1 tries) " try, " " tries, ") (seconds elapsed) " s"))

          (and failed? (not retry-failures))
          result

          (>= elapsed timeout-ms)
          (let [last-error (when failed? (-> result :errors first :message))]
            (b/fail (assoc result :errors [])
                    (cond-> {:message (str what ": still not done after " (seconds elapsed) " s (" tries " tries)"
                                           (when last-error (str "; last: " last-error)))
                             :timeout true}
                      last-error (assoc :last-error last-error))))

          :else
          (do (pause! interval-ms)
              (recur (inc tries))))))))
