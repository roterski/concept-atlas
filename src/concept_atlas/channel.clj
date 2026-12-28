(ns concept-atlas.channel
  "Everything concept-atlas knows about html-channel, and the only namespace
  that requires its code.

  html-channel is used as a library pinned to a commit (bb.edn). Its store and
  registry are not a documented interface, so every use of them is here: if a
  release changes them, this file is what changes.

  A map is one html-channel session, `atlas-<slug>`, holding one page, `atlas`.
  The reader's requests are that page's decisions."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [clojure.string :as str]
            [clojure.walk :as walk]
            [html-channel.registry :as registry]
            [html-channel.server :as server]
            [html-channel.store :as store]))

(def page "atlas")

(def session-prefix "atlas-")

;; a session name holds at most 64 characters, 6 of them the prefix
(def slug-re #"[a-z0-9][a-z0-9-]{0,57}")

(def min-html-channel [1 3 0])

(defn root-from
  "The html-channel root: `opt`, else $HTML_CHANNEL_ROOT, else <project>/ai/html-channel."
  [opt]
  (store/root-from opt))

(defn map-dir
  "Where the map `slug` lives under `root`. Pre: `slug` matches `slug-re`; else throws."
  [root slug]
  (when-not (and (string? slug) (re-matches slug-re slug))
    (throw (ex-info (str "a map's slug must match " slug-re ", got " (pr-str slug)) {})))
  (store/session-dir root (str session-prefix slug)))

(defn slugs
  "Every slug under `root` whose directory holds a map.json, sorted."
  [root]
  (sort (for [d (when (fs/directory? root) (fs/list-dir root))
              :let [n (str (fs/file-name d))]
              :when (and (str/starts-with? n session-prefix)
                         (re-matches slug-re (subs n (count session-prefix)))
                         (fs/regular-file? (fs/path d "map.json")))]
          (subs n (count session-prefix)))))

(defn page-url
  "The viewer's URL for `slug`. Registers `root` with html-channel, so whichever
  process serves pages serves this map too."
  [root slug port]
  (str "http://127.0.0.1:" (server/port-from port) "/" (registry/register! root) "/"
       session-prefix slug "/" page ".html"))

(defn reader-entries
  "What the reader recorded on the map's page, oldest first, as
  {\"id\" \"value\" \"at\"} with string keys throughout."
  [root slug]
  (for [e (store/entries root (str session-prefix slug))
        :when (and (= page (:page e)) (string? (:id e)))]
    {"id" (:id e) "value" (walk/stringify-keys (:value e)) "at" (:at e)}))

(defn page-errors
  "What failed on the map's page while the reader used it, as {\"source\"
  \"message\"}, each once. An interactive view's errors have its file as source."
  [root slug]
  (let [session (str session-prefix slug)]
    (for [{:keys [kind message source]} (store/errors root session page (store/current-rev! root session page))
          :when source]
      {"source" source "message" (str kind ": " message)})))

(defn check-root
  "The html-channel root that holds check pages while a check runs, outside every project."
  []
  (str (fs/path (registry/state-dir) "concept-atlas-check")))

(defn- version-vec [s]
  (mapv parse-long (take 3 (re-seq #"\d+" (str s)))))

(defn installed-version
  "The version the `html-channel` command on PATH reports, as [major minor patch]; nil when there is none."
  []
  (when (fs/which "html-channel")
    (let [v (version-vec (:out (p/shell {:out :string :err :string :continue true} "html-channel" "version")))]
      (when (= 3 (count v)) v))))

(defn require-html-channel!
  "Throws unless the `html-channel` command is installed at `min-html-channel` or newer:
  it is what serves the map and stores the reader's requests."
  []
  (let [v (installed-version)
        need (str/join "." min-html-channel)]
    (cond
      (nil? v)
      (throw (ex-info (str "concept-atlas needs html-channel " need " or newer, and found none on PATH.\n"
                           "Install it with: bbin install io.github.roterski/html-channel") {}))
      (neg? (compare v min-html-channel))
      (throw (ex-info (str "concept-atlas needs html-channel " need " or newer, and found " (str/join "." v) ".\n"
                           "Update it with: bbin install io.github.roterski/html-channel") {})))))
