(ns atlas.requests
  "What the reader sends to the agent, and the only code that sends it.

  A request leaves in two steps, both through html-channel's runtime:
    1. the request itself, under its own id:  req-…  {type, node, kind?, text?}
    2. that id as a Deeper target:            deeper = \"req-…\"
  `concept-atlas wait` reads the targets and looks each one up, so step 1
  always goes first.

  Questions and flags wait in the browser as *drafts* until the reader sends
  the round. Comments are saved on the page and are never a target, so the
  agent never gets them."
  (:require [atlas.state :as state]))

(defn- new-id
  "An id no other tab will produce: a millisecond stamp plus six random characters."
  [prefix]
  (str prefix "-" (.toString (js/Date.now) 36) "-" (.slice (.toString (js/Math.random) 36) 2 8)))

(defn- record!
  "Saves `value` under `id` on the page, and remembers it for display."
  [id value]
  (js/window.htmlChannel.record id value)
  (swap! state/state assoc-in [:sent id] {:value value :at (.toISOString (js/Date.))}))

(defn- target! [id] (js/window.htmlChannel.record "deeper" id))

(defn send-now!
  "Sends one request at once: expand, or re-represent."
  [request]
  (let [id (new-id "req")]
    (record! id request)
    (target! id)))

(defn drafts [] (state/stored "drafts" []))

(defn add-draft!
  "Queues a question or a flag for the next round. Returns the draft's id."
  [request]
  (let [id (new-id "req")]
    (state/store! "drafts" (.concat (drafts) [(assoc request :id id)]))
    id))

(defn with-settings
  "`request` with these settings of an interactive, or with none when nil."
  [request settings]
  (if settings (assoc request :settings settings) (dissoc request :settings)))

(defn set-draft-settings!
  "Gives a draft other settings; one that was sent or removed stays as it was."
  [id settings]
  (state/store! "drafts" (.map (drafts) #(if (= id (:id %)) (with-settings % settings) %))))

(defn remove-draft! [id]
  (state/store! "drafts" (.filter (drafts) #(not= id (:id %)))))

(defn send-round!
  "Sends every draft as one round: each draft is saved under its id, then the
  round, which lists them, becomes the Deeper target."
  []
  (let [queued (drafts)]
    (when (seq queued)
      (doseq [d queued] (record! (:id d) (dissoc d :id)))
      (let [round (new-id "round")]
        (record! round {:type "round" :requests (mapv :id queued)})
        (target! round))
      (state/store! "drafts" []))))

(defn save-comment!
  "Keeps a note to self on the page. It is not a target: the agent never sees it."
  [node text]
  (record! (new-id "note") {:type "comment" :node node :text text}))

(defn finish! []
  (let [id (new-id "end")]
    (record! id {:type "end"})
    (target! id)
    (swap! state/state assoc :finished true)))

(defn ^:async load-sent!
  "Reads back what was recorded on this page before this tab opened."
  []
  (try
    (let [r (js-await (js/fetch "_decisions?page=atlas" {:cache "no-store"}))]
      (when (.-ok r)
        (let [decisions (:decisions (js-await (.json r)))]
          (doseq [[id entry] (js/Object.entries decisions)]
            (when (and (some? (:value entry)) (some? (:type (:value entry))))
              (swap! state/state assoc-in [:sent id] {:value (:value entry) :at (:at entry)}))))))
    (catch :default _ nil)))

(defn status
  "How far a sent request got: \"answered\" once the map resolves it,
  \"queued\" while the map is still filling, else \"sent\"."
  [atlas id]
  (cond
    (some? (get (:resolved atlas) id)) "answered"
    (= "filling" (:status atlas)) "queued"
    :else "sent"))

(declare all)

(defn awaiting?
  "True when the reader already sent a request of `type` on `node` (and, when
  given, for `kind`) that the map hasn't answered: sending it again would only
  make the agent do the same work twice."
  [atlas type node kind]
  (boolean (some (fn [{:keys [value state]}]
                   (and (= type (:type value)) (= node (:node value))
                        (or (nil? kind) (= kind (:kind value)))
                        (not= "answered" state)))
                 (all atlas))))

(defn all
  "Every request and comment to show, newest first, as {:id :value :at :state :by :note}:
  the reader's own, plus those the map holds as resolved (recorded verbatim there,
  so a map read elsewhere still shows what was asked)."
  [atlas]
  (let [sent (:sent @state/state)
        resolved (or (:resolved atlas) {})
        ids (js/Array.from (js/Set. (.concat (js/Object.keys sent) (js/Object.keys resolved))))
        rows (for [id ids
                   :let [mine (get sent id)
                         done (get resolved id)
                         value (or (:value mine) (:request done))]
                   :when (and value (not (contains? #{"round" "end"} (:type value))))]
               {:id id :value value :at (or (:at mine) (:at done))
                :state (if (= "comment" (:type value)) "note" (status atlas id))
                :by (or (:by done) []) :note (:note done)})]
    (.reverse (vec (sort-by :at rows)))))
