(ns fun-bucket.digitalocean.impl.droplets-test
  (:require [clojure.test :refer [deftest is]]
            [fun-bucket.digitalocean.impl.droplets :as droplets]))

(deftest prefix-length
  (is (= 20 (droplets/prefix-length "255.255.240.0")))
  (is (= 24 (droplets/prefix-length "255.255.255.0")))
  (is (= 32 (droplets/prefix-length "255.255.255.255"))))

(deftest action-body
  (is (= {:type "power_off"} (droplets/action-body {:id 1 :type "power_off"})))
  (is (= {:type "resize" :size "s-1vcpu-1gb" :disk false} (droplets/action-body {:id 1 :type "resize" :size "s-1vcpu-1gb"})))
  (is (= {:type "resize" :size "s-2vcpu-4gb" :disk true}
         (droplets/action-body {:id 1 :type "resize" :size "s-2vcpu-4gb" :disk true}))))

(deftest create-body
  (is (= {:name "n" :region "fra1" :size "s" :image "i" :ssh_keys [500 "aa:bb" 7]}
         (droplets/create-body {:name "n" :region "fra1" :size "s" :image "i" :ssh-keys ["500" "aa:bb" 7]}))))
