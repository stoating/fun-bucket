(ns fun-bucket.-base.secret.impl.sources
  "Reading a secret from each source. Only a marked secret leaves this
   namespace: the functions that hold the raw text are {:trace false}."
  (:require [bucket :as b]
            [bucket.core.type :as type]
            [bucket.log.secret :as secret]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [fun-bucket.-base.input.core :as input]
            [fun-bucket.-base.secret.impl.windows :as windows]))

(defn shell-out
  "Runs `command`; tests replace it. Kept out of traces: stdout is the secret."
  {:trace false}
  [command {:keys [in env]}]
  (apply shell/sh (concat command
                          (when in [:in in])
                          (when env [:env (merge (into {} (System/getenv)) env)]))))

(defn- failure-message [command exit err]
  (str (first command) " exited with " exit
       (when-not (str/blank? err) (str ": " (str/trim err)))))

(defn- read-secret
  "{:secret marked} from `command`'s stdout, picked out by `pick`, or {:failure message}."
  {:trace false}
  [command options pick]
  (let [[result failure] (type/attempt (fn [] (shell-out command options)))]
    (cond
      failure
      {:failure (str (first command) " could not be run (is it installed and on PATH?): " (ex-message failure))}

      (not (zero? (:exit result)))
      {:failure (failure-message command (:exit result) (:err result))}

      :else
      (let [text (pick (:out result))]
        (if (str/blank? text)
          {:failure (str (first command) " found the entry, but it is empty")}
          {:secret (secret/mark text)})))))

(defn- as-bucket [{:keys [secret failure]}]
  (if failure
    (b/fail (b/grab nil) failure)
    (b/grab secret)))

(defn from-env
  [variable]
  (if-let [value (input/environment variable)]
    (b/grab (secret/mark value))
    (b/fail (b/grab nil) (str variable " is not set"))))

(defn- credential-request [key]
  (if (str/includes? key "://")
    (str "url=" key "\n\n")
    (str "protocol=https\nhost=" key "\n\n")))

(defn- password-line
  {:trace false}
  [out]
  (some (fn [line] (when (str/starts-with? line "password=") (subs line (count "password="))))
        (str/split-lines out)))

(def ^:private prompt-free
  "No terminal prompt, no askpass window (empty GIT_ASKPASS wins over
   core.askPass and SSH_ASKPASS), no Git Credential Manager dialog."
  {"GIT_TERMINAL_PROMPT" "0"
   "GIT_ASKPASS" ""
   "SSH_ASKPASS" ""
   "GCM_INTERACTIVE" "never"})

(defn from-git-credential
  [key]
  (as-bucket (read-secret ["git" "credential" "fill"]
                          {:in (credential-request key) :env prompt-free}
                          password-line)))

(defn- keyring-message
  "secret-tool says nothing when there is no such entry."
  [key {:keys [failure] :as result}]
  (if (= failure "secret-tool exited with 1")
    {:failure (str "no keyring entry with service " key)}
    result))

(defn from-keyring
  [key]
  (->> (read-secret ["secret-tool" "lookup" "service" key] {} str/trim-newline)
       (keyring-message key)
       as-bucket))

(defn from-keychain
  [key]
  (as-bucket (read-secret ["security" "find-generic-password" "-s" key "-w"] {} str/trim-newline)))

(defn from-windows
  [key]
  (as-bucket (read-secret ["powershell.exe" "-NoProfile" "-NonInteractive" "-Command" "-"]
                          {:in (windows/script key)}
                          str/trim-newline)))
