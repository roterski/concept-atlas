(ns concept-atlas.interactive
  "A node's `interactive` view: markup and script the reader drives, kept in a
  file of its own and shown by the viewer in a sandboxed frame.

  A patch carries the view as a body, like any other. `stored` turns the body
  into a file `interactive/<node>-<version>.html` next to map.json, and leaves
  only its name in the map. A name is never written twice, so a frame already
  open keeps showing what the reader started with.

  Invariant: the file can load only html-channel's kit and the pinned CDN, and
  can connect to nothing. Its own policy says so, and the viewer's sandbox keeps
  it from the page, the map and the reader's answers."
  (:require [clojure.string :as str]))

(def policy
  "'self' reaches only /_kit/ in practice: the frame's origin is opaque, and
  html-channel lets such a frame read nothing else."
  (str "default-src 'none'; script-src 'self' 'unsafe-inline' 'unsafe-eval' https://cdn.jsdelivr.net; "
       "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; font-src data: https://cdn.jsdelivr.net; "
       "img-src data: blob:; media-src data: blob:"))

(defn- escaped [s]
  (-> (str s) (str/replace "&" "&amp;") (str/replace "<" "&lt;") (str/replace "\"" "&quot;")))

(defn document
  "The page a frame loads for the view `body` of a node titled `title`."
  [title body]
  (let [libs (distinct (map second (re-seq #"(?i)\bdata-viz\s*=\s*[\"']?([a-z-]+)" body)))]
    (str "<!doctype html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n"
         "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
         "<meta http-equiv=\"Content-Security-Policy\" content=\"" policy "\">\n"
         (when (seq libs) (str "<meta name=\"hc-libs\" content=\"" (str/join " " libs) "\">\n"))
         "<title>" (escaped title) "</title>\n"
         "<link rel=\"stylesheet\" href=\"/_kit/decide.css\">\n"
         "<script src=\"/_kit/frame.js\"></script>\n</head>\n<body>\n"
         body
         "\n<script type=\"module\" src=\"/_kit/frame.mjs\"></script>\n</body>\n</html>\n")))

(defn files-of
  "{node-id file} for each node of `atlas` whose interactive view is stored."
  [atlas]
  (into (sorted-map)
        (for [[id node] (get atlas "nodes")
              :let [file (get-in node ["representations" "interactive" "file"])]
              :when file]
          [id file])))

(defn stored
  "[atlas' files]: `atlas` with each interactive body replaced by a file name,
  and {name content} to write next to map.json. `version` is the version the
  map is about to have."
  [atlas version]
  (reduce (fn [[a files] [id node]]
            (if-let [body (get-in node ["representations" "interactive" "body"])]
              (let [file (str "interactive/" id "-" version ".html")]
                [(assoc-in a ["nodes" id "representations" "interactive"] {"status" "ready" "file" file})
                 (assoc files file (document (get node "title") body))])
              [a files]))
          [atlas {}]
          (get atlas "nodes")))
