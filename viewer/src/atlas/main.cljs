(ns atlas.main
  "Entry point of the atlas viewer: loads map.json, keeps it current, and turns
  keys and clicks into moves and requests.

  The page never changes; the map does. A newer map.json is merged in place,
  and the reader's position, format, detail level and unsent words stay put."
  (:require [atlas.frames :as frames]
            [atlas.requests :as requests]
            [atlas.state :as st :refer [state]]
            [atlas.tree :as tree]
            [atlas.view :as view]))

(def poll-ms 1000)

(declare actions)

(defn- render! [] (view/render! actions))

;; ---- moves --------------------------------------------------------------------------

(defn- focus!
  "Moves the focus to `id`, when the map has it. With `jump?`, the node left
  behind goes on the back trail."
  [id jump?]
  (let [{:keys [atlas focus]} @state]
    (when (and id (tree/node atlas id) (not= id focus))
      (when focus
        ;; remember which child we were in, so `down` from the parent comes back here
        (when-let [p (tree/parent-id focus)]
          (st/store! "last-child" (assoc (st/stored "last-child" {}) p focus)))
        (when jump? (swap! state update :trail #(.concat % [focus]))))
      (swap! state assoc :focus id)
      (st/mark-seen! atlas id)
      (st/write-hash!)
      (render!)
      (js/window.scrollTo 0 0))))

(defn- up! [] (focus! (tree/parent-id (:focus @state)) false))

(defn- down!
  "To the child last visited from here, else the first."
  []
  (let [{:keys [atlas focus]} @state
        kids (tree/children atlas focus)
        last-visited (get (st/stored "last-child" {}) focus)]
    (focus! (if (some #(= last-visited %) kids) last-visited (first kids)) false)))

(defn- sideways! [step] (focus! (tree/sibling (:atlas @state) (:focus @state) step) false))

(defn- read-on!
  "Next (1) or previous (-1) node in depth-first order."
  [step]
  (let [order (tree/reading-order (:atlas @state))]
    (focus! (get order (+ (.indexOf order (:focus @state)) step)) false)))

(defn- back! []
  (let [trail (:trail @state)]
    (when (seq trail)
      (swap! state assoc :trail (.slice trail 0 -1))
      (focus! (last trail) false))))

;; ---- format and detail ----------------------------------------------------------------

(defn- set-format! [kind]
  (swap! state assoc :format kind)
  (st/write-hash!)
  (render!))

(defn- set-detail! [detail]
  (swap! state assoc :detail detail)
  (st/write-hash!)
  (render!))

(defn- step-detail! [step]
  (let [i (+ (.indexOf st/details (:detail @state)) step)]
    (when-let [d (get st/details i)] (set-detail! d))))

(defn- focused-node [] (tree/node (:atlas @state) (:focus @state)))

(defn- pick-kind!
  "Shows `kind` when the focused node has it. Otherwise asks for it, once, and
  leaves the view as it is: the sticky format is what the reader chose to read."
  [kind]
  (when kind
    (cond
      (some #(= kind %) (view/ready-kinds (focused-node))) (set-format! kind)
      (requests/awaiting? (:atlas @state) "rerepresent" (:focus @state) kind) nil
      :else (do (requests/send-now! {:type "rerepresent" :node (:focus @state) :kind kind})
                (render!)))))

(defn- cycle-format! []
  (let [ready (view/ready-kinds (focused-node))
        i (.indexOf ready (view/shown-kind (focused-node)))]
    (when (seq ready) (set-format! (get ready (mod (inc i) (count ready)))))))

;; ---- requests ---------------------------------------------------------------------------

;; how long a re-represent request waits for the settings of the interactive on screen
(def rerepresent-wait-ms 300)

(defn- compose!
  "Takes what the reader typed: a question or flag joins the round, a note is
  saved, a re-represent request goes at once. All but a note take along the settings
  of the interactive on screen, unless the reader left them out. The frame is asked
  for its latest: a draft shows at once and gets them whenever they come, a
  re-represent request can't be changed once sent, so it waits for them, but not for
  long. Its text stays in the box until it is sent, so leaving the page meanwhile
  doesn't lose it, and Add does nothing until then."
  []
  (let [box (js/document.getElementById "atlas-compose-text")
        kind (.-value (js/document.getElementById "atlas-compose-type"))
        text (.trim (.-value box))
        node (:focus @state)
        shown (view/shown-kind (focused-node))
        left-out? (:without-settings @state)
        settings (when-not left-out? (frames/shown-settings))
        settled (fn [limit-ms] (if left-out? (js/Promise.resolve nil) (frames/settled-settings limit-ms)))
        clear-box! (fn []
                     (when (= text (.trim (.-value box)))   ; the reader may have typed on meanwhile
                       (set! (.-value box) "")
                       (st/store! "composer" "")))]
    (when (and (seq text) (not (:rerepresent-waiting @state)))
      (case kind
        "comment" (do (requests/save-comment! node text)
                      (clear-box!))
        "rerepresent" (do (swap! state assoc :rerepresent-waiting true)
                          (.then (settled rerepresent-wait-ms)
                                 (fn [latest]
                                   (swap! state assoc :rerepresent-waiting false)
                                   (requests/send-now! (requests/with-settings {:type "rerepresent" :node node :kind shown :text text} latest))
                                   (clear-box!)
                                   (render!))))
        (let [id (requests/add-draft! (requests/with-settings {:type kind :node node :text text} settings))]
          (clear-box!)
          (.then (settled nil)
                 (fn [latest]
                   (when (not= latest settings)
                     (requests/set-draft-settings! id latest)
                     (render!))))))
      (swap! state assoc :without-settings false)
      (render!))))

(def actions
  {:go! (fn [id kind]
          (when kind (swap! state assoc :format kind))
          (focus! id true)
          (when kind (st/write-hash!) (render!)))
   ;; in full, because the gist and summary levels hide the interactive
   :open-interactive! (fn [id]
                        (swap! state assoc :format "interactive" :detail "full")
                        (focus! id true)
                        (st/write-hash!)
                        (render!))
   :go-link! (fn [id] (focus! id true))
   :set-format! set-format!
   :set-detail! set-detail!
   :request-kind! pick-kind!
   :expand! (fn []
              (let [{:keys [atlas focus]} @state]
                (when-not (requests/awaiting? atlas "expand" focus nil)
                  (requests/send-now! {:type "expand" :node focus})))
              (render!))
   :compose! compose!
   :composer-typed! (fn [text] (st/store! "composer" text))
   :toggle-settings! (fn [] (swap! state update :without-settings not) (view/draw-settings! actions))
   :remove-draft! (fn [id] (requests/remove-draft! id) (render!))
   :send-round! (fn [] (requests/send-round!) (render!))
   :finish! (fn [] (requests/finish!) (render!))
   :toggle-overview! (fn [] (swap! state update :overview not) (render!))})

;; ---- keys -------------------------------------------------------------------------------

(defn- typing? [e]
  (let [t (.-target e)]
    (or (contains? #{"INPUT" "TEXTAREA" "SELECT"} (.-tagName t)) (.-isContentEditable t))))

(defn- on-key [e]
  (when-not (or (typing? e) (.-metaKey e) (.-ctrlKey e) (.-altKey e) (nil? (:focus @state)))
    (let [k (.-key e)
          move (case k
                 ("ArrowUp" "k") up!
                 ("ArrowDown" "j") down!
                 ("ArrowLeft" "h") #(sideways! -1)
                 ("ArrowRight" "l") #(sideways! 1)
                 "n" #(read-on! 1)
                 "p" #(read-on! -1)
                 ("+" "=") #(step-detail! 1)
                 "-" #(step-detail! -1)
                 "f" cycle-format!
                 "o" (:toggle-overview! actions)
                 "Backspace" back!
                 "Escape" #(when (:overview @state) ((:toggle-overview! actions)))
                 ;; a number key chooses the format to read. It never sends a request: asking for a
                 ;; missing format takes a click on its dashed button
                 (when (re-matches #"[1-8]" k) #(set-format! (get view/kinds (dec (parse-long k))))))]
      (when move
        (.preventDefault e)
        (move)))))

;; ---- the map ------------------------------------------------------------------------------

(defn- adopt!
  "Takes a newer atlas. The focus stays where it is; it falls back to the root
  only when its node is gone, or there was none yet."
  [atlas]
  (let [{:keys [focus]} @state
        wanted (or focus (:node (st/read-hash)))
        keep (if (and wanted (tree/node atlas wanted)) wanted (:root atlas))]
    (swap! state assoc :atlas atlas :focus keep)
    (when (and keep (not= keep focus))
      (st/mark-seen! atlas keep)
      (st/write-hash!))
    (render!)))

(defn- newer? [{:keys [version]}]
  (let [shown (:atlas @state)]
    (or (nil? shown) (> version (:version shown)))))

(defn- ^:async fetched
  "The JSON in `file` next to the page, or nil when there is none."
  [file]
  (let [r (js-await (js/fetch file {:cache "no-store"}))]
    (when (.-ok r) (js-await (.json r)))))

(defn ^:async poll!
  "Adopts map.json when it is newer than the map shown. version.json, a few
  bytes written after the map, says whether to fetch it at all; a map without
  that file was last changed by an older concept-atlas, and is fetched every time."
  []
  (try
    (let [latest (when (:atlas @state) (js-await (fetched "version.json")))]
      (when (or (nil? latest) (newer? latest))
        (let [atlas (js-await (fetched "map.json"))]
          (when (and atlas (newer? atlas)) (adopt! atlas)))))
    (catch :default _ nil)))

(defn- restore-view!
  "Format and detail from the URL hash, when it names valid ones."
  []
  (let [{:keys [format detail]} (st/read-hash)]
    (when (some #(= format %) view/kinds) (swap! state assoc :format format))
    (when (some #(= detail %) st/details) (swap! state assoc :detail detail))))

(defn ^:async start! []
  (view/mount! actions)
  (frames/listen! #(view/draw-settings! actions))
  (restore-view!)
  (.addEventListener js/document "keydown" on-key)
  ;; another tab of this map changed its drafts or what was seen: show the same
  (.addEventListener js/window "storage" (fn [e] (when (st/own-key? (.-key e)) (render!))))
  (.addEventListener js/window "hashchange"
                     (fn [_]
                       (restore-view!)
                       (let [id (:node (st/read-hash))]
                         (if (and id (not= id (:focus @state))) (focus! id true) (render!)))))
  (js-await (requests/load-sent!))
  (js-await (poll!))
  (js/setInterval poll! poll-ms))

(start!)
