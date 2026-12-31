(ns fun-bucket.digitalocean.core-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.digitalocean.core :as ocean]
            [fun-bucket.helpers.fake-digitalocean :as fake]
            [schema-check :refer [misusing]]))

(defn- message [result] (-> result :errors first :message))

(defn- messages [result] (mapv :value (:logs result)))

(defn- cloud [& {:as account}] (atom (fake/account (or account {}))))

(deftest unknown-and-required-options
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"digitalocean/droplet-create"
                        (misusing (fn [] (ocean/droplet-create :nme "x")))))
  (let [c (cloud)]
    (fake/with-digitalocean c
      (fn []
        (is (= "digitalocean/droplet-create needs :region, :size, :image"
               (message (misusing (fn [] (ocean/droplet-create :name "x"))))))
        (is (= "digitalocean/record-set needs :data"
               (message (misusing (fn [] (ocean/record-set :domain "d" :type "A" :name "x"))))))
        (is (empty? (:requests @c)))))))

(deftest the-token
  (let [c (cloud)]
    (fake/with-digitalocean c
      (fn []
        (testing "from the environment, sent as a Bearer token, never shown"
          (let [result (ocean/account)]
            (is (= "ops@example.test" (:email (:value result))))
            (is (= ["GET /v2/account -> 200"] (messages result)))
            (is (= fake/token (-> @c :requests last :token)))
            (is (not (str/includes? (pr-str result) fake/token)))))
        (testing "a wrong one: DigitalOcean's own message"
          (is (= "GET /v2/account -> 401: Unable to authenticate you" (message (ocean/account :token "wrong")))))))))

(deftest no-token
  (with-redefs [input/environment (fn [_] nil)]
    (is (= "digitalocean: no token (set DIGITALOCEAN_TOKEN, or give :token or :credential-source)"
           (message (ocean/account))))))

(deftest a-droplet-from-start-to-end
  (let [c (cloud)]
    (fake/with-digitalocean c
      (fn []
        (let [created (ocean/droplet-create :name "fra1-02" :region "fra1" :size "s-1vcpu-2gb" :image "ubuntu-24-04-x64"
                                         :ssh-keys [500 "aa:bb"] :tags ["nixos"])
              id (:id (:value created))]
          (testing "create: the new droplet, still starting"
            (is (= "new" (:status (:value created))))
            (is (= {:name "fra1-02" :region "fra1" :size "s-1vcpu-2gb" :image "ubuntu-24-04-x64"
                    :ssh_keys [500 "aa:bb"] :tags ["nixos"]}
                   (-> @c :requests last :body))))
          (testing "no address before it has booted"
            (is (= (str "droplet " id " has no public IPv4 yet") (message (ocean/public-ipv4 :id id)))))
          (testing "wait until active"
            (let [waited (ocean/wait-for-droplet :id id :interval-ms 0)]
              (is (= "active" (:status (:value waited))))
              (is (str/starts-with? (last (messages waited)) (str "droplet " id " active: done after ")))))
          (testing "its public IPv4, as a static network wants it"
            (is (= {:address "203.0.113.7" :gateway "203.0.112.1" :prefix-length 20}
                   (:value (ocean/public-ipv4 :id id)))))
          (testing "found by name and by tag"
            (is (= [id] (map :id (:value (ocean/droplets :name "fra1-02")))))
            (is (= [id] (map :id (:value (ocean/droplets :tag "nixos")))))
            (is (= [] (:value (ocean/droplets :tag "other")))))
          (testing "resize: CPU and RAM only unless the disk is asked for; wait for it"
            (let [action (ocean/droplet-action :id id :type "resize" :size "s-1vcpu-1gb")]
              (is (= {:type "resize" :size "s-1vcpu-1gb" :disk false} (-> @c :requests last :body)))
              (is (= "completed" (:status (:value (ocean/wait-for-action :id (:id (:value action)) :interval-ms 0)))))
              (is (= "s-1vcpu-1gb" (:size_slug (:value (ocean/droplet :id id)))))))
          (testing "power off, then wait for the droplet to be off"
            (let [action (ocean/droplet-action :id id :type "power_off")]
              (ocean/wait-for-action :id (:id (:value action)) :interval-ms 0)
              (is (= "off" (:status (:value (ocean/wait-for-droplet :id id :status "off" :interval-ms 0)))))))
          (testing "an action that errored is a failure, not more waiting"
            (let [action (ocean/droplet-action :id id :type "explode")]
              (is (= (str "action " (:id (:value action)) " (explode) errored")
                     (message (ocean/wait-for-action :id (:id (:value action)) :interval-ms 0))))))
          (testing "delete: its id; then it is gone"
            (is (= id (:value (ocean/droplet-delete :id id))))
            (is (str/ends-with? (message (ocean/droplet :id id))
                                "-> 404: The resource you requested could not be found."))))))))

(deftest waiting-runs-out
  (let [c (cloud)]
    (fake/with-digitalocean c
      (fn []
        (let [id (:id (:value (ocean/droplet-create :name "x" :region "fra1" :size "s" :image "i")))
              result (ocean/wait-for-droplet :id id :status "archive" :timeout-ms 1 :interval-ms 0)]
          (is (str/starts-with? (message result) (str "droplet " id " archive: still not done after "))))))))

(deftest every-page
  (let [keys (mapv (fn [i] {:name (str "key-" i) :fingerprint (str "f" i)}) (range 450))
        c (cloud :ssh-keys keys)]
    (fake/with-digitalocean c
      (fn []
        (let [result (ocean/ssh-keys)]
          (is (= 450 (count (:value result))))
          (is (= ["GET /v2/account/keys -> 200" "GET /v2/account/keys -> 200" "GET /v2/account/keys -> 200"]
                 (messages result)))
          (is (= [1 2 3] (map (fn [r] (get-in r [:query "page"])) (:requests @c)))))))))

(deftest records
  (let [c (cloud :records {"stoating.com" [{:type "A" :name "@" :data "198.51.100.1" :ttl 300}
                                           {:type "A" :name "staging" :data "198.51.100.2" :ttl 300}
                                           {:type "TXT" :name "@" :data "v=spf1 -all" :ttl 3600}]})]
    (fake/with-digitalocean c
      (fn []
        (testing "list, by type and name (@: the domain itself)"
          (is (= 3 (count (:value (ocean/records :domain "stoating.com")))))
          (is (= ["198.51.100.1"] (map :data (:value (ocean/records :domain "stoating.com" :type "A" :name "@")))))
          (is (= "stoating.com" (-> @c :requests last :query (get "name")))))
        (testing "set: created when there is none"
          (let [result (ocean/record-set :domain "stoating.com" :type "A" :name "fra1-02" :data "203.0.113.7")]
            (is (= {:type "A" :name "fra1-02" :data "203.0.113.7" :ttl 300} (dissoc (:value result) :id)))
            (is (= "created A fra1-02.stoating.com 203.0.113.7" (last (messages result))))))
        (testing "set: left alone when it already holds the value"
          (let [before (count (:requests @c))
                result (ocean/record-set :domain "stoating.com" :type "A" :name "fra1-02" :data "203.0.113.7")]
            (is (= "unchanged A fra1-02.stoating.com 203.0.113.7" (last (messages result))))
            (is (= 1 (- (count (:requests @c)) before)))))
        (testing "set: updated when it holds another (the staging flip)"
          (let [result (ocean/record-set :domain "stoating.com" :type "A" :name "staging" :data "203.0.113.7" :ttl 60)]
            (is (= "updated A staging.stoating.com 203.0.113.7 (was 198.51.100.2)" (last (messages result))))
            (is (= [{:data "203.0.113.7" :ttl 60}]
                   (->> (get-in @c [:records "stoating.com"])
                        (filter (fn [r] (= "staging" (:name r))))
                        (map (fn [r] (select-keys r [:data :ttl]))))))))
        (testing "set refuses to pick one of several"
          (swap! c update-in [:records "stoating.com"] conj {:id 999 :type "A" :name "staging" :data "x" :ttl 300})
          (is (= "2 A records named staging.stoating.com: set expects at most one; delete the extra ones first"
                 (message (ocean/record-set :domain "stoating.com" :type "A" :name "staging" :data "y")))))
        (testing "delete: its id"
          (is (= 999 (:value (ocean/record-delete :domain "stoating.com" :id 999))))
          (is (= 1 (count (:value (ocean/records :domain "stoating.com" :type "A" :name "staging"))))))))))

(deftest api
  (let [c (cloud)]
    (fake/with-digitalocean c
      (fn []
        (is (= "active" (get-in (:value (ocean/api :path "/v2/account")) [:account :status])))
        (is (= "x" (get-in (:value (ocean/api :path "/v2/droplets" :method "POST" :body "{\"name\":\"x\"}"))
                           [:droplet :name])))
        (is (str/starts-with? (message (ocean/api :path "v2/account")) "digitalocean: the path must start with /"))))))
