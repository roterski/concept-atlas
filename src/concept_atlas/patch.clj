(ns concept-atlas.patch
  "Applies a patch, a list of operations, to an atlas. Pure: no files.

  Operations (each a JSON object with an \"op\"):
    addNode      {id, node: {title, gist, edgeType, childOrder?, summary?, representations?}, after?}
    fill         {id, summary, representations: {kind: {format, body}}}
    setRep       {id, kind, rep: {format, body} | {status: \"stub\"}}
    addQA        {id, q, a, format?}
    addLink      {from, to, type}
    revise       {id, note, title?, gist?, summary?}
    setStatus    {status}
    setGlossary  {glossary: {term: definition}}
    resolve      {request, by: [\"<node>\" | \"<node>#<kind>\" …], note?}

  A patch is all or nothing: one problem anywhere and the atlas is returned unchanged."
  (:require [clojure.string :as str]
            [concept-atlas.rules :as rules]))

(def id-re #"[a-z0-9]+(\.[a-z0-9]+)*")

(defn- fail [text] (throw (ex-info text {::problem true})))

(defn- node! [atlas id what]
  (when-not (string? id) (fail (str what " must be a node id, got " (pr-str id))))
  (or (get-in atlas ["nodes" id]) (fail (str what " names a node that doesn't exist: " id))))

(defn- ready [rep]
  (merge {"status" "ready"} (select-keys rep ["format" "body" "status"])))

(defn- insert-after [children id after]
  (if after
    (let [i (.indexOf ^java.util.List children after)]
      (when (neg? i) (fail (str "after names " after ", which is not a child of the same parent")))
      (into (conj (subvec children 0 (inc i)) id) (subvec children (inc i))))
    (conj children id)))

(defmulti ^:private apply-op
  "[atlas' touched-node-ids] for one operation; throws via `fail` on a problem.
  `ctx` is {:request-of (fn [id]) -> the reader's recorded request or nil, :now iso-string}."
  (fn [_atlas op _ctx] (get op "op")))

(defmethod apply-op :default [_ op _]
  (fail (str "unknown op " (pr-str (get op "op"))
             "; ops are addNode, fill, setRep, addQA, addLink, revise, setStatus, setGlossary, resolve")))

(defmethod apply-op "addNode" [atlas {:strs [id node after]} _]
  (when-not (and (string? id) (re-matches id-re id)) (fail (str "id must match " id-re ", got " (pr-str id))))
  (when (get-in atlas ["nodes" id]) (fail (str "a node with id " id " already exists")))
  (when-not (map? node) (fail "node must be an object with title, gist and edgeType"))
  (let [parent (rules/parent-id id)
        root (get atlas "root")
        fresh (-> {"childOrder" "sequence"}
                  (merge (select-keys node ["title" "gist" "edgeType" "childOrder" "summary"]))
                  (assoc "children" [])
                  (cond-> (get node "representations")
                    (assoc "representations" (update-vals (get node "representations") ready))))]
    (cond
      (and (nil? parent) root) (fail (str "the map already has a root, " root "; " id " needs a parent id as its prefix"))
      (nil? parent) [(-> atlas (assoc "root" id) (assoc-in ["nodes" id] fresh)) [id]]
      (not (get-in atlas ["nodes" parent])) (fail (str "id " id " extends " parent ", which doesn't exist"))
      :else [(-> atlas
                 (assoc-in ["nodes" id] fresh)
                 (update-in ["nodes" parent "children"] insert-after id after))
             [id parent]])))

(defmethod apply-op "fill" [atlas {:strs [id summary representations]} _]
  (node! atlas id "id")
  (when (rules/blank? summary) (fail "fill needs a summary"))
  (when-not (and (map? representations) (seq representations)) (fail "fill needs at least one representation"))
  (when-not (every? map? (vals representations))
    (fail "each representation must be an object with format and body, as in {\"analogy\": {\"format\": \"html\", \"body\": \"…\"}}"))
  [(-> atlas
       (assoc-in ["nodes" id "summary"] summary)
       (update-in ["nodes" id "representations"] merge (update-vals representations ready)))
   [id]])

(defmethod apply-op "setRep" [atlas {:strs [id kind rep]} _]
  (node! atlas id "id")
  (when-not (string? kind) (fail "setRep needs a kind"))
  (when-not (map? rep) (fail "setRep needs a rep object"))
  [(assoc-in atlas ["nodes" id "representations" kind] (ready rep)) [id]])

(defmethod apply-op "addQA" [atlas {:strs [id q a format]} _]
  (node! atlas id "id")
  [(update-in atlas ["nodes" id "qa"] (fnil conj []) {"q" q "a" a "format" (or format "markdown")}) [id]])

(defmethod apply-op "addLink" [atlas {:strs [from to type]} _]
  (node! atlas from "from")
  (node! atlas to "to")
  (when-not (rules/link-types type)
    (fail (str "link type is " (pr-str type) "; it must be one of " (str/join ", " (sort rules/link-types)))))
  [(update-in atlas ["nodes" from "links"] (fnil conj []) {"to" to "type" type}) [from]])

(defmethod apply-op "revise" [atlas {:strs [id note] :as op} {:keys [now]}]
  (node! atlas id "id")
  (when (rules/blank? note) (fail "revise needs a note saying what changed"))
  (let [fields (select-keys op ["title" "gist" "summary"])]
    (when (empty? fields) (fail "revise changes nothing: give a title, gist or summary"))
    [(-> atlas
         (update-in ["nodes" id] merge fields)
         (assoc-in ["nodes" id "revised"] {"note" note "at" now}))
     [id]]))

(defmethod apply-op "setStatus" [atlas {:strs [status]} _]
  (when-not (rules/map-statuses status) (fail (str "status is " (pr-str status) "; it must be filling or ready")))
  [(assoc atlas "status" status) []])

(defmethod apply-op "setGlossary" [atlas {:strs [glossary]} _]
  (when-not (and (map? glossary) (every? string? (vals glossary)))
    (fail "glossary must be an object of term: definition"))
  [(update atlas "glossary" merge glossary) []])

(defmethod apply-op "resolve" [atlas {:strs [request by note]} {:keys [request-of now]}]
  (when-not (string? request) (fail "resolve needs the request's id"))
  (when (get-in atlas ["resolved" request]) (fail (str "request " request " is already resolved")))
  (let [recorded (request-of request)]
    (when-not (map? recorded) (fail (str "the reader recorded no request with id " request)))
    (when-not (and (sequential? by) (every? string? by)) (fail "by must be a list of \"<node>\" or \"<node>#<kind>\""))
    (doseq [target by
            :let [[id kind] (str/split target #"#" 2)]]
      (node! atlas id "by")
      (when (and kind (not (get-in atlas ["nodes" id "representations" kind])))
        (fail (str "by names " target ", but that node has no " kind))))
    [(assoc-in atlas ["resolved" request]
               (cond-> {"request" recorded "by" (vec by) "at" now}
                 (not (rules/blank? note)) (assoc "note" note)))
     []]))

(defn apply-ops
  "Applies `ops` to `atlas` in order.
  Returns {:atlas :problems :warnings}. :problems and :warnings are lists of
  {\"op\" index, \"text\" …}, the index being the operation's position in `ops`.
  Post: with any problem, :atlas is nil and nothing may be written. Otherwise
  :atlas is the changed atlas, each touched node stamped with \"changed\" =
  the version this patch produces (the current version plus one).
  `ctx` as in `apply-op`."
  [atlas ops ctx]
  (if-not (and (sequential? ops) (every? map? ops))
    {:atlas nil :warnings [] :problems [{"op" nil "text" "a patch is a JSON list of operation objects"}]}
    (let [next-version (inc (get atlas "version"))
          {:keys [result problems touched]}
          (reduce (fn [{:keys [result] :as acc} [i op]]
                    (try
                      (let [[result' ids] (apply-op result op ctx)]
                        (-> acc
                            (assoc :result result')
                            ;; the first operation to touch a node is the one its findings are reported against
                            (update :touched #(reduce (fn [m id] (if (contains? m id) m (assoc m id i))) % ids))))
                      (catch clojure.lang.ExceptionInfo e
                        (if (::problem (ex-data e))
                          (update acc :problems conj {"op" i "text" (ex-message e)})
                          (throw e)))
                      ;; a field of a shape no check above foresaw: still a problem on this
                      ;; operation, never a crash, so the agent learns which one to fix
                      (catch Exception e
                        (update acc :problems conj
                                {"op" i "text" (str "a field has the wrong shape (" (or (ex-message e) (.getSimpleName (class e)))
                                                    "); compare the operation with ATLAS.md")}))))
                  {:result atlas :problems [] :touched {}}
                  (map-indexed vector ops))
          findings (for [[id i] (sort-by val touched)
                         finding (try (doall (rules/node-findings result id))
                                      (catch Exception e
                                        [{:level :refuse :text (str "couldn't be checked: a field has the wrong shape ("
                                                                    (ex-message e) ")")}]))]
                     (assoc finding :op i :node id))
          report (fn [level] (vec (for [f findings :when (= level (:level f))]
                                    {"op" (:op f) "text" (str (:node f) ": " (:text f))})))
          problems (into problems (report :refuse))]
      (if (seq problems)
        {:atlas nil :problems (vec (sort-by #(get % "op") problems)) :warnings (report :warn)}
        {:atlas (reduce (fn [a id] (assoc-in a ["nodes" id "changed"] next-version)) result (keys touched))
         :problems []
         :warnings (report :warn)}))))
