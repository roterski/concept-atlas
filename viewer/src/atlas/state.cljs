(ns atlas.state
  "The viewer's state, and the two places it outlives a render:
  the URL hash (node, format, detail) and the browser's storage (everything
  the reader would lose in a reload: drafts, what they have seen, where they were).

  Invariant: nothing here is sent to the agent. Requests leave only through
  atlas.requests."
  (:require [atlas.tree :as tree]))

(def details ["gist" "summary" "full"])

;; :atlas     the parsed map.json, nil until the first poll
;; :focus     id of the focused node
;; :format    the sticky representation kind, nil until the reader picks one
;; :detail    one of `details`
;; :trail     ids to return to with back, most recent last
;; :overview  true while the whole-tree overview is open
;; :sent      {request-id {:value :at}}: what this reader recorded on the page
;; :rerepresent-waiting  true while a re-represent request waits for the interactive's settings
;; :finished  true once the reader clicked Finish in this tab
(def state (atom {:atlas nil :focus nil :format nil :detail "full" :trail [] :overview false
                  :sent {} :finished false}))

;; ---- storage -------------------------------------------------------------------

(def ^:private storage-prefix (str "concept-atlas:" js/location.pathname ":"))

(defn own-key?
  "True when the storage key `k` belongs to this map."
  [k]
  (and (string? k) (.startsWith k storage-prefix)))

(defn stored
  "The JSON value stored under `k` for this map, or `default`."
  [k default]
  (try (let [v (.getItem js/localStorage (str storage-prefix k))]
         (if (nil? v) default (js/JSON.parse v)))
       (catch :default _ default)))

(defn store! [k v]
  (try (.setItem js/localStorage (str storage-prefix k) (js/JSON.stringify v))
       (catch :default _ nil)))

;; ---- what the reader has seen ---------------------------------------------------

(defn- seen-base
  "The map version at this reader's first visit: nodes changed up to then aren't news."
  [atlas]
  (let [base (stored "seen-base" nil)]
    (if (nil? base)
      (do (store! "seen-base" (:version atlas)) (:version atlas))
      base)))

(defn unseen?
  "True when node `id` changed after the reader last focused it."
  [atlas id]
  (let [changed (or (:changed (tree/node atlas id)) 0)]
    (> changed (js/Math.max (or (get (stored "seen" {}) id) 0) (seen-base atlas)))))

(defn unseen-below?
  "True when `id` or anything under it is unseen."
  [atlas id]
  (or (unseen? atlas id)
      (boolean (some #(unseen-below? atlas %) (tree/children atlas id)))))

(defn mark-seen! [atlas id]
  (store! "seen" (assoc (stored "seen" {}) id (or (:changed (tree/node atlas id)) 0))))

;; ---- the URL hash ---------------------------------------------------------------

(defn read-hash
  "{:node :format :detail} from the URL hash; absent parts are nil."
  []
  (let [q (js/URLSearchParams. (.slice js/location.hash 1))]
    {:node (.get q "node") :format (.get q "format") :detail (.get q "detail")}))

(defn write-hash!
  "Puts the current view into the URL without adding a history entry."
  []
  (let [{:keys [focus format detail]} @state
        q (js/URLSearchParams.)]
    (when focus (.set q "node" focus))
    (when format (.set q "format" format))
    (.set q "detail" detail)
    (js/history.replaceState nil "" (str "#" (.toString q)))))
