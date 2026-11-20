(ns atlas.body
  "Shows a body written by an agent: HTML or Markdown, sanitized, with its
  Mermaid and KaTeX blocks rendered.

  Invariant: nothing an agent wrote reaches the DOM as markup unless DOMPurify
  cleaned it first. When DOMPurify didn't load, a body is shown as plain text.
  `concept-atlas apply` refuses unsafe bodies before they reach the map; this
  is the second line, for a map.json edited by hand.")

(def ^:private purify-config
  {:ALLOW_DATA_ATTR false               ; data-decision, data-deeper and data-choice would reach html-channel's runtime
   :ADD_ATTR ["data-viz"]
   :FORBID_TAGS ["style" "form" "input" "button" "textarea" "select" "iframe" "object" "embed" "link" "meta" "base"]})

(defn- local-reference? [url] (or (.startsWith url "#") (.startsWith url "data:")))

(defn- drop-external-resources!
  "DOMPurify hook: an element may load nothing from another host. Links stay,
  and open in a new tab."
  [el]
  (when (.hasAttribute el "src")
    (when-not (.startsWith (.getAttribute el "src") "data:") (.removeAttribute el "src")))
  (doseq [attr ["srcset" "poster"]] (.removeAttribute el attr))
  (if (= "A" (.-tagName el))
    (when (.hasAttribute el "href")
      (.setAttribute el "target" "_blank")
      (.setAttribute el "rel" "noopener noreferrer"))
    (doseq [attr ["href" "xlink:href"]]
      (when (and (.hasAttribute el attr) (not (local-reference? (.getAttribute el attr))))
        (.removeAttribute el attr)))))

(def ^:private hooked (atom false))

(defn- sanitize
  "`html` cleaned, or nil when DOMPurify isn't loaded."
  [html]
  (when-let [purify js/window.DOMPurify]
    (when-not @hooked
      (.addHook purify "afterSanitizeAttributes" drop-external-resources!)
      (reset! hooked true))
    (.sanitize purify html purify-config)))

(defn- markup
  "The body as unsanitized HTML: Markdown goes through marked; nil when it isn't loaded."
  [format text]
  (if (= "markdown" format)
    (when-let [marked js/window.marked] (.parse marked text))
    text))

(defn- report! [message source]
  (when-let [f (some-> js/window.htmlChannel .-reportError)] (f "viz" message source)))

(defn- notice! [block text]
  (let [n (js/document.createElement "div")]
    (set! (.-className n) "hc-viz-error")
    (set! (.-textContent n) text)
    (.after block n)))

(defn- failed!
  "A block didn't render: its source stays visible, a notice follows it, and
  the agent is told through html-channel."
  [block lib source message]
  (let [text (str lib " in " source ": " message)]
    (notice! block text)
    (report! text source)))

(defn- fences->blocks!
  "Markdown fences ```mermaid and ```math become the blocks the HTML form uses."
  [root]
  (doseq [[lang lib] [["mermaid" "mermaid"] ["math" "katex"]]]
    (doseq [code (.querySelectorAll root (str "pre > code.language-" lang))]
      (let [pre (.-parentElement code)]
        (set! (.. pre -dataset -viz) lib)
        (set! (.-textContent pre) (.-textContent code))))))

(def ^:private diagram-count (atom 0))

(defn ^:async render-mermaid!
  "Draws each Mermaid block. Every diagram gets an id of its own: the kit's
  adapter reuses ids from call to call, so a second call erases the first's
  diagrams."
  [blocks source]
  (try
    (let [adapter (js-await (js/import "/_kit/viz/mermaid.mjs"))
          mermaid (js-await (.ready_BANG_ adapter))]
      (doseq [pre blocks]
        (try
          (let [{:keys [svg]} (js-await (.render mermaid (str "atlas-diagram-" (swap! diagram-count inc))
                                                 (.-textContent pre)))
                holder (js/document.createElement "div")]
            (set! (.-className holder) "hc-viz")
            (set! (.-innerHTML holder) svg)
            (.after pre holder)
            (set! (.-hidden pre) true))
          (catch :default e
            (failed! pre "mermaid" source (.trim (str (or (.-message e) e))))))))
    (catch :default e
      (doseq [pre blocks] (failed! pre "mermaid" source (str "the renderer didn't load: " (.-message e)))))))

(defn ^:async render-katex! [blocks source]
  (try
    (let [adapter (js-await (js/import "/_kit/viz/katex.mjs"))]
      (js-await (.render_BANG_ adapter blocks (fn [block _ message] (failed! block "katex" source message)))))
    (catch :default e
      (doseq [b blocks] (failed! b "katex" source (str "the renderer didn't load: " (.-message e)))))))

(defn render!
  "Fills `container` with the body `text` in `format` (\"html\" or \"markdown\").
  `source` names the body in error reports, such as \"r.2#diagram\"."
  [container format text source]
  ;; atlas.css contains this box: nothing inside it, fixed-position or not, can cover the viewer
  (.add (.-classList container) "atlas-agent-content")
  (let [clean (some-> (markup format text) sanitize)]
    (if (nil? clean)
      (do (.add (.-classList container) "atlas-plain")
          (set! (.-textContent container) text))
      (do (set! (.-innerHTML container) clean)
          (fences->blocks! container)
          (let [of (fn [lib] (js/Array.from (.querySelectorAll container (str "[data-viz=\"" lib "\"]"))))
                mermaid (of "mermaid")
                katex (of "katex")]
            (when (seq mermaid) (render-mermaid! mermaid source))
            (when (seq katex) (render-katex! katex source)))))))
