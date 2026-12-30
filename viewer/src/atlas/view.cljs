(ns atlas.view
  "Draws the atlas: one focused node and its neighbourhood, and the reader's requests.

  The page is built once (`mount!`) and its regions are redrawn from the state
  (`render!`). Two things are never redrawn while they are in use, so a map
  update arriving mid-read or mid-sentence costs the reader nothing:
  - the focused node's body, unless that node or the chosen view changed;
  - the composer the reader types into.
  Interactive views aren't redrawn at all: atlas.frames shows and hides them."
  (:require [atlas.body :as body]
            [atlas.frames :as frames]
            [atlas.requests :as requests]
            [atlas.state :as st :refer [state]]
            [atlas.tree :as tree]))

;; the order kinds are offered in; keys 1–8 pick by position
(def kinds ["explanation" "analogy" "diagram" "example" "formal" "contrast" "check" "interactive"])

(def request-labels {"expand" "Go deeper" "rerepresent" "Explain differently" "question" "Question"
                     "flag" "Flag" "comment" "Note to self"})

;; ---- DOM ------------------------------------------------------------------------

(defn- append! [parent child]
  (cond
    (nil? child) nil
    (or (string? child) (number? child)) (.append parent (str child))
    (instance? js/Node child) (.append parent child)
    :else (doseq [c child] (append! parent c))))

(defn el
  "An element from \"tag.class.class\", an attribute map and children.
  An attribute named on<event> with a function value is a listener; nil and
  false attributes are left out. Children may be strings, nodes or lists of them."
  [tag attrs & children]
  (let [parts (.split tag ".")
        e (js/document.createElement (first parts))]
    (when (> (count parts) 1) (set! (.-className e) (.join (.slice parts 1) " ")))
    (doseq [[k v] (js/Object.entries (or attrs {}))]
      (cond
        (or (nil? v) (false? v)) nil
        (and (.startsWith k "on") (fn? v)) (.addEventListener e (.slice k 2) v)
        :else (.setAttribute e k (if (true? v) "" v))))
    (append! e children)
    e))

(defn- region [id] (js/document.getElementById id))

(defn- fill! [id & children]
  (let [r (region id)]
    (.replaceChildren r)
    (append! r children)))

;; ---- what is shown --------------------------------------------------------------

(defn ready-kinds
  "The kinds node `n` has a body for, in the order they are offered."
  [n]
  (filterv #(= "ready" (:status (get (:representations n) %))) kinds))

(defn shown-kind
  "The kind to show for `n`: the sticky format when the node has it, else its first."
  [n]
  (let [ready (ready-kinds n)
        sticky (:format @state)]
    (if (some #(= sticky %) ready) sticky (first ready))))

;; ---- regions ----------------------------------------------------------------------

(defn- badge-new [atlas id]
  (when (st/unseen-below? atlas id) (el "span.atlas-new" {:title "Changed since you last looked"} "new")))

(defn- card
  "A neighbour shown as its gist. `actions` is {:go! (fn [id])}."
  [atlas id label {:keys [go!]}]
  (let [n (tree/node atlas id)]
    (el (str "button.atlas-card" (if (tree/filled? n) "" ".atlas-gist-only"))
        {:type "button" :onclick #(go! id) :data-node id
         :title (if (tree/filled? n) nil "Only a gist so far")}
        (when label (el "span.atlas-card-label" {} label))
        (el "strong" {} (:title n)) (badge-new atlas id)
        (el "span.atlas-card-gist" {} (:gist n)))))

(defn- draw-head! [atlas {:keys [toggle-overview! finish!]}]
  (let [nodes (js/Object.values (:nodes atlas))
        unfilled (count (remove tree/filled? nodes))]
    (fill! "atlas-head"
           (el "div.atlas-head-text" {}
               (el "h1" {} (or (not-empty (:concept atlas)) "Concept atlas"))
               (el "p.atlas-scope" {}
                   (when (not-empty (:audience atlas)) (el "span" {} (el "b" {} "For: ") (:audience atlas)))
                   (when (not-empty (:goal atlas)) (el "span" {} (el "b" {} "Goal: ") (:goal atlas))))
               (when (= "filling" (:status atlas))
                 (el "p.atlas-filling" {:role "status"}
                     "Still being filled: " unfilled " of " (count nodes)
                     " nodes have only a gist. You can read already; requests wait until it is done.")))
           (el "div.atlas-head-actions" {}
               (el "button" {:type "button" :onclick toggle-overview! :title "Whole tree (o)"} "Overview")
               (if (:finished @state)
                 (el "span.atlas-finished" {} "Finished. The map stays here and can be reopened.")
                 (el "button" {:type "button" :onclick finish! :title "Tell the agent you are done"} "Finish"))))))

(defn- draw-crumbs! [atlas focus {:keys [go!]}]
  (fill! "atlas-crumbs"
         (for [id (tree/path focus)
               :let [n (tree/node atlas id)]]
           (if (= id focus)
             (el "span.atlas-crumb-here" {:aria-current "location"} (:title n))
             (vector (el "button.atlas-crumb" {:type "button" :onclick #(go! id) :title (:gist n)} (:title n))
                   (el "span.atlas-crumb-sep" {:aria-hidden "true"} "›"))))))

(defn- draw-things-to-try!
  "On the root, the map's opening screen, links every interactive in the map in
  reading order: most sit levels down, where nothing else shows they exist."
  [atlas focus {:keys [open-interactive!]}]
  (let [ids (when (= focus (:root atlas))
              (filterv #(some (fn [k] (= "interactive" k)) (ready-kinds (tree/node atlas %)))
                       (tree/reading-order atlas)))]
    (fill! "atlas-things-to-try"
           (when (seq ids)
             (vector (el "h3" {:id "atlas-things-to-try-title"} "Things to try")
                     (el "ul" {:aria-labelledby "atlas-things-to-try-title"}
                         (for [id ids
                               :let [n (tree/node atlas id)]]
                           (el "li" {}
                               (el "button" {:type "button" :onclick #(open-interactive! id)
                                             :data-node id :title (:gist n)}
                                   (:title n))))))))))

(defn- chips [atlas focus n {:keys [set-format! set-detail! request-kind!]}]
  (let [ready (ready-kinds n)
        shown (shown-kind n)]
    (vector
     (el "div.atlas-dial" {:role "group" :aria-label "Detail"}
         (for [d st/details]
           (el "button" {:type "button" :aria-pressed (str (= d (:detail @state))) :onclick #(set-detail! d)} d)))
     (el "div.atlas-kinds" {:role "group" :aria-label "Format"}
         (for [k kinds]
           (cond
             (some #(= k %) ready)
             (el "button" {:type "button" :aria-pressed (str (= k shown)) :onclick #(set-format! k)} k)
             (requests/awaiting? atlas "rerepresent" focus k)
             (el "button.atlas-requestable" {:type "button" :disabled true :title "Requested; not answered yet"} k " …")
             :else
             (el "button.atlas-requestable" {:type "button" :onclick #(request-kind! k)
                                             :title (str "Not written yet: ask for " k)} "+ " k)))))))

(defn- draw-body!
  "Redraws the focused node's body only when what it shows changed: `key`
  holds the node, the kind shown, the format chosen, the detail level and the
  node's change stamp."
  [focus n]
  (let [holder (region "atlas-body")
        answers (region "atlas-answers")
        kind (shown-kind n)
        detail (:detail @state)
        ;; the chosen format too: when the node lacks it, the shown kind stays put but the note changes
        key (.join [focus kind (:format @state) detail (or (:changed n) 0)] "|")]
    (when (not= key (.. holder -dataset -shown))
      (set! (.. holder -dataset -shown) key)
      (.replaceChildren holder)
      (append! holder
               (vector
                (when (and (not= "gist" detail) (:summary n)) (el "p.atlas-summary" {} (:summary n)))
                (when (:revised n) (el "p.atlas-revised" {} "Revised: " (:note (:revised n))))
                (when (and (:format @state) (not= kind (:format @state)) kind (= "full" detail))
                  (el "p.atlas-note" {} "No " (:format @state) " here yet, so this is the " kind
                      ". Ask for it with the dashed button above."))
                (when-not (tree/filled? n)
                  (el "p.atlas-note" {} "Only the gist exists so far. Ask to go deeper, and the rest is written."))))
      (when (and kind (not= "interactive" kind) (= "full" detail))
        (let [rep (get (:representations n) kind)
              box (el "div.atlas-rep" {:data-kind kind})]
          (.append holder box)
          (body/render! box (:format rep) (:body rep) (str focus "#" kind))))
      (.replaceChildren answers)
      (when (and (= "full" detail) (seq (:qa n)))
        (.append answers
                 (el "div.atlas-qa" {}
                     (el "h3" {} "Questions answered here")
                     (for [[i qa] (map-indexed vector (:qa n))]
                       (let [answer (el "div" {})]
                         (body/render! answer (:format qa) (:a qa) (str focus "#qa" i))
                         (el "details" {} (el "summary" {} (:q qa)) answer)))))))))

(defn- draw-frames!
  "Shows the focused node's interactive view when it is the kind shown in full; hides it otherwise."
  [focus n]
  (let [file (get-in n [:representations :interactive :file])]
    (if (and file (= "interactive" (shown-kind n)) (= "full" (:detail @state)))
      (frames/show! (region "atlas-frames") focus file (:title n))
      (frames/hide-all!))))

(defn- draw-focus! [atlas focus {:keys [expand! go-link!] :as actions}]
  (let [n (tree/node atlas focus)]
    (fill! "atlas-focus-head"
           (el "p.atlas-edge" {} (if (= "root" (:edgeType n)) "the whole" (:edgeType n))
               (when (seq (:children n)) (str " · children in " (:childOrder n) " order")))
           (el "h2" {:id "atlas-title" :tabindex "-1"} (:title n))
           (el "p.atlas-gist" {} (:gist n))
           (chips atlas focus n actions))
    (draw-body! focus n)
    (draw-frames! focus n)
    (fill! "atlas-focus-foot"
           (when (seq (:links n))
             (el "p.atlas-links" {} "See also: "
                 (for [link (:links n)
                       :let [to (tree/node atlas (:to link))]
                       :when to]
                   (el "button" {:type "button" :onclick #(go-link! (:to link)) :title (:gist to)}
                       (:type link) " → " (:title to)))))
           (if (requests/awaiting? atlas "expand" focus nil)
             (el "button.atlas-expand" {:type "button" :disabled true :title "Already asked; the answer appears here when it is ready"}
                 "Asked to go deeper …")
             (el "button.atlas-expand" {:type "button" :onclick expand!}
                 (if (tree/filled? n) "Go deeper here" "Write this node"))))))

(defn- draw-neighbours! [atlas focus actions]
  (let [left (tree/sibling atlas focus -1)
        right (tree/sibling atlas focus 1)]
    (fill! "atlas-prev" (when left (card atlas left "← previous" actions)))
    (fill! "atlas-next" (when right (card atlas right "next →" actions)))
    (fill! "atlas-children"
           (when (seq (tree/children atlas focus))
             (vector (el "h3" {} "Inside this")
                   (el "div.atlas-cards" {} (for [c (tree/children atlas focus)] (card atlas c nil actions))))))))

(defn- settings-note [settings]
  (when settings (el "span.atlas-settings" {} "with " settings)))

(defn draw-settings!
  "Shows beside the composer which settings of the interactive on screen go
  along with what the reader sends, and lets them leave those out.
  While a view moves by itself this runs every second, so the button stays the
  same element: it keeps the focus."
  [{:keys [toggle-settings!]}]
  (let [settings (when-not (= "comment" (.-value (region "atlas-compose-type")))   ; a note is never sent
                   (frames/shown-settings))
        line (region "atlas-compose-settings")
        left-out? (:without-settings @state)]
    (if-not settings
      (.replaceChildren line)
      (do (when-not (.hasChildNodes line)
            (append! line (vector (el "span" {})
                                  (el "button.atlas-inline" {:type "button" :onclick toggle-settings!}))))
          (set! (.-textContent (.querySelector line "span")) (if left-out? "" (str "Sent along: " settings " ")))
          (set! (.-textContent (.querySelector line "button")) (if left-out? "Send your settings along" "leave out"))))))

(defn- request-row [atlas focus r {:keys [go!]}]
  (let [{:keys [type node kind text settings]} (:value r)
        n (when node (tree/node atlas node))]
    (el (str "li.atlas-request" (if (= node focus) ".atlas-request-here" ""))
        {:data-state (:state r) :data-request (:id r)}
        (el "span.atlas-request-state" {} (:state r))
        (el "span" {} (get request-labels type) (when kind (str " as " kind)) (when text (str ": " text)))
        (settings-note settings)
        (when (and n (not= node focus))
          (el "button.atlas-inline" {:type "button" :onclick #(go! node)} "on " (:title n)))
        (when (:note r) (el "span.atlas-request-note" {} (:note r)))
        (for [target (:by r)
              :let [[id by-kind] (.split target "#")
                    to (tree/node atlas id)]
              :when to]
          (el "button.atlas-inline" {:type "button" :onclick #(go! id by-kind)}
              "→ " (:title to) (when by-kind (str " (" by-kind ")")))))))

(defn- draw-requests! [atlas focus {:keys [remove-draft! send-round!] :as actions}]
  (let [drafts (requests/drafts)
        rows (requests/all atlas)]
    (fill! "atlas-drafts"
           (when (seq drafts)
             (vector
              (el "h3" {} "In this round, not sent yet")
              (el "ul" {}
                  (for [d drafts
                        :let [n (tree/node atlas (:node d))]]
                    (el "li.atlas-request" {:data-state "draft"}
                        (el "span.atlas-request-state" {} "draft")
                        (el "span" {} (get request-labels (:type d)) ": " (:text d)
                            (when n (str " (on " (:title n) ")")))
                        (settings-note (:settings d))
                        (el "button.atlas-inline" {:type "button" :onclick #(remove-draft! (:id d))} "remove"))))
              (el "button.atlas-send" {:type "button" :onclick send-round!}
                  "Send round (" (count drafts) ")"))))
    (fill! "atlas-sent"
           (when (seq rows)
             (vector (el "h3" {} "Requests and notes")
                   (el "ul" {} (for [r rows] (request-row atlas focus r actions))))))))

(defn- draw-overview! [atlas focus {:keys [go! toggle-overview!]}]
  (let [box (region "atlas-overview")
        branch (fn branch [id]
                 (let [n (tree/node atlas id)]
                   (el "li" {}
                       (el (str "button.atlas-overview-node" (if (= id focus) ".atlas-here" ""))
                           {:type "button" :onclick #(do (toggle-overview!) (go! id))}
                           (el "strong" {} (:title n)) " " (el "span" {} (:gist n)) (badge-new atlas id))
                       (when (seq (:children n)) (el "ul" {} (for [c (:children n)] (branch c)))))))]
    (set! (.-hidden box) (not (:overview @state)))
    (.replaceChildren box)
    (when (:overview @state)
      (append! box (vector (el "div.atlas-overview-head" {}
                             (el "h2" {} "The whole map")
                             (el "button" {:type "button" :onclick toggle-overview!} "Close"))
                         (el "ul.atlas-tree" {} (branch (:root atlas))))))))

;; ---- the page ---------------------------------------------------------------------

(defn mount!
  "Builds the page's fixed skeleton inside #atlas. `actions` as in `render!`;
  the composer's listeners are attached here, once."
  [{:keys [compose! composer-typed!] :as actions}]
  (let [text (el "textarea" {:id "atlas-compose-text" :rows "2" :aria-label "Your question, flag or note"
                             :placeholder "Ask about this node, flag what is wrong or confusing, or leave yourself a note"
                             :oninput #(composer-typed! (.. % -target -value))})]
    (set! (.-value text) (st/stored "composer" ""))
    (append! (region "atlas")
             (vector
              (el "header" {:id "atlas-head"})
              (el "p" {:id "atlas-empty" :hidden true} "The map is being drawn. Its outline appears here in a moment.")
              (el "div" {:id "atlas-map" :hidden true}
                  (el "nav" {:id "atlas-crumbs" :aria-label "Path from the whole"})
                  (el "section" {:id "atlas-things-to-try"})
                  (el "div.atlas-stage" {}
                      (el "aside" {:id "atlas-prev"})
                      (el "main" {:id "atlas-focus"}
                          (el "div" {:id "atlas-focus-head"})
                          (el "div" {:id "atlas-body"})
                          (el "div" {:id "atlas-frames"})
                          (el "div" {:id "atlas-answers"})
                          (el "div" {:id "atlas-focus-foot"}))
                      (el "aside" {:id "atlas-next"}))
                  (el "section" {:id "atlas-children"})
                  (el "section" {:id "atlas-requests" :aria-label "Requests"}
                      (el "div.atlas-composer" {}
                          (el "select" {:id "atlas-compose-type" :aria-label "Kind of input"
                                        :onchange #(draw-settings! actions)}
                              (el "option" {:value "question"} "Question (sent with the round)")
                              (el "option" {:value "flag"} "Flag: wrong or confusing (sent with the round)")
                              (el "option" {:value "rerepresent"} "Explain differently (sent now)")
                              (el "option" {:value "comment"} "Note to self (never sent)"))
                          text
                          (el "button" {:type "button" :id "atlas-compose-add" :onclick compose!} "Add"))
                      (el "p" {:id "atlas-compose-settings"})
                      (el "div" {:id "atlas-drafts"})
                      (el "div" {:id "atlas-sent"}))
                  (el "p.atlas-keys" {}
                      "Keys: arrows or h j k l move · n p read on and back · 1–8 or f format · + − detail · o overview · backspace back"))
              (el "div" {:id "atlas-overview" :hidden true})))))

(defn render!
  "Redraws every region from the state. Pre: `mount!` ran.
  `actions` maps names to the functions the controls call (see atlas.main)."
  [actions]
  (let [{:keys [atlas focus]} @state
        drawn? (boolean (and atlas focus (tree/node atlas focus)))]
    (set! (.-hidden (region "atlas-empty")) drawn?)
    (set! (.-hidden (region "atlas-map")) (not drawn?))
    (when atlas (draw-head! atlas actions))
    (when drawn?
      (draw-crumbs! atlas focus actions)
      (draw-things-to-try! atlas focus actions)
      (draw-focus! atlas focus actions)
      (draw-neighbours! atlas focus actions)
      (draw-settings! actions)
      (draw-requests! atlas focus actions)
      (draw-overview! atlas focus actions))))
