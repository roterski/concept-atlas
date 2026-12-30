(ns atlas.frames
  "Shows a node's interactive view in a sandboxed frame.

  A frame can't be moved or rebuilt without losing what the reader did in it,
  so frames live in a region of their own that is never redrawn: moving to
  another node hides the frame, and the last `max-alive` stay as they were.
  An older one is dropped, and starts again from its saved settings.

  What runs in a frame is an agent's script, and isn't trusted. It reaches this
  page only by messages, documented in html-channel's frame.js; one from another
  source, of another type or too long is ignored."
  (:require [atlas.state :as st]
            [atlas.tree :as tree]))

(def max-alive 3)
(def max-message-length 16384)
(def max-errors 20)
(def max-settings-length 500)
(def max-height 6000)
(def start-timeout-ms 10000)
(def error-kinds #{"js" "load" "viz" "explorable"})

;; the frames in the page, the one shown last at the end:
;; {:node :file :box :iframe :ready :hidden :errors :settings :asks}
;; :asks maps the id of an `ask` message to the function that its answer calls
(def alive (atom []))

(def last-ask-id (atom 0))

(defn- saved-state
  "What the reader set in this version of the node's view, or nil."
  [{:keys [node file]}]
  (let [saved (get (st/stored "interactive-state" {}) node)]
    (when (= file (:file saved)) (:state saved))))

(defn- current-view?
  "False once the map gave the frame's node another view. The frame may still
  be alive then, hidden, with its script running."
  [{:keys [node file]}]
  (= file (:file (:interactive (:representations (tree/node (:atlas @st/state) node))))))

(defn- save-state!
  "Keeps the state to give back to a later frame. A node has one place for it,
  which belongs to the view the node shows now."
  [{:keys [node file] :as frame} state]
  (when (current-view? frame)
    (st/store! "interactive-state"
               (assoc (st/stored "interactive-state" {}) node
                      {:file file :state state}))))

(defn- whole-settings
  "`settings` in at most `max-settings-length` characters: cut after a whole
  setting, and ending in \"…\", so the agent knows that it doesn't see all."
  [settings]
  (if (<= (count settings) max-settings-length)
    settings
    (let [end (.lastIndexOf settings ", " (- max-settings-length 3))]
      (if (pos? end)
        (str (.slice settings 0 end) ", …")
        ;; one endless setting: at least never half a character (an emoji is two)
        (str (.replace (.slice settings 0 (dec max-settings-length)) (js/RegExp. "[\\uD800-\\uDBFF]$") "") "…")))))

(defn shown-settings
  "What the reader set in the interactive on screen, in words. Nil when none is
  on screen, or it was never touched."
  []
  ;; from the frame itself: another tab writes the stored state too
  (let [{:keys [hidden settings]} (last @alive)]
    (when-not hidden (not-empty settings))))

(defn settled-settings
  "A promise of `shown-settings` with what the frame on screen hasn't told yet:
  the press on a button of the map may itself set something, by taking the focus
  from a field. With `limit-ms`, the last ones known when no answer comes in that
  time. With nil it waits as long as the frame takes, for ever if it never answers."
  [limit-ms]
  (let [{:keys [iframe hidden ready asks] :as frame} (last @alive)]
    (if (or (not ready) hidden)
      (js/Promise.resolve (shown-settings))
      (js/Promise.
       (fn [resolve]
         (let [id (swap! last-ask-id inc)
               ;; from this frame, though the reader may have moved on by now
               settle! (fn [] (.delete asks id) (resolve (not-empty (:settings frame))))]
           (.set asks id settle!)
           (when limit-ms (js/setTimeout settle! limit-ms))
           (.postMessage (.-contentWindow iframe) {:hcFrame "ask" :id id} "*")))))))

(defn- tell-host! [{:keys [iframe hidden] :as frame}]
  (.postMessage (.-contentWindow iframe) {:hcFrame "host" :hidden (boolean hidden) :state (saved-state frame)} "*"))

(defn- notice! [{:keys [box]} text]
  (let [p (.querySelector box ".atlas-note")]
    (set! (.-textContent p) (or text ""))
    (set! (.-hidden p) (nil? text))))

(defn- report! [{:keys [file] :as frame} {:keys [kind message]}]
  (when (< (:errors frame) max-errors)
    (set! (.-errors frame) (inc (:errors frame)))
    (notice! frame "Something in this interactive failed. The agent sees the error the next time it answers you.")
    (when-let [f (some-> js/window.htmlChannel .-reportError)]
      ;; html-channel stores only kinds it knows; the file is what marks it as an interactive's
      (f (if (contains? error-kinds kind) kind "js") (.slice (str message) 0 2000) file))))

(defn- on-message! [on-settings! e]
  ;; identical?, not =: squint's = looks inside objects, and a frame's window forbids that
  (when-let [frame (some #(when (identical? (.-contentWindow (:iframe %)) (.-source e)) %) @alive)]
    (let [data (.-data e)
          length (try (count (js/JSON.stringify data)) (catch :default _ js/Infinity))]
      (when (and data (<= length max-message-length))
        (case (.-hcFrame data)
          "ready" (do (set! (.-ready frame) true)
                      (when (zero? (:errors frame)) (notice! frame nil))   ; it may have failed while loading
                      (tell-host! frame))
          ;; a hidden frame has no layout: its height then means nothing
          "height" (when (and (not (:hidden frame)) (js/Number.isFinite (.-height data)))
                     (set! (.. (:iframe frame) -style -height)
                           (str (js/Math.min max-height (js/Math.max 40 (.-height data))) "px")))
          "state" (let [settings (.-settings data)]
                    (set! (.-settings frame) (when (string? settings) (whole-settings settings)))
                    (save-state! frame (.-state data))
                    (on-settings!))
          "settled" (when-let [settle! (.get (:asks frame) (.-id data))] (settle!))
          "error" (report! frame data)
          ;; focus, not just blur: the map's keys work again at once
          "leave" (when-not (:hidden frame) (some-> (js/document.getElementById "atlas-title") (.focus)))
          nil)))))

(defn- set-hidden! [frame hidden]
  (when (not= hidden (:hidden frame))
    (set! (.-hidden frame) hidden)
    (set! (.-hidden (:box frame)) hidden)
    (when (:ready frame) (tell-host! frame))))

(defn- open! [region node file title]
  (let [box (js/document.createElement "div")
        note (js/document.createElement "p")
        iframe (js/document.createElement "iframe")
        frame {:node node :file file :box box :iframe iframe :ready false :hidden false :errors 0 :settings nil :asks (js/Map.)}]
    (set! (.-className box) "atlas-frame")
    (set! (.-className note) "atlas-note")
    (set! (.-hidden note) true)
    (.setAttribute iframe "sandbox" "allow-scripts")
    (.setAttribute iframe "title" (str "Interactive: " title))
    (set! (.-src iframe) file)
    (.append box note iframe)
    (.append region box)
    (js/setTimeout #(when-not (:ready frame)
                      (notice! frame "This interactive didn't start. If html-channel was updated, restart its server and reload."))
                   start-timeout-ms)
    frame))

(defn show!
  "Shows the view stored as `file` for `node` in `region`, and hides the others."
  [region node file title]
  (let [current (last @alive)]
    (when-not (and current (= file (:file current)) (not (:hidden current)))
      (let [frame (or (some #(when (= file (:file %)) %) @alive) (open! region node file title))]
        (swap! alive (fn [frames] (.concat (.filter frames #(not= file (:file %))) [frame])))
        (while (> (count @alive) max-alive)
          (.remove (:box (first @alive)))
          (swap! alive #(.slice % 1)))
        (doseq [f @alive] (set-hidden! f (not= file (:file f))))))))

(defn hide-all! [] (doseq [f @alive] (set-hidden! f true)))

(defn listen!
  "`on-settings!` is called whenever the reader changed an interactive's settings."
  [on-settings!]
  (.addEventListener js/window "message" #(on-message! on-settings! %)))
