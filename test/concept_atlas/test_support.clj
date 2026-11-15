(ns concept-atlas.test-support
  "Shared by the unit tests: a throwaway root with maps in it, and the reader's
  side of the loop written the way html-channel's server writes it."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [concept-atlas.channel :as channel]
            [concept-atlas.example :as example]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.patch :as patch]))

(def now "2026-11-15T12:00:00Z")

(defn temp-root [] (str (fs/create-temp-dir {:prefix "concept-atlas-test-"})))

(defn new-map!
  "An empty map `slug` under `root`, without its viewer. Returns its directory."
  [root slug]
  (let [dir (channel/map-dir root slug)]
    (fs/create-dirs dir)
    (map-file/write-atlas! dir (map-file/empty-atlas {:concept "Test"}))
    dir))

(defn example-map!
  "The example map as `slug` under `root`. Returns its directory."
  [root slug]
  (let [dir (new-map! root slug)]
    (map-file/write-atlas! dir (example/build))
    dir))

(def ctx {:request-of (constantly nil) :now now})

(defn applied
  "`atlas` after `ops`, with its version raised as map-file/update! would. Throws when refused."
  [atlas ops]
  (let [{changed :atlas :keys [problems]} (patch/apply-ops atlas ops ctx)]
    (when (seq problems) (throw (ex-info "refused" {:problems problems})))
    (update changed "version" inc)))

(defn node-op [id & {:as fields}]
  {"op" "addNode" "id" id
   "node" (merge {"title" (str "Node " id) "gist" (str "Gist of " id) "edgeType" (if (= "r" id) "root" "part-of")}
                 (update-keys fields name))})

(def small-atlas
  "A root with two children, version 1."
  (applied (map-file/empty-atlas {:concept "Test"}) [(node-op "r") (node-op "r.1") (node-op "r.2")]))

(defn record!
  "Appends one reader entry to the map's decisions file, as html-channel's server does."
  [root slug id value]
  (spit (fs/file (channel/map-dir root slug) "decisions.jsonl")
        (str (json/generate-string {:page channel/page :session (str channel/session-prefix slug) :rev 1
                                    :id id :value value :at (str (java.time.Instant/now))})
             "\n")
        :append true))

(defn send-request!
  "Records `request` the way the viewer does: the request under `id`, then `id` as a Deeper target."
  [root slug id request]
  (record! root slug id request)
  (record! root slug "deeper" id))
