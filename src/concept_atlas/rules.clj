(ns concept-atlas.rules
  "What a map's content must and should satisfy, in one place.
  `apply` runs these on the nodes a patch touched, `check` on every node.

  A finding is {:level :refuse|:warn, :text \"…\"}. A :refuse finding keeps a
  patch out of the map; a :warn finding is reported and the patch applies."
  (:require [clojure.string :as str]))

(def kinds #{"explanation" "analogy" "diagram" "example" "check" "formal" "contrast" "interactive"})
(def formats #{"html" "markdown"})
(def rep-statuses #{"ready" "stub"})
(def map-statuses #{"filling" "ready"})
(def edge-types #{"root" "part-of" "kind-of" "how-step"})
(def child-orders #{"sequence" "causal" "importance"})
(def link-types #{"prerequisite" "is-a" "part-of" "causes" "contrasts-with" "example-of"})

(def max-gist-words 15)
(def max-children 6)            ; a seventh is refused
(def advised-children 5)        ; a sixth is warned about

(def advised-words
  "Word ranges a body is warned about when outside them; other kinds have none."
  {"summary" [15 90] "explanation" [80 220] "analogy" [40 120]})

(def mermaid-keywords
  #{"graph" "flowchart" "sequenceDiagram" "classDiagram" "stateDiagram" "stateDiagram-v2" "erDiagram"
    "gantt" "pie" "mindmap" "timeline" "journey" "gitGraph" "quadrantChart" "requirementDiagram"
    "sankey-beta" "xychart-beta" "block-beta" "packet-beta" "architecture-beta" "C4Context"})

(defn blank? [s] (or (not (string? s)) (str/blank? s)))

(defn word-count
  "Words in `text`, markup removed."
  [text]
  (count (re-seq #"\S+" (str/replace (str text) #"<[^>]*>" " "))))

(def ^:private unsafe-patterns
  "What a body may not contain. The viewer sanitizes bodies too: this check is
  what tells the agent, before the reader sees anything."
  [[#"(?i)<\s*script\b" "a <script>"]
   [#"(?i)<\s*iframe\b" "an <iframe>"]
   [#"(?i)<\s*(object|embed|link|style|base|meta|form)\b" "an <object>, <embed>, <link>, <style>, <base>, <meta> or <form> element"]
   [#"(?i)<[^>]*\son[a-z]+\s*=" "an event-handler attribute (on…=)"]
   [#"(?i)<[^>]*\bdata-(decision|deeper|choice)\b" "a data-decision, data-deeper or data-choice attribute, which html-channel's runtime would act on"]
   [#"(?i)<[^>]*\b(src|srcset|poster|data)\s*=\s*[\"']?\s*(https?:)?//" "an external resource (src, srcset, poster or data pointing at another host)"]
   [#"(?i)<\s*(use|image)\b[^>]*\bhref\s*=\s*[\"']?\s*(https?:)?//" "an external resource (an SVG <use> or <image> pointing at another host)"]
   [#"(?i)<[^>]*\bstyle\s*=[^>]*url\(\s*[\"']?\s*(https?:)?//" "an external resource (a style with url(…) pointing at another host)"]
   [#"(?i)<[^>]*\b(href|src)\s*=\s*[\"']?\s*javascript\s*:" "a javascript: URL"]
   [#"!\[[^\]]*\]\(\s*(https?:)?//" "an external image (Markdown image pointing at another host)"]])

(defn unsafe-content
  "A description of each thing in `body` that would be refused; empty when it is safe."
  [body]
  (for [[re what] unsafe-patterns :when (re-find re (str body))] what))

(def ^:private viz-block-re
  #"(?is)<(pre|span)\b[^>]*\bdata-viz\s*=\s*[\"']?([a-z-]+)[\"']?[^>]*>(.*?)</\1\s*>")

(defn viz-markup
  "[lib text] for each data-viz block in `body` whose source holds something an
  HTML parser reads as a tag: `<` before a letter, `/`, `!` or `?`, such as
  `<br/>` in a Mermaid label or `a<b` in TeX. The page takes it as markup, so
  the block renders without it, and nothing says so."
  [body]
  (for [[_ _ lib src] (re-seq viz-block-re (str body))
        :let [tag (re-find #"<[A-Za-z/!?][^\s>]*>?" src)]
        :when tag]
    [lib tag]))

(defn- viz-markup-findings [what body]
  (for [[lib tag] (viz-markup body)]
    {:level :refuse
     :text (str what "'s " lib " block holds " tag ", which the page reads as a tag and drops; write it as "
                (str/replace tag "<" "&lt;")
                (when (= "mermaid" lib) ", or put the diagram in a markdown body's ```mermaid fence"))}))

(defn mermaid-source
  "The first Mermaid block in `body`: a <pre data-viz=\"mermaid\"> or a ```mermaid fence. nil when none."
  [body]
  (or (second (re-find #"(?is)<pre[^>]*data-viz\s*=\s*[\"']?mermaid[\"']?[^>]*>(.*?)</pre>" (str body)))
      (second (re-find #"(?s)```mermaid[^\n]*\n(.*?)```" (str body)))))

(def ^:private interactive-refusals
  "What an interactive view may not contain. Its frame would block or ignore
  these; refusing them says why nothing would happen."
  [[#"(?i)<!doctype|<(html|head|body)(\s[^<>]*)?>" "a whole document; give only what goes inside <body>"]
   ;; object, base and meta do nothing without an attribute, and `Promise<object>` is a type
   [#"(?i)<(iframe|embed)(\s[^<>]*)?/?>|<(object|base|meta)\s+([a-z][\w:-]*\s+)*[a-z][\w:-]*\s*=(?![=>])" "an <iframe>, <object>, <embed>, <base> or <meta> element"]
   [#"(?i)<a\s[^<>]*\bhref\s*=\s*[\"']?\s*(https?:)?//" "a link to another site, which a frame can't open; put it in the node's explanation"]
   [#"\b(localStorage|sessionStorage|indexedDB)\b" "browser storage, which a frame doesn't have; use htmlChannel.saveState"]
   [#"(?i)\b100[dsl]?vh\b" "100vh: a frame is as tall as its content, so it would grow without end; use px or aspect-ratio"]])

(def ^:private loaded-url-re
  "A URL the browser would load: in src, a stylesheet's href, an import, fetch or url().
  After from and import only a quoted one: \"constants from https://…\" names a source."
  #"(?i)(?:\bsrc\s*=\s*|<\s*link\b[^>]*?\bhref\s*=\s*|\bfrom\s*(?=[\"'`])|\bimport\s*\(?\s*(?=[\"'`])|\bfetch\s*\(\s*|\burl\(\s*)[\"'`]?\s*((?:https?:)?//[^\s\"'`)>]+)")

(def ^:private pinned-cdn-re
  #"https://cdn\.jsdelivr\.net/(npm/(@[^/@]+/)?[^/@]+|gh/[^/@]+/[^/@]+)@\d+\.\d+\.\d+[^/]*(/.*)?")

(defn- refuse [text] {:level :refuse :text text})
(defn- warn [text] {:level :warn :text text})

(defn- words-finding [what text]
  (when-let [[lo hi] (advised-words what)]
    (let [n (word-count text)]
      (when (or (< n lo) (> n hi))
        (warn (str what " has " n " words; " lo "–" hi " are advised"))))))

(defn- interactive-findings [{:strs [format body file]}]
  (cond
    file []                             ; stored by an earlier patch, which was checked
    (blank? body) [(refuse "interactive has no body")]
    :else
    (concat
     (when (not= "html" format) [(refuse (str "interactive has format " (pr-str format) "; it must be html"))])
     (for [[re what] interactive-refusals :when (re-find re body)] (refuse (str "interactive contains " what)))
     (for [url (distinct (map second (re-seq loaded-url-re body)))
           :when (not (re-matches pinned-cdn-re url))]
       (refuse (str "interactive loads " url "; it may load only from https://cdn.jsdelivr.net, at an exact version (npm/name@1.2.3/…)")))
     (viz-markup-findings "interactive" body)
     (when-not (re-find #"(?i)\bdata-(instrument|statechart)\b" body)
       [(refuse "interactive marks nothing as an instrument: put data-instrument=\"NAME\" on what the reader drives, so the check can try it")]))))

(defn representation-findings
  "Findings for one representation of kind `kind`."
  [kind {:strs [format body status] :as rep}]
  (cond
    (not (kinds kind)) [(refuse (str "unknown kind " (pr-str kind) "; kinds are " (str/join ", " (sort kinds))))]
    (not (map? rep)) [(refuse (str kind " must be an object with format and body"))]
    (not (rep-statuses status)) [(refuse (str kind " has status " (pr-str status) "; it must be ready or stub"))]
    (= "stub" status) []
    (= "interactive" kind) (interactive-findings rep)
    :else
    (remove nil?
            (concat
             [(when-not (formats format)
                (refuse (str kind " has format " (pr-str format) "; it must be html or markdown")))
              (when (blank? body) (refuse (str kind " has no body")))]
             (for [what (unsafe-content body)] (refuse (str kind " contains " what)))
             (viz-markup-findings kind body)
             [(words-finding kind body)
              (when (and (= "diagram" kind) (not (blank? body)))
                (let [src (mermaid-source body)
                      head (some-> src str/trim (str/split #"[\s;:]" 2) first)]
                  (cond
                    (nil? src) (warn "diagram holds no Mermaid block (<pre data-viz=\"mermaid\"> or a ```mermaid fence)")
                    (not (mermaid-keywords head)) (warn (str "diagram's Mermaid block starts with " (pr-str head)
                                                             ", not a Mermaid diagram keyword")))))]))))

(defn node-findings
  "Findings for the node `id` of `atlas`. Pre: the node exists."
  [atlas id]
  (let [{:strs [title gist edgeType children childOrder summary representations qa]} (get-in atlas ["nodes" id])
        n (count children)]
    (remove nil?
            (concat
             [(when (blank? title) (refuse "title is missing"))
              (when (blank? gist) (refuse "gist is missing"))
              (when (and (not (blank? gist)) (> (word-count gist) max-gist-words))
                (refuse (str "gist has " (word-count gist) " words; the limit is " max-gist-words)))
              (when-not (edge-types edgeType)
                (refuse (str "edgeType is " (pr-str edgeType) "; it must be one of " (str/join ", " (sort edge-types)))))
              (when-not (child-orders childOrder)
                (refuse (str "childOrder is " (pr-str childOrder) "; it must be one of " (str/join ", " (sort child-orders)))))
              (when-not (vector? children) (refuse "children must be a list"))
              (when (> n max-children)
                (refuse (str n " children; a node holds at most " max-children
                             ", and more than " advised-children " means an intermediate level is missing")))
              (when (= n max-children)
                (warn (str n " children; " advised-children " or fewer are advised")))
              (when (and (some? summary) (blank? summary)) (refuse "summary is empty"))
              (when-not (blank? summary) (words-finding "summary" summary))]
             (for [what (unsafe-content summary)] (refuse (str "summary contains " what)))
             (mapcat (fn [[kind rep]] (representation-findings kind rep)) representations)
             (for [{:strs [q a format]} qa
                   finding (concat [(when (blank? q) (refuse "a Q&A entry has no question"))
                                    (when (blank? a) (refuse "a Q&A entry has no answer"))
                                    (when-not (formats format) (refuse "a Q&A entry's format must be html or markdown"))]
                                   (for [what (unsafe-content a)] (refuse (str "a Q&A answer contains " what)))
                                   (viz-markup-findings "a Q&A answer" a))]
               finding)))))

(defn parent-id
  "The id of `id`'s parent: `id` minus its last segment; nil for a root id."
  [id]
  (when-let [i (str/last-index-of id ".")] (subs id 0 i)))

(defn atlas-findings
  "Findings for the whole atlas, as {:node id-or-nil :level :text}: its top-level
  fields, the tree's consistency, then every node."
  [{:strs [version status root glossary nodes resolved] :as atlas}]
  (let [top (fn [text] {:node nil :level :refuse :text text})]
    (concat
     (remove nil?
             [(when-not (every? #(contains? atlas %) ["concept" "audience" "goal" "version" "status" "root" "glossary" "nodes" "resolved"])
                (top "a top-level field is missing: concept, audience, goal, version, status, root, glossary, nodes and resolved are required"))
              (when-not (every? #(string? (get atlas %)) ["concept" "audience" "goal"])
                (top "concept, audience and goal must be text"))
              (when-not (integer? version) (top "version must be an integer"))
              (when-not (map-statuses status) (top (str "status is " (pr-str status) "; it must be filling or ready")))
              (when-not (map? glossary) (top "glossary must be an object"))
              (when-not (map? resolved) (top "resolved must be an object"))
              (when (and (seq nodes) (not (contains? nodes root))) (top (str "root " (pr-str root) " is not a node")))])
     (for [[id node] (sort-by key nodes)
           finding (concat
                    (when (and (not= id root) (not (some #{id} (get-in nodes [(parent-id id) "children"]))))
                      [{:level :refuse :text "is not listed among its parent's children"}])
                    (for [c (get node "children") :when (not (contains? nodes c))]
                      {:level :refuse :text (str "lists a child that doesn't exist: " c)})
                    (node-findings atlas id))]
       (assoc finding :node id)))))
