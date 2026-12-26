(ns atlas.frames
  "Shows a node's interactive view in a sandboxed frame.

  A frame can't be moved or rebuilt without losing what the reader did in it,
  so frames live in a region of their own that is never redrawn: moving to
  another node hides the frame, and the last `max-alive` stay as they were.
  An older one is dropped, and starts again from its saved settings.

  What runs in a frame is an agent's script, and isn't trusted. It reaches this
  page only by messages, documented in html-channel's frame.js; one from another
  source, of another type or too long is ignored."
  (:require [atlas.state :as st]))

(def max-alive 3)
(def max-message-length 16384)
(def max-errors 20)
(def max-settings-length 500)
(def max-height 6000)
(def start-timeout-ms 10000)
(def error-kinds #{"js" "load" "viz" "explorable"})

;; the frames in the page, the one shown last at the end:
;; {:node :file :box :iframe :ready :hidden :errors}
(def alive (atom []))

(defn- saved-state
  "What the reader set in this version of the node's view, or nil."
  [{:keys [node file]}]
  (let [saved (get (st/stored "interactive-state" {}) node)]
    (when (= file (:file saved)) (:state saved))))

(defn- save-state!
  "Keeps the state to give back, and `settings`, the same in words when html-channel sends them."
  [{:keys [node file]} state settings]
  (st/store! "interactive-state"
             (assoc (st/stored "interactive-state" {}) node
                    {:file file :state state
                     :settings (when (string? settings) (.slice settings 0 max-settings-length))})))

(defn shown-settings
  "What the reader set in the interactive on screen, in words. Nil when none is
  on screen, or it was never touched."
  []
  (let [{:keys [node file hidden]} (last @alive)
        saved (get (st/stored "interactive-state" {}) node)]
    (when (and file (not hidden) (= file (:file saved))) (not-empty (:settings saved)))))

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
                      (notice! frame nil)
                      (tell-host! frame))
          ;; a hidden frame has no layout: its height then means nothing
          "height" (when (and (not (:hidden frame)) (js/Number.isFinite (.-height data)))
                     (set! (.. (:iframe frame) -style -height)
                           (str (js/Math.min max-height (js/Math.max 40 (.-height data))) "px")))
          "state" (do (save-state! frame (.-state data) (.-settings data)) (on-settings!))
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
        frame {:node node :file file :box box :iframe iframe :ready false :hidden false :errors 0}]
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
