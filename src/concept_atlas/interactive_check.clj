(ns concept-atlas.interactive-check
  "Drives every interactive view of a map in headless Chrome: an
  instrument's controls are moved until one changes it, and an instrument that
  none of them changes is reported as inert.

  html-channel's own check does the browser work. It gets a page that opens
  every view in a frame as the viewer does, and passes on what each frame reports.
  The page lives in a root of its own, so the map's directory isn't touched."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [cheshire.core :as json]
            [clojure.string :as str]
            [concept-atlas.channel :as channel]))

(def ms-per-instrument 1500)
(def start-ms 4000)

(defn- time-for
  "Virtual time for one view: it starts, then the probe drives each instrument."
  [html]
  (+ start-ms (* ms-per-instrument (count (re-seq #"\bdata-instrument\s*=" html)))))

(defn- page
  "The page that opens the view `file` of the node `node`. A view that hasn't
  reported `probed` when `within-ms` have passed is itself a finding."
  [node file within-ms]
  (str "<!doctype html>\n<html lang=\"en\"><head><meta charset=\"utf-8\"><title>" node "</title>\n"
       "<script src=\"/_kit/boot.js\"></script></head><body>\n"
       "<iframe sandbox=\"allow-scripts\" src=\"" file "?_check=frame\" style=\"width:860px;height:1500px;border:0\"></iframe>\n"
       "<script>\n"
       "  let probed = false;\n"
       "  addEventListener(\"message\", e => {\n"
       "    if (e.source !== document.querySelector(\"iframe\").contentWindow) return;\n"
       "    if (e.data.hcFrame === \"ready\") e.source.postMessage({hcFrame: \"host\", hidden: false, state: null}, \"*\");\n"
       "    if (e.data.hcFrame === \"error\") htmlChannel.reportError(e.data.kind, e.data.message);\n"
       "    if (e.data.hcFrame === \"probed\") probed = true;\n"
       "  });\n"
       "  setTimeout(() => { if (!probed) htmlChannel.reportError(\"unprobed\", \"the view didn't start (is an older html-channel server still running?), or its controls "
       "couldn't all be tried in time\"); }, " within-ms ");\n"
       "</script></body></html>\n"))

(defn- run-check
  "html-channel's report on one view, or {:failed text}."
  [root session page-name port probe-ms]
  (let [{:keys [out err exit]}
        (apply p/shell {:out :string :err :string :continue true}
               (cond-> ["html-channel" "check" (str session "/" page-name) "--root" (str root) "--probe-ms" (str probe-ms)]
                 port (conj "--port" (str port))))]
    (if (zero? exit)
      (json/parse-string out true)
      {:failed (str/trim err)})))

(defn check
  "{:problems [{\"node\" \"text\"}] :unchecked [node-id]} for `files`, a map of
  node id to file name under `dir`. A node is unchecked when there was no
  browser to try its view in: that is not the same as having no problem."
  [dir files port]
  (let [root (channel/check-root)
        session (str "check-" (subs (str (random-uuid)) 0 8))
        session-dir (fs/path root session)]
    (try
      (fs/create-dirs (fs/path session-dir "interactive"))
      (reduce
       (fn [found [i [node file]]]
         (if-not (fs/regular-file? (fs/path dir file))
           (update found :problems conj {"node" node "text" (str "interactive: its file is missing: " file)})
           (let [_ (fs/copy (fs/path dir file) (fs/path session-dir file))
                 within-ms (time-for (slurp (fs/file dir file)))
                 page-name (str "view-" i)
                 _ (spit (fs/file session-dir (str page-name ".html")) (page node file within-ms))
                 {:keys [chrome errors failed]} (run-check root session page-name port within-ms)]
             (cond
               failed (update found :problems conj {"node" node "text" (str "interactive: the check failed: " failed)})
               (not chrome) (update found :unchecked conj node)
               :else (update found :problems into
                             (for [{:keys [kind message]} errors]
                               {"node" node "text" (str "interactive: " kind ": " message)}))))))
       {:problems [] :unchecked []}
       (map-indexed vector files))
      (finally (fs/delete-tree session-dir)))))
