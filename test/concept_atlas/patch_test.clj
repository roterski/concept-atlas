(ns concept-atlas.patch-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [concept-atlas.patch :as patch]
            [concept-atlas.rules :as rules]
            [concept-atlas.test-support :refer [applied ctx node-op small-atlas]]))

(defn- problems [atlas ops] (:problems (patch/apply-ops atlas ops ctx)))
(defn- warnings [atlas ops] (:warnings (patch/apply-ops atlas ops ctx)))
(defn- refused-with? [atlas ops text]
  (boolean (some #(str/includes? (get % "text") text) (problems atlas ops))))

(def words-100 (str/join " " (repeat 100 "word")))
(def summary "Three short sentences stand here as the summary. They say what the node is about. They add up to enough words.")

(defn- html [body] {"format" "html" "body" body})

(deftest every-operation-applies
  (let [request {"type" "question" "node" "r.1" "text" "Why?"}
        ops [(node-op "r.3")
             {"op" "fill" "id" "r.1" "summary" summary "representations" {"explanation" (html (str "<p>" words-100 "</p>"))}}
             {"op" "setRep" "id" "r.1" "kind" "check" "rep" (html "<details><summary>Q</summary>A</details>")}
             {"op" "addQA" "id" "r.1" "q" "Why?" "a" "Because."}
             {"op" "addLink" "from" "r.1" "to" "r.2" "type" "prerequisite"}
             {"op" "revise" "id" "r.2" "note" "Shorter title" "title" "Two"}
             {"op" "setStatus" "status" "ready"}
             {"op" "setGlossary" "glossary" {"term" "definition"}}
             {"op" "resolve" "request" "req-1" "by" ["r.1" "r.1#check"] "note" "Answered as a Q&A"}]
        {:keys [atlas problems]} (patch/apply-ops small-atlas ops (assoc ctx :request-of {"req-1" request}))
        node #(get-in atlas ["nodes" %])]
    (is (empty? problems))
    (is (= ["r.1" "r.2" "r.3"] (get (node "r") "children")) "addNode appends to its parent")
    (is (= summary (get (node "r.1") "summary")))
    (is (= "ready" (get-in (node "r.1") ["representations" "explanation" "status"])) "fill marks bodies ready")
    (is (= #{"explanation" "check"} (set (keys (get (node "r.1") "representations")))) "setRep adds to what fill wrote")
    (is (= [{"q" "Why?" "a" "Because." "format" "markdown"}] (get (node "r.1") "qa")))
    (is (= [{"to" "r.2" "type" "prerequisite"}] (get (node "r.1") "links")))
    (is (= ["Two" "Shorter title"] [(get (node "r.2") "title") (get-in (node "r.2") ["revised" "note"])]))
    (is (= "ready" (get atlas "status")))
    (is (= {"term" "definition"} (get atlas "glossary")))
    (testing "resolve keeps the reader's request verbatim, beside what answered it"
      (is (= {"request" request "by" ["r.1" "r.1#check"] "note" "Answered as a Q&A" "at" (:now ctx)}
             (get-in atlas ["resolved" "req-1"]))))
    (testing "every touched node is stamped with the version this patch produces"
      (is (= [2 2 2 2] (map #(get (node %) "changed") ["r" "r.1" "r.2" "r.3"]))
          "r was touched as r.3's parent")
      (is (= 1 (get atlas "version")) "apply-ops leaves the version to map-file/update!"))))

(deftest addnode-places-a-node-by-its-id
  (is (= ["r.1" "r.9" "r.2"] (get-in (applied small-atlas [(assoc (node-op "r.9") "after" "r.1")]) ["nodes" "r" "children"])))
  (is (refused-with? small-atlas [(node-op "r.7.1")] "extends r.7, which doesn't exist"))
  (is (refused-with? small-atlas [(node-op "q")] "already has a root"))
  (is (refused-with? small-atlas [(node-op "R.1")] "id must match"))
  (is (refused-with? small-atlas [(node-op "r.1")] "already exists")))

(deftest a-refused-patch-changes-nothing-and-names-each-operation
  (let [ops [(node-op "r.3") (node-op "r.4") {"op" "fill" "id" "nope" "summary" summary "representations" {}}
             (node-op "r.5") (node-op "r.6")]
        {:keys [atlas problems]} (patch/apply-ops small-atlas ops ctx)]
    (is (nil? atlas))
    (is (= [2] (map #(get % "op") problems)))))

(deftest refusals
  (testing "an unknown node, an unknown op, a patch that isn't a list"
    (is (refused-with? small-atlas [{"op" "setRep" "id" "zz" "kind" "analogy" "rep" (html "x")}] "doesn't exist"))
    (is (refused-with? small-atlas [{"op" "splitNode" "id" "r.1"}] "unknown op"))
    (is (refused-with? small-atlas {"op" "setStatus"} "a patch is a JSON list")))
  (testing "a gist over 15 words"
    (is (refused-with? small-atlas [(node-op "r.3" :gist (str/join " " (repeat 16 "w")))] "gist has 16 words"))
    (is (empty? (problems small-atlas [(node-op "r.3" :gist (str/join " " (repeat 15 "w")))]))))
  (testing "an unknown kind or format"
    (is (refused-with? small-atlas [{"op" "setRep" "id" "r.1" "kind" "timeline" "rep" (html "x")}] "unknown kind"))
    (is (refused-with? small-atlas [{"op" "setRep" "id" "r.1" "kind" "analogy" "rep" {"format" "latex" "body" "x"}}]
                       "must be html or markdown")))
  (testing "a seventh child"
    (let [six (applied small-atlas (mapv #(node-op (str "r." %)) [3 4 5 6]))]
      (is (= 6 (count (get-in six ["nodes" "r" "children"]))))
      (is (refused-with? six [(node-op "r.7")] "7 children"))))
  (testing "a resolve for a request the reader never recorded, or one already resolved"
    (is (refused-with? small-atlas [{"op" "resolve" "request" "req-x" "by" []}] "recorded no request"))
    (let [once (:atlas (patch/apply-ops small-atlas [{"op" "resolve" "request" "req-1" "by" []}]
                                        (assoc ctx :request-of {"req-1" {"type" "expand" "node" "r"}})))]
      (is (refused-with? once [{"op" "resolve" "request" "req-1" "by" []}] "already resolved")))))

(deftest unsafe-bodies-are-refused
  (doseq [[body what] [["<script>alert(1)</script>" "a <script>"]
                       ["<p onclick=\"go()\">x</p>" "event-handler"]
                       ["<iframe srcdoc=\"x\"></iframe>" "an <iframe>"]
                       ["<img src=\"https://example.com/a.png\">" "external resource"]
                       ["<img src=\"//example.com/a.png\">" "external resource"]
                       ["<p style=\"background:url(https://example.com/a.png)\">x</p>" "external resource"]
                       ["<a href=\"javascript:go()\">x</a>" "javascript: URL"]
                       ["<button data-deeper=\"x\">x</button>" "html-channel's runtime"]]]
    (is (refused-with? small-atlas [{"op" "setRep" "id" "r.1" "kind" "contrast" "rep" (html body)}] what) body))
  (is (refused-with? small-atlas [{"op" "setRep" "id" "r.1" "kind" "contrast"
                                   "rep" {"format" "markdown" "body" "![x](https://example.com/a.png)"}}]
                     "external image"))
  (testing "ordinary markup, a link, inline SVG and prose that mentions JavaScript are fine"
    (is (empty? (problems small-atlas
                          [{"op" "setRep" "id" "r.1" "kind" "contrast"
                            "rep" (html (str "<p style=\"color:var(--hc-muted)\">JavaScript: see <a href=\"https://example.com\">this</a>.</p>"
                                             "<svg viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>"))}])))))

(deftest warnings-do-not-stop-a-patch
  (testing "a sixth child"
    (let [five (applied small-atlas (mapv #(node-op (str "r." %)) [3 4 5]))
          {:keys [atlas warnings]} (patch/apply-ops five [(node-op "r.6")] ctx)]
      (is (some? atlas))
      (is (= [{"op" 0 "text" "r: 6 children; 5 or fewer are advised"}] warnings))))
  (testing "a body outside its advised length"
    (let [ws (warnings small-atlas [{"op" "setRep" "id" "r.1" "kind" "explanation" "rep" (html "<p>Too short.</p>")}])]
      (is (= ["r.1: explanation has 2 words; 80–220 are advised"] (map #(get % "text") ws)))))
  (testing "a diagram without a Mermaid block, or with one that names no diagram type"
    (is (str/includes? (get (first (warnings small-atlas [{"op" "setRep" "id" "r.1" "kind" "diagram" "rep" (html "<p>none</p>")}])) "text")
                       "no Mermaid block"))
    (is (str/includes? (get (first (warnings small-atlas [{"op" "setRep" "id" "r.1" "kind" "diagram"
                                                           "rep" (html "<pre data-viz=\"mermaid\">A --> B</pre>")}])) "text")
                       "not a Mermaid diagram keyword"))
    (is (empty? (warnings small-atlas [{"op" "setRep" "id" "r.1" "kind" "diagram"
                                        "rep" {"format" "markdown" "body" "```mermaid\nflowchart TD\n  A --> B\n```"}}])))))

(deftest markup-inside-a-viz-block-is-refused
  (testing "HTML would read these as tags and drop them, so the diagram or formula silently loses text"
    (doseq [[body tag] [["<pre data-viz=\"mermaid\">flowchart TD\n  A[\"one<br/>two\"] --> B</pre>" "<br/>"]
                        ["<pre data-viz=\"mermaid\">flowchart TD\n  A[\"List<String>\"] --> B</pre>" "<String>"]
                        ["<pre data-viz=\"mermaid\">classDiagram\n  class Shape{\n    <<interface>>\n  }</pre>" "<interface>"]
                        ["<p>x</p><pre data-viz=\"katex\">a<b</pre>" "<b"]
                        ["<span data-viz=\"katex\">x<y</span>" "<y"]]]
      (is (refused-with? small-atlas [{"op" "setRep" "id" "r.1" "kind" "diagram" "rep" (html body)}]
                         (str "holds " tag ", which the page reads as a tag"))
          body)))
  (testing "the same written so the page keeps it, and markup outside the block, are fine"
    (doseq [body ["<pre data-viz=\"mermaid\">flowchart TD\n  A[\"one&lt;br/&gt;two\"] --> B</pre>"
                  "<pre data-viz=\"mermaid\">flowchart LR\n  A <--> B\n  B <-- C</pre>"
                  "<p>See <em>below</em>.</p><pre data-viz=\"katex\">a &lt; b \\le c</pre>"]]
      (is (empty? (problems small-atlas [{"op" "setRep" "id" "r.1" "kind" "diagram" "rep" (html body)}])) body))
    (is (empty? (problems small-atlas [{"op" "setRep" "id" "r.1" "kind" "diagram"
                                        "rep" {"format" "markdown" "body" "```mermaid\nflowchart TD\n  A[\"one<br/>two\"] --> B\n```"}}]))
        "a Markdown fence keeps its text as it is"))
  (testing "a Q&A answer is checked the same way"
    (is (refused-with? small-atlas [{"op" "addQA" "id" "r.1" "q" "Q?" "format" "html"
                                     "a" "<pre data-viz=\"mermaid\">flowchart TD\n  A[\"x<br>y\"] --> B</pre>"}]
                       "a Q&A answer's mermaid block holds <br>"))))

(deftest a-field-of-the-wrong-shape-is-a-problem-not-a-crash
  (testing "a representation that is a string"
    (is (= [{"op" 1 "text" (str "each representation must be an object with format and body, "
                                "as in {\"analogy\": {\"format\": \"html\", \"body\": \"…\"}}")}]
           (problems small-atlas [(node-op "r.3")
                                  {"op" "fill" "id" "r.1" "summary" summary "representations" {"analogy" "just text"}}]))))
  (testing "a shape no specific check foresaw is still reported on its operation"
    (let [ps (problems small-atlas [(node-op "r.3") (node-op "r.4" :representations "not an object")])]
      (is (= [1] (map #(get % "op") ps)))
      (is (str/includes? (get (first ps) "text") "a field has the wrong shape")))))

(defn- interactive [body] [{"op" "setRep" "id" "r.1" "kind" "interactive" "rep" (html body)}])

(deftest an-interactive-view-may-hold-a-script-and-loads-only-pinned-libraries
  (let [ok #(empty? (problems small-atlas (interactive (str "<div data-instrument=\"a\"></div>" %))))
        refused? #(refused-with? small-atlas (interactive (str "<div data-instrument=\"a\"></div>" %1)) %2)]
    (is (ok "<style>p{}</style><script>document.body.onclick = () => 1</script>"))
    (is (ok "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg><p>See http://example.com</p>") "naming a URL doesn't load it")
    (is (ok "<script src=\"https://cdn.jsdelivr.net/npm/d3@7.9.0/dist/d3.min.js\"></script>"))
    (is (ok "<script type=module>import * as T from 'https://cdn.jsdelivr.net/npm/@scope/x@1.2.3/+esm'</script>"))
    (testing "another host, or no exact version, is refused by name"
      (is (refused? "<script src=\"https://unpkg.com/d3@7.9.0\"></script>" "https://unpkg.com/d3@7.9.0"))
      (is (refused? "<script src=\"https://cdn.jsdelivr.net/npm/d3@7\"></script>" "exact version"))
      (is (refused? "<script src=\"https://cdn.jsdelivr.net/npm/d3@7.9.0@evil/../../x\"></script>x<script>fetch('//evil.example/a')</script>" "//evil.example/a"))
      (is (refused? "<script type=module>import('https://esm.sh/three')</script>" "https://esm.sh/three")))
    (testing "what a frame can't do is refused with a reason"
      (is (refused? "<iframe src=\"x\"></iframe>" "an <iframe>"))
      (is (refused? "<a href=\"https://example.com\">x</a>" "a link to another site"))
      (is (refused? "<script>localStorage.x = 1</script>" "saveState"))
      (is (refused? "<!doctype html><body>x</body>" "a whole document"))
      (is (refused? "<body class=\"x\">x" "a whole document"))
      (is (refused? "<script>x.innerHTML = `<iframe src=\"${u}\"></iframe>`</script>" "an <iframe>"))
      (is (refused? "<style>p{min-height:100vh}</style>" "100vh")))
    (testing "a comparison isn't a tag"
      (is (ok "<script>while (tail < head && n <base) m = i < body.length || a <meta.b; if (b < a) c = '//x'</script>")))
    (is (refused-with? small-atlas (interactive "<p>nothing to drive</p>") "marks nothing as an instrument"))
    (testing "a type isn't an element, and an element with an attribute is"
      (is (ok "<script>/** @returns {Promise<object>} {Array<object | null>} */ if (n <base && c => d) x = 1</script>"))
      (is (refused? "<object data=\"x.svg\"></object>" "an <iframe>, <object>"))
      (is (refused? "<meta\n name=\"hc-libs\" content=\"d3\">" "<meta>"))
      (is (refused? "<object hidden type=x>" "<object>"))
      (is (refused? "<base href='/x/'>" "<base>")))
    (testing "naming a source isn't loading it"
      (is (ok "<p>Data from https://example.com/a</p><script>// constants from https://en.wikipedia.org/wiki/G\n// import https://example.com/b</script>"))
      (is (refused? "<script type=module>import x from \"https://esm.sh/a\"</script>" "https://esm.sh/a"))
      (is (refused? "<script type=module>import 'https://esm.sh/b'</script>" "https://esm.sh/b"))
      (is (refused? "<style>@import url(https://example.com/c.css)</style>" "https://example.com/c.css")))
    (testing "every other kind still refuses a script"
      (doseq [kind (disj rules/kinds "interactive")]
        (is (refused-with? small-atlas [{"op" "setRep" "id" "r.1" "kind" kind "rep" (html "<script>1</script>")}] "a <script>") kind)))))
