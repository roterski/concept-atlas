(ns concept-atlas.map-file
  "A map on disk: <map dir>/map.json, written only here.

  In code the parsed map is called an *atlas*, to keep it apart from Clojure
  maps. It has string keys throughout, since node ids and glossary terms are
  its keys.

  Invariants:
  - a reader of map.json always gets a whole, valid JSON document: every write
    goes to a temp file first and is moved into place atomically;
  - writers are serialized by <map dir>/map.lock, across processes;
  - `version` rises by exactly one per `update!` that changes the atlas;
  - version.json, which holds only the version, is written after map.json, and a
    file the map names before it: whoever reads one finds what it points to."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.string :as str]
            [clojure.walk :as walk]
            [concept-atlas.interactive :as interactive])
  (:import [java.nio.file Files FileAlreadyExistsException]
           [java.nio.file.attribute FileAttribute]))

(defn file [dir] (fs/path dir "map.json"))

(defn- lock-file [dir] (fs/path dir "map.lock"))

(defn version-file [dir] (fs/path dir "version.json"))

(defn exists? [dir] (fs/regular-file? (file dir)))

(defn empty-atlas [{:keys [concept audience goal]}]
  {"concept" (or concept "") "audience" (or audience "") "goal" (or goal "")
   "version" 0 "status" "filling" "root" nil
   "glossary" {} "nodes" {} "resolved" {}})

(defn read-atlas
  "The atlas in `dir`.
  Pre: map.json exists and holds a map; otherwise throws one line naming the file."
  [dir]
  (let [f (file dir)]
    (when-not (exists? dir)
      (throw (ex-info (str "no map at " f "; create it with `concept-atlas new`") {})))
    (let [atlas (try (json/parse-string (slurp (fs/file f)))
                     (catch Exception e
                       (throw (ex-info (str f " is not valid JSON (" (first (str/split-lines (str (ex-message e))))
                                            "); restore it from git") {}))))]
      (when-not (and (map? atlas) (integer? (get atlas "version"))
                     (map? (get atlas "nodes")) (map? (get atlas "resolved")))
        (throw (ex-info (str f " is not a concept-atlas map: it needs an integer version, and nodes and resolved objects") {})))
      atlas)))

(defn- sorted
  "`atlas` with every JSON object's keys sorted, so map.json diffs stay small."
  [atlas]
  (walk/postwalk #(if (map? %) (into (sorted-map) %) %) atlas))

(defn- replace!
  "Writes `text` to `f` in one atomic move."
  [f text]
  (fs/create-dirs (fs/parent f))
  (let [tmp (fs/create-temp-file {:dir (fs/parent f) :prefix ".map-" :suffix ".tmp"})]
    (spit (fs/file tmp) text)
    (fs/move tmp f {:replace-existing true :atomic-move true})))

(defn write-atlas!
  "Replaces map.json, then version.json. Pre: the caller holds the lock, or the map is new."
  [dir atlas]
  (replace! (file dir) (json/generate-string (sorted atlas) {:pretty true}))
  (replace! (version-file dir) (json/generate-string {"version" (get atlas "version")})))

(def ^:private lock-retry-ms 20)
(def ^:private lock-stale-ms 30000)
(def ^:private lock-timeout-ms 60000)

(defn- acquire-lock!
  "Creates the lock file, waiting for another writer to remove theirs.
  A lock older than `lock-stale-ms` belongs to a writer that died, and is taken over."
  [dir]
  (let [f (lock-file dir)
        deadline (+ (System/currentTimeMillis) lock-timeout-ms)]
    (loop []
      (when-not (try (Files/createFile f (make-array FileAttribute 0)) true
                     (catch FileAlreadyExistsException _ false))
        (when (> (System/currentTimeMillis) deadline)
          (throw (ex-info (str "couldn't lock " f " within " (quot lock-timeout-ms 1000) " s") {})))
        (when (try (> (- (System/currentTimeMillis) (.toMillis (fs/last-modified-time f))) lock-stale-ms)
                   (catch Exception _ false))
          (fs/delete-if-exists f))
        (Thread/sleep lock-retry-ms)
        (recur)))))

(defn update!
  "Runs `(f atlas)` on the atlas in `dir` while holding the lock.
  `f` returns a map with :atlas (the changed atlas, or nil to change nothing)
  plus anything else for the caller.
  Post: when :atlas is non-nil it is written with `version` one higher than
  the atlas `f` received, each interactive body in it moved to a file of its
  own, and the returned :atlas is what was written."
  [dir f]
  (acquire-lock! dir)
  (try
    (let [before (read-atlas dir)
          result (f before)]
      (if-let [changed (:atlas result)]
        (let [version (inc (get before "version"))
              [slim files] (interactive/stored changed version)
              written (assoc slim "version" version)]
          (doseq [[file text] files] (replace! (fs/path dir file) text))
          (write-atlas! dir written)
          (assoc result :atlas written))
        result))
    (finally (fs/delete-if-exists (lock-file dir)))))
