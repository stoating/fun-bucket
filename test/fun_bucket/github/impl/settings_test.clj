(ns fun-bucket.github.impl.settings-test
  (:require [bucket.log.secret :as secret]
            [clojure.test :refer [deftest is testing]]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.github.impl.settings :as settings]))

(deftest token
  (with-redefs [input/environment (fn [name] (get {"GITHUB_TOKEN" "from-env"} name))]
    (testing "marked secret, whether given or from the environment"
      (is (= "<redacted>" (pr-str (settings/token {}))))
      (is (= "from-env" (secret/reveal (settings/token {}))))
      (is (= "given" (secret/reveal (settings/token {:token "given"}))))
      (is (= "given" (secret/reveal (settings/token {:token (secret/mark "given")}))))))
  (with-redefs [input/environment (constantly nil)]
    (is (nil? (settings/token {})))))

(deftest api-url
  (with-redefs [input/environment (constantly nil)]
    (is (= "https://api.github.com" (settings/api-url {})))
    (is (= "https://x" (settings/api-url {:api-url "https://x/"}))))
  (with-redefs [input/environment (fn [name] (get {"GITHUB_API_URL" "https://ghe.example/api/v3/"} name))]
    (is (= "https://ghe.example/api/v3" (settings/api-url {})))))

(deftest repo-name?
  (is (settings/repo-name? "o/r"))
  (is (not (settings/repo-name? "o")))
  (is (not (settings/repo-name? "o/r/x")))
  (is (not (settings/repo-name? nil))))

(deftest repo
  (with-redefs [input/environment (fn [name] (get {"GITHUB_REPOSITORY" "env/repo"} name))]
    (is (= "given/repo" (settings/repo {:repo "given/repo"})))
    (is (= "env/repo" (settings/repo {})))))

