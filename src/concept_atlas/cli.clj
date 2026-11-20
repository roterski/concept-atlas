(ns concept-atlas.cli
  "concept-atlas new|apply|wait|pending|open|list|check|guide|version"
  (:require [babashka.cli :as cli]
            [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [concept-atlas.channel :as channel]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.patch :as patch]
            [concept-atlas.requests :as requests]
            [concept-atlas.rules :as rules]
            [concept-atlas.viewer :as viewer]
            [concept-atlas.wait :as wait]))

(def version "0.1.0")

(def usage
  "concept-atlas — concept maps an agent builds and a reader explores, served by html-channel

  new <slug> --concept C [--audience A] [--goal G]   create an empty map with its viewer; print {dir, url}
  apply <slug> <patch.json>                          check a patch and merge it into the map; exit 1 if refused
  wait <slug> [--idle 1800]                          block until the reader has a request, then print the open
                                                     requests with their context. Run it in the background:
                                                     its exit wakes the agent. status: requests|end|idle
  pending <slug>                                     print what wait would, without blocking
  open <slug> [--upgrade]                            print the map's url and a digest of it, for a new conversation;
                                                     --upgrade replaces the map's viewer with the installed one
  list                                               print every map under the root
  check <slug>                                       run every content rule over the whole map; exit 1 on a problem
  guide                                              print ATLAS.md, the instructions for building and growing a map
  version

  --root defaults to $HTML_CHANNEL_ROOT, else ai/html-channel; relative to $CLAUDE_PROJECT_DIR, else the cwd
  --port defaults to $HTML_CHANNEL_PORT, else 8787")

(def spec {:coerce {:port :long :idle :long :upgrade :boolean :concept :string :audience :string :goal :string}
           :alias {:p :port :r :root}})

(defn- print-json [data] (println (json/generate-string data {:pretty true})))

(defn- slug! [cmd slug]
  (or slug (throw (ex-info (str "usage: concept-atlas " cmd " <slug>") {}))))

(defn- header
  "What every command about one map prints first."
  [root slug port atlas]
  {"slug" slug
   "url" (channel/page-url root slug port)
   "version" (get atlas "version")
   "mapStatus" (get atlas "status")})

(defn- new-map [slug {:keys [root port concept] :as opts}]
  (slug! "new" slug)
  (when (str/blank? concept)
    (throw (ex-info "usage: concept-atlas new <slug> --concept \"…\" [--audience \"…\"] [--goal \"…\"]; the concept can't be empty" {})))
  (channel/require-html-channel!)
  (let [root (channel/root-from root)
        dir (channel/map-dir root slug)]
    (when (fs/exists? dir)
      (throw (ex-info (str "a map named " slug " already exists at " dir "; open it with `concept-atlas open " slug "`") {})))
    (fs/create-dirs dir)
    (viewer/install! dir)
    (let [atlas (map-file/empty-atlas opts)]
      (map-file/write-atlas! dir atlas)
      (print-json (assoc (header root slug port atlas) "dir" (str (fs/canonicalize dir)))))))

(defn- read-patch
  "[ops nil], or [nil problem-text] when `file` is missing or isn't JSON."
  [file]
  (cond
    (nil? file) [nil "usage: concept-atlas apply <slug> <patch.json>"]
    (not (fs/regular-file? file)) [nil (str "no patch file at " file)]
    :else (try [(json/parse-string (slurp (fs/file file))) nil]
               (catch Exception e [nil (str file " is not valid JSON: " (ex-message e))]))))

(defn- apply-patch
  "Exit 0 and {applied: true} when the patch is in the map; exit 1 and
  {applied: false, problems} when it was refused, with map.json untouched."
  [slug file {:keys [root port]}]
  (slug! "apply" slug)
  (let [root (channel/root-from root)
        dir (channel/map-dir root slug)
        [ops unreadable] (read-patch file)
        _ (map-file/read-atlas dir)     ; a missing map is the caller's error, not the patch's
        {:keys [atlas problems warnings]}
        (if unreadable
          {:problems [{"op" nil "text" unreadable}] :warnings []}
          (let [entries (vec (channel/reader-entries root slug))]
            (map-file/update! dir #(patch/apply-ops % ops {:request-of (partial requests/request-of entries)
                                                           :now (str (java.time.Instant/now))}))))]
    (if atlas
      (print-json (assoc (header root slug port atlas) "applied" true "warnings" warnings))
      (do (print-json {"slug" slug "applied" false "problems" problems "warnings" warnings})
          (System/exit 1)))))

(defn- print-report [root slug port report]
  (print-json (merge (header root slug port (map-file/read-atlas (channel/map-dir root slug))) report)))

(defn- wait-for-requests [slug {:keys [root port idle]}]
  (slug! "wait" slug)
  (let [root (channel/root-from root)]
    (print-report root slug port (wait/await-requests root slug (cond-> {} idle (assoc :idle-s idle))))))

(defn- pending [slug {:keys [root port]}]
  (slug! "pending" slug)
  (let [root (channel/root-from root)
        atlas (map-file/read-atlas (channel/map-dir root slug))]
    (print-report root slug port (requests/report atlas (channel/reader-entries root slug)))))

(defn- open-map [slug {:keys [root port upgrade]}]
  (slug! "open" slug)
  (let [root (channel/root-from root)
        dir (channel/map-dir root slug)
        atlas (map-file/read-atlas dir)]
    (when upgrade (viewer/install! dir))
    (print-json (merge (header root slug port atlas)
                       (requests/digest atlas)
                       {"openRequests" (requests/open-requests atlas (channel/reader-entries root slug))}))))

(defn- list-maps [{:keys [root port]}]
  (let [root (channel/root-from root)]
    ;; one unreadable map is reported in its place, and doesn't hide the others
    (print-json (vec (for [slug (channel/slugs root)]
                       (try
                         (let [atlas (map-file/read-atlas (channel/map-dir root slug))]
                           (merge (header root slug port atlas)
                                  {"concept" (get atlas "concept")
                                   "nodes" (count (get atlas "nodes"))
                                   "openRequests" (count (requests/open-requests atlas (channel/reader-entries root slug)))}))
                         (catch clojure.lang.ExceptionInfo e
                           {"slug" slug "url" (channel/page-url root slug port) "error" (ex-message e)})))))))

(defn- check-map [slug {:keys [root]}]
  (slug! "check" slug)
  (let [findings (rules/atlas-findings (map-file/read-atlas (channel/map-dir (channel/root-from root) slug)))
        of (fn [level] (vec (for [f findings :when (= level (:level f))] {"node" (:node f) "text" (:text f)})))]
    (print-json {"slug" slug "problems" (of :refuse) "warnings" (of :warn)})
    (when (seq (of :refuse)) (System/exit 1))))

(defn guide-text [] (slurp (io/resource "concept_atlas/ATLAS.md")))

(defn- describe
  "One line saying what went wrong, for an error no command anticipated."
  [e]
  ;; by name: babashka doesn't expose every java.nio exception class
  (let [kind (.getSimpleName (class e))]
    (case kind
      "AccessDeniedException" (str "permission denied: " (ex-message e))
      "NoSuchFileException" (str "no such file: " (ex-message e))
      (str kind ": " (ex-message e)))))

(defn -main
  "Post: every failure is one line on stderr and exit 1, never a stack trace:
  the agent reads this output, and acts on a sentence, not on a trace."
  [& args]
  (let [[cmd & more] args]
    (try
      (let [{:keys [opts args]} (cli/parse-args more spec)]
        (case cmd
          "new" (new-map (first args) opts)
          "apply" (apply-patch (first args) (second args) opts)
          "wait" (wait-for-requests (first args) opts)
          "pending" (pending (first args) opts)
          "open" (open-map (first args) opts)
          "list" (list-maps opts)
          "check" (check-map (first args) opts)
          "guide" (print (guide-text))
          "version" (println "concept-atlas" version)
          (do (println usage) (System/exit (if cmd 1 0)))))
      (flush)
      (catch clojure.lang.ExceptionInfo e
        (binding [*out* *err*] (println (ex-message e)))
        (System/exit 1))
      (catch Exception e
        (binding [*out* *err*] (println (str "concept-atlas: " (describe e))))
        (System/exit 1)))))
