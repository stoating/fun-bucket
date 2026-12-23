(ns fun-bucket.github.impl.issues
  "Issues."
  (:require [bucket :as b]
            [bucket.log :as log]
            [clojure.string :as str]
            [fun-bucket.-base.types.core :as t]
            [fun-bucket.github.impl.client :as client]
            [fun-bucket.github.impl.settings :as settings]
            [fun-bucket.github.impl.types :as types]))

(defn- issue-body
  {:malli/schema [:=> [:cat types/IssueOptions] :map]}
  [{:keys [title body labels assignees]}]
  (cond-> {:title title}
    (some? body)      (assoc :body body)
    (seq labels)      (assoc :labels (vec labels))
    (seq assignees)   (assoc :assignees (vec assignees))))

(defn- opened
  {:malli/schema [:=> [:cat :map] types/Issue]}
  [issue]
  {:number (:number issue)
   :title (:title issue)
   :state (:state issue)
   :url (:html_url issue)})

(defn- problems
  {:malli/schema [:=> [:cat [:maybe :string] [:maybe :string] [:maybe t/Secret]] [:vector :string]]}
  [repo title token]
  (cond-> []
    (not (settings/repo-name? repo)) (conj (str "github issue create: give the repository as owner/name"
                                                " (:repo, or GITHUB_REPOSITORY)"
                                                (when repo (str "; got " repo))))
    (str/blank? title)               (conj "github issue create: give a :title")
    (nil? token)                     (conj (str "github issue create: no token: set GITHUB_TOKEN,"
                                                " or read one with --credential-source source:key"))))

(defn create
  {:malli/schema [:=> [:cat types/IssueOptions] (t/bucket-of types/Issue)]}
  [options]
  (let [repo (settings/repo options)
        found (problems repo (:title options) (settings/token options))]
    (if (seq found)
      (apply b/fail (b/grab nil) found)
      (b/pass (client/request :post (str "/repos/" repo "/issues")
                              (assoc (select-keys options [:token :api-url])
                                     :body (issue-body options)))
              (fn [issue]
                (-> (b/grab (opened issue))
                    (log/info (str "opened issue #" (:number issue) ": " (:html_url issue)))))))))
