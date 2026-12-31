(ns fun-bucket.ssh.impl.types
  "The ssh tool's types: its options (the connection's keys written out in each, for bb types:sync)."
  (:require [fun-bucket.-base.types.core :as t]))

(def RunOptions
  [:map
   [:command {:description "The remote command and its args (the remote shell reads them, joined by spaces)"}
    t/Command]
   [:in {:optional true :description "Text given to the command on stdin (may be marked secret)"} [:maybe t/Token]]
   [:host {:description "Where to: host, user@host, or a Host in ~/.ssh/config"} :string]
   [:port {:optional true :description "The SSH port (default: 22, or ssh's config)"} [:maybe t/Port]]
   [:identity {:optional true :description "The private key file to log in with"} [:maybe :string]]
   [:key {:optional true
          :description "The private key itself, best marked secret (in a temporary file only while it runs)"}
    [:maybe t/Token]]
   [:key-source {:optional true :description "Where the private key is, as \"source:key\""} [:maybe t/Reference]]
   [:host-key {:optional true
               :description "Pin the host: its public key is the only one accepted (known_hosts files are not read)"}
    [:maybe t/HostKey]]
   [:accept-new-host-key {:optional true
                          :description "Trust whatever key the host shows, kept out of your known_hosts (a host being reinstalled)"}
    t/Flag]
   [:connect-timeout {:optional true :description "Seconds to wait for the connection"} [:maybe [:int {:min 1}]]]
   [:timeout-ms {:optional true :description "Stop after this many milliseconds, failing the bucket"}
    [:maybe [:int {:min 1}]]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} t/Flag]])

(def WaitOptions
  [:map
   [:command {:optional true :description "The command that must succeed (default: true)"} [:maybe t/Command]]
   [:host {:description "Where to: host, user@host, or a Host in ~/.ssh/config"} :string]
   [:port {:optional true :description "The SSH port (default: 22, or ssh's config)"} [:maybe t/Port]]
   [:identity {:optional true :description "The private key file to log in with"} [:maybe :string]]
   [:key {:optional true
          :description "The private key itself, best marked secret (in a temporary file only while it runs)"}
    [:maybe t/Token]]
   [:key-source {:optional true :description "Where the private key is, as \"source:key\""} [:maybe t/Reference]]
   [:host-key {:optional true
               :description "Pin the host: its public key is the only one accepted (known_hosts files are not read)"}
    [:maybe t/HostKey]]
   [:accept-new-host-key {:optional true
                          :description "Trust whatever key the host shows, kept out of your known_hosts (a host being reinstalled)"}
    t/Flag]
   [:connect-timeout {:optional true :description "Seconds to wait for the connection"} [:maybe [:int {:min 1}]]]
   [:timeout-ms {:optional true :description "How long to keep trying (default: 5 minutes)"} [:maybe [:int {:min 1}]]]
   [:interval-ms {:optional true :description "How long between tries (default: 5 seconds)"} [:maybe [:int {:min 0}]]]])

(def RsyncOptions
  [:map
   [:sources {:description "Local files and folders to send (a folder/ sends what it holds)"} t/Paths]
   [:dest {:description "The remote path"} :string]
   [:delete {:optional true :description "Remove remote files the sources don't have"} t/Flag]
   [:mkpath {:optional true :description "Create the remote path's missing folders first"} t/Flag]
   [:exclude {:optional true :description "Patterns to leave out"} [:maybe t/Paths]]
   [:host {:description "Where to: host, user@host, or a Host in ~/.ssh/config"} :string]
   [:port {:optional true :description "The SSH port (default: 22, or ssh's config)"} [:maybe t/Port]]
   [:identity {:optional true :description "The private key file to log in with"} [:maybe :string]]
   [:key {:optional true
          :description "The private key itself, best marked secret (in a temporary file only while it runs)"}
    [:maybe t/Token]]
   [:key-source {:optional true :description "Where the private key is, as \"source:key\""} [:maybe t/Reference]]
   [:host-key {:optional true
               :description "Pin the host: its public key is the only one accepted (known_hosts files are not read)"}
    [:maybe t/HostKey]]
   [:accept-new-host-key {:optional true
                          :description "Trust whatever key the host shows, kept out of your known_hosts (a host being reinstalled)"}
    t/Flag]
   [:connect-timeout {:optional true :description "Seconds to wait for the connection"} [:maybe [:int {:min 1}]]]
   [:timeout-ms {:optional true :description "Stop after this many milliseconds, failing the bucket"}
    [:maybe [:int {:min 1}]]]
   [:stream {:optional true :description "Also print each line to stderr as it arrives"} t/Flag]])

(def KeyscanOptions
  [:map
   [:host {:description "The host (a user@ is ignored)"} :string]
   [:port {:optional true :description "The SSH port (default: 22)"} [:maybe t/Port]]
   [:types {:optional true :description "Key types to ask for (default: ed25519)"} [:maybe [:sequential :string]]]
   [:connect-timeout {:optional true :description "Seconds to wait for the host"} [:maybe [:int {:min 1}]]]])

(def KeygenOptions
  [:map
   [:path {:description "The private key's file (its .pub beside it); missing folders are made private (700)"} :string]
   [:type {:optional true :description "The key type (default: ed25519)"} [:maybe :string]]
   [:comment {:optional true :description "The key's comment, e.g. the host's name"} [:maybe :string]]])

(def Keypair
  "Where the new key is, and its public part as a pin (\"ssh-ed25519 AAAA...\")."
  [:map [:private :string] [:public :string] [:host-key :string]])
