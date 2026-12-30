(ns concept-atlas.requests
  "The reader's requests, read against a map. Pure: no files.

  The viewer records a request in two steps (see viewer/src/atlas/requests.cljs):
    1. the request itself under its own id:  req-…  {type, node, kind?, text?}
    2. that id as a Deeper target:           deeper = \"req-…\"
  A round is a target whose value lists member requests: {type: \"round\", requests: [ids]}.
  Finish is a target of type \"end\".

  A request is *open* while its id is absent from the atlas's `resolved`. The
  atlas is therefore the only cursor: nothing depends on when a wait started,
  or on which conversation is asking."
  (:require [clojure.string :as str]
            [concept-atlas.rules :as rules]))

(def served-types #{"expand" "rerepresent" "question" "flag" "end"})

(defn latest-entries
  "{id entry} from reader entries: the last entry per id wins."
  [entries]
  (reduce (fn [m e] (assoc m (get e "id") e)) {} entries))

(defn request-of
  "The request the reader recorded under `id`, or nil when there is none."
  [entries id]
  (let [v (get-in (latest-entries entries) [id "value"])]
    (when (and (map? v) (served-types (get v "type"))) v)))

(defn- targets
  "Deeper targets in the order first requested, once each."
  [entries]
  (distinct (for [e entries :when (and (= "deeper" (get e "id")) (string? (get e "value")))] (get e "value"))))

(defn open-requests
  "Every request the reader sent that `atlas` has not resolved, oldest first, as
  {\"id\" \"type\" \"node\" \"kind\" \"text\" \"settings\" \"at\"}. A round contributes its members."
  [atlas entries]
  (let [latest (latest-entries entries)
        member-ids (fn [target]
                     (let [v (get-in latest [target "value"])]
                       (if (= "round" (get v "type")) (filter string? (get v "requests")) [target])))]
    (vec (for [id (distinct (mapcat member-ids (targets entries)))
               :let [{:strs [value at]} (get latest id)]
               :when (and (map? value)
                          (served-types (get value "type"))
                          (not (contains? (get atlas "resolved") id)))]
           (merge {"id" id "at" at} (select-keys value ["type" "node" "kind" "text" "settings"]))))))

(defn- brief [atlas id]
  (let [{:strs [title gist summary]} (get-in atlas ["nodes" id])]
    {"id" id "title" title "gist" gist "filled" (some? summary)}))

(defn- path-to
  "Node ids from the root down to `id`."
  [id]
  (reverse (take-while some? (iterate rules/parent-id id))))

(defn context
  "What an agent needs to answer `request` without the whole map: the path from
  the root as gists, the node's summary, the representation the request is
  anchored to, the file of its interactive view when it has one, and the gists
  of its siblings and children.
  nil when the request names no node, or one the atlas doesn't hold."
  [atlas {:strs [node kind]}]
  (when-let [n (and (string? node) (get-in atlas ["nodes" node]))]
    (let [parent (rules/parent-id node)
          interactive-file (get-in n ["representations" "interactive" "file"])]
      (cond-> {"path" (mapv #(brief atlas %) (path-to node))
               "summary" (get n "summary")
               "kinds" (vec (sort (keys (get n "representations"))))
               "siblings" (mapv #(brief atlas %) (remove #{node} (get-in atlas ["nodes" parent "children"])))
               "children" (mapv #(brief atlas %) (get n "children"))}
        interactive-file (assoc "interactiveFile" interactive-file)
        (get-in n ["representations" kind]) (assoc "representation" (assoc (get-in n ["representations" kind]) "kind" kind))))))

(defn report
  "What `wait` and `pending` print for the atlas and the reader's entries:
  {\"status\" \"requests\" \"glossary\"}, where status is
    \"end\"       the reader clicked Finish
    \"requests\"  at least one request is open and may be served now
    \"idle\"      neither
  While the atlas is `filling`, only an end request counts: the others stay
  queued until it is `ready`."
  [atlas entries]
  (let [open (open-requests atlas entries)
        ending? (some #(= "end" (get % "type")) open)
        servable (if (= "filling" (get atlas "status")) (filterv #(= "end" (get % "type")) open) open)]
    {"status" (cond ending? "end" (seq servable) "requests" :else "idle")
     "glossary" (get atlas "glossary")
     "requests" (mapv #(if-let [c (context atlas %)] (assoc % "context" c) %) servable)}))

(defn digest
  "The map in a form an agent can read in one go: its header fields, counts, and
  the whole tree as indented lines of `id  title: gist`, a `*` marking filled nodes."
  [atlas]
  (let [nodes (get atlas "nodes")
        lines (fn lines [id depth]
                (let [{:strs [title gist summary children]} (get nodes id)]
                  (cons (str (str/join (repeat depth "  ")) id (if summary " *" "") "  " title ": " gist)
                        (mapcat #(lines % (inc depth)) children))))]
    (merge (select-keys atlas ["concept" "audience" "goal" "version" "status" "glossary"])
           {"nodes" (count nodes)
            "filled" (count (filter #(get % "summary") (vals nodes)))
            "tree" (if-let [root (get atlas "root")] (str/join "\n" (lines root 0)) "")})))
