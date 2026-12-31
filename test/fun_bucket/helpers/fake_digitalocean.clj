(ns fun-bucket.helpers.fake-digitalocean
  "An in-memory DigitalOcean for the tests: droplets that boot on the second look, actions that finish on the
   second look, SSH keys, domain records, pages, and a token it checks."
  (:require [bucket.log.secret :as secret]
            [cheshire.core :as json]
            [clojure.string :as str]
            [fun-bucket.-base.http.core :as http]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.wait.core :as wait]))

(def api-url "https://do.example.test")

(def token "do-test-token")

(defn account
  "A fresh account: its SSH keys and its domains' records (each a map without :id; ids are given here)."
  [{:keys [ssh-keys records]}]
  {:droplets (sorted-map)
   :actions {}
   :ssh-keys (vec (map-indexed (fn [i k] (assoc k :id (+ 500 i))) ssh-keys))
   :records (into {} (map (fn [[domain rs]] [domain (vec (map-indexed (fn [i r] (assoc r :id (+ 900 i))) rs))])
                          records))
   :next-id 1000
   :requests []})

(defn- respond [status body]
  {:status status :body (if (nil? body) "" (json/generate-string body))})

(def ^:private not-found (respond 404 {:id "not_found" :message "The resource you requested could not be found."}))

(defn- next-id [state]
  [(update state :next-id inc) (:next-id state)])

(defn- int-of [x default]
  (cond (int? x) x (string? x) (parse-long x) :else default))

(defn- page [items key query]
  (let [per-page (int-of (get query "per_page") 20)
        n (int-of (get query "page") 1)
        chunk (->> items (drop (* per-page (dec n))) (take per-page) vec)]
    (cond-> {key chunk :meta {:total (count items)}}
      (< (* per-page n) (count items)) (assoc :links {:pages {:next (str api-url "/next?page=" (inc n))}}))))

(defn- booted [droplet]
  (assoc droplet
         :status "active"
         :networks {:v4 [{:ip_address "10.110.0.2" :netmask "255.255.240.0" :gateway "10.110.0.1" :type "private"}
                         {:ip_address "203.0.113.7" :netmask "255.255.240.0" :gateway "203.0.112.1" :type "public"}]}))

(defn- look-at-droplet
  "The first look sees it new, the second booted."
  [state id]
  (if-let [droplet (get-in state [:droplets id])]
    (let [seen (cond-> droplet (and (= "new" (:status droplet)) (:looked droplet)) booted)]
      [(assoc-in state [:droplets id] (assoc seen :looked true)) (respond 200 {:droplet (dissoc seen :looked)})])
    [state not-found]))

(defn- finish-action [state {:keys [type resource_id size] :as action}]
  (let [state (assoc-in state [:actions (:id action)] (assoc action :status (if (= "explode" type) "errored" "completed")))]
    (case type
      "power_off" (assoc-in state [:droplets resource_id :status] "off")
      "power_on" (assoc-in state [:droplets resource_id :status] "active")
      "resize" (assoc-in state [:droplets resource_id :size_slug] size)
      state)))

(defn- look-at-action
  "The first look sees it in progress, the second done."
  [state id]
  (if-let [action (get-in state [:actions id])]
    (if (and (= "in-progress" (:status action)) (:looked action))
      (let [state (finish-action state (dissoc action :looked))]
        [state (respond 200 {:action (get-in state [:actions id])})])
      [(assoc-in state [:actions id :looked] true) (respond 200 {:action (dissoc action :looked)})])
    [state not-found]))

(defn- new-action [state droplet-id type extra]
  (let [[state id] (next-id state)
        action (merge {:id id :status "in-progress" :type type :resource_id droplet-id} extra)]
    [(assoc-in state [:actions id] action) action]))

(defn- create-droplet [state body]
  (let [[state id] (next-id state)
        droplet {:id id :name (:name body) :status "new" :size_slug (:size body)
                 :region {:slug (:region body)} :image {:slug (:image body)}
                 :tags (vec (:tags body)) :ssh_keys (vec (:ssh_keys body)) :networks {:v4 []}}
        [state action] (new-action (assoc-in state [:droplets id] droplet) id "create" {})]
    [state (respond 202 {:droplet droplet :links {:actions [{:id (:id action) :rel "create"}]}})]))

(defn- full-name [record domain]
  (if (= "@" (:name record)) domain (str (:name record) "." domain)))

(defn- handle
  [state method path query body]
  (let [[_ _ b c d] (str/split path #"/")]
    (cond
      (= [:get "/v2/account"] [method path])
      [state (respond 200 {:account {:email "ops@example.test" :status "active" :droplet_limit 10}})]

      (= [:get "/v2/account/keys"] [method path])
      [state (respond 200 (page (:ssh-keys state) :ssh_keys query))]

      (= [:get "/v2/droplets"] [method path])
      [state (respond 200 (page (cond->> (vals (:droplets state))
                                  (get query "tag_name") (filter (fn [x] (some #{(get query "tag_name")} (:tags x))))
                                  (get query "name") (filter (fn [x] (= (get query "name") (:name x))))
                                  true (map (fn [x] (dissoc x :looked))))
                                :droplets query))]

      (= [:post "/v2/droplets"] [method path])
      (create-droplet state body)

      (and (= "droplets" b) c (nil? d) (= :get method))
      (look-at-droplet state (parse-long c))

      (and (= "droplets" b) c (nil? d) (= :delete method))
      (if (get-in state [:droplets (parse-long c)])
        [(update state :droplets dissoc (parse-long c)) (respond 204 nil)]
        [state not-found])

      (and (= "droplets" b) (= "actions" d) (= :post method))
      (if (get-in state [:droplets (parse-long c)])
        (let [[state action] (new-action state (parse-long c) (:type body) (select-keys body [:size :disk]))]
          [state (respond 201 {:action action})])
        [state not-found])

      (and (= "actions" b) c (= :get method))
      (look-at-action state (parse-long c))

      (and (= "domains" b) (= "records" d))
      (let [domain c
            id (some-> (nth (str/split path #"/") 5 nil) parse-long)
            records (get-in state [:records domain])]
        (cond
          (nil? records) [state not-found]

          (and (= :get method) (nil? id))
          [state (respond 200 (page (cond->> records
                                      (get query "type") (filter (fn [r] (= (get query "type") (:type r))))
                                      (get query "name") (filter (fn [r] (= (get query "name") (full-name r domain)))))
                                    :domain_records query))]

          (and (= :post method) (nil? id))
          (let [[state new-id] (next-id state)
                record (assoc (select-keys body [:type :name :data :ttl]) :id new-id)]
            [(update-in state [:records domain] conj record) (respond 201 {:domain_record record})])

          (and (= :put method) id (some (fn [r] (= id (:id r))) records))
          (let [record (assoc (select-keys body [:type :name :data :ttl]) :id id)]
            [(assoc-in state [:records domain] (mapv (fn [r] (if (= id (:id r)) record r)) records))
             (respond 200 {:domain_record record})])

          (and (= :delete method) id (some (fn [r] (= id (:id r))) records))
          [(assoc-in state [:records domain] (vec (remove (fn [r] (= id (:id r))) records))) (respond 204 nil)]

          :else [state not-found]))

      :else [state not-found])))

(defn- fake-send
  [cloud request]
  (let [path (str/replace (subs (:uri request) (count api-url)) #"\?.*$" "")
        body (some-> (:body request) (json/parse-string true))
        given (secret/reveal (:token request))
        response (atom nil)]
    (swap! cloud (fn [state]
                   (let [[new-state answer] (if (= token given)
                                              (handle state (:method request) path (:query-params request) body)
                                              [state (respond 401 {:id "unauthorized"
                                                                   :message "Unable to authenticate you"})])]
                     (reset! response answer)
                     (update new-state :requests conj {:method (:method request) :path path
                                                       :query (:query-params request) :body body
                                                       :token given}))))
    @response))

(defn with-digitalocean
  "Runs (thunk) against `cloud` (an atom of `account`), the token and address in the environment, waits not paused."
  [cloud thunk]
  (with-redefs [http/send-request (partial fake-send cloud)
                wait/pause! (fn [_] nil)
                input/environment (fn [name] (get {"DIGITALOCEAN_API_URL" api-url
                                                   "DIGITALOCEAN_TOKEN" token}
                                                  name))]
    (thunk)))
