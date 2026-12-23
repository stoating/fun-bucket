(ns fun-bucket.helpers.fake-github
  "An in-memory GitHub (issues only) for the tests."
  (:require [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.input.core :as input]))

(def api-url "https://api.example.test")

(defn repository
  [repo]
  {:repo repo
   :issues []
   :requests []})

(defn- respond [status body]
  {:status status :body (json/generate-string body)})

(defn- handle
  [state method path body]
  (let [issues-path (str "/repos/" (:repo state) "/issues")]
    (if (and (= :post method) (= issues-path path))
      (let [number (inc (count (:issues state)))
            issue (assoc body
                         :number number
                         :state "open"
                         :html_url (str "https://github.example/" (:repo state) "/issues/" number))]
        [(update state :issues conj issue) (respond 201 issue)])
      [state (respond 404 {:message "Not Found"})])))

(defn- path-of
  [uri]
  (-> uri
      (subs (count api-url))
      (str/replace #"\?.*$" "")))

(defn- fake-send
  [github request]
  (let [path (path-of (:uri request))
        body (some-> (:body request) (json/parse-string true))
        response (atom nil)]
    (swap! github (fn [state]
                    (let [[new-state answer] (handle state (:method request) path body)]
                      (reset! response answer)
                      (update new-state :requests conj {:method (:method request)
                                                        :path path
                                                        :token (secret/reveal (:token request))}))))
    @response))

(defn with-github
  [github thunk]
  (with-redefs [http/send-request (partial fake-send github)
                input/environment (fn [name] (get {"GITHUB_API_URL" api-url
                                                      "GITHUB_TOKEN" "test-token"}
                                                     name))]
    (thunk)))

(defn answering
  [env respond thunk]
  (let [requests (atom [])]
    (with-redefs [http/send-request (fn [request]
                                      (swap! requests conj request)
                                      (respond request))
                  input/environment (fn [name] (get env name))]
      [(thunk) @requests])))
