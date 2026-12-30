(ns concept-atlas.requests-test
  (:require [cheshire.core :as json]
            [clojure.test :refer [deftest is testing]]
            [concept-atlas.example :as example]
            [concept-atlas.patch :as patch]
            [concept-atlas.requests :as requests]
            [concept-atlas.test-support :refer [ctx]]))

(defn- entry [id value] {"id" id "value" value "at" "2026-11-15T12:00:00Z"})
(defn- sent [id value] [(entry id value) (entry "deeper" id)])

(def atlas (example/build))

(deftest open-requests-are-the-targets-the-map-has-not-resolved
  (let [entries (concat (sent "req-1" {"type" "expand" "node" "r.1.1"})
                        [(entry "note-1" {"type" "comment" "node" "r.1" "text" "mine"})
                         (entry "req-2" {"type" "question" "node" "r.2" "text" "Why backward?"})
                         (entry "req-3" {"type" "flag" "node" "r.3" "text" "Unclear" "settings" "v = 5"})]
                        (sent "round-1" {"type" "round" "requests" ["req-2" "req-3"]})
                        ;; saved, but never made a target: not sent
                        [(entry "req-4" {"type" "question" "node" "r" "text" "unsent"})])]
    (is (= ["req-1" "req-2" "req-3"] (map #(get % "id") (requests/open-requests atlas entries)))
        "a round contributes its members; comments and untargeted requests never appear")
    (is (= [nil nil "v = 5"] (map #(get % "settings") (requests/open-requests atlas entries)))
        "an interactive's settings come with the request")
    (testing "a resolved request is no longer open"
      (let [resolved (:atlas (patch/apply-ops atlas [{"op" "resolve" "request" "req-2" "by" ["r.2"]}]
                                              (assoc ctx :request-of (partial requests/request-of entries))))]
        (is (= ["req-1" "req-3"] (map #(get % "id") (requests/open-requests resolved entries))))
        (is (= {"type" "question" "node" "r.2" "text" "Why backward?"}
               (get-in resolved ["resolved" "req-2" "request"])))))))

(deftest a-request-carries-its-context
  (let [entries (sent "req-1" {"type" "rerepresent" "node" "r.2" "kind" "analogy" "text" "as a river"})
        report (requests/report atlas entries)
        {:strs [path summary representation siblings children]} (get-in report ["requests" 0 "context"])]
    (is (= "requests" (get report "status")))
    (is (= ["r" "r.2"] (map #(get % "id") path)) "the path from the root")
    (is (= (get-in atlas ["nodes" "r.2" "summary"]) summary))
    (is (= ["analogy" "html"] [(get representation "kind") (get representation "format")]) "the anchored representation")
    (is (= ["r.1" "r.3" "r.4"] (map #(get % "id") siblings)))
    (is (= ["r.2.1" "r.2.2" "r.2.3" "r.2.4"] (map #(get % "id") children)))
    (is (seq (get report "glossary")) "the glossary comes with every report")
    (is (< (count (json/generate-string report {:pretty true})) 5000) "one request's report stays under 5 KB")))

(deftest a-request-about-a-node-with-an-interactive-view-names-its-file
  (let [with-view (assoc-in atlas ["nodes" "r.2" "representations" "interactive"] {"status" "ready" "file" "interactive/r.2-7.html"})
        file-in #(get (requests/context % {"type" "flag" "node" "r.2"}) "interactiveFile" :absent)]
    (is (= "interactive/r.2-7.html" (file-in with-view)))
    (is (= :absent (file-in atlas)))))

(deftest while-the-map-is-filling-only-finish-is-reported
  (let [filling (assoc atlas "status" "filling")
        expand (sent "req-1" {"type" "expand" "node" "r.1.1"})
        finish (sent "end-1" {"type" "end"})]
    (is (= ["idle" []] ((juxt #(get % "status") #(get % "requests")) (requests/report filling expand))))
    (is (= ["requests" ["req-1"]] ((juxt #(get % "status") #(map (fn [r] (get r "id")) (get % "requests")))
                                   (requests/report atlas expand)))
        "the same request is reported once the map is ready")
    (is (= ["end" ["end-1"]] ((juxt #(get % "status") #(map (fn [r] (get r "id")) (get % "requests")))
                              (requests/report filling (concat expand finish)))))))

(deftest the-digest-is-small-enough-to-read-whole
  (let [digest (requests/digest atlas)]
    (is (= [85 5] [(get digest "nodes") (get digest "filled")]))
    (is (= 85 (count (re-seq #"(?m)^\s*r[.\d]*" (get digest "tree")))) "one line per node")
    (is (re-find #"(?m)^  r\.1 \*  Objects: " (get digest "tree")) "indented by depth, filled nodes starred")
    (is (< (count (json/generate-string digest {:pretty true})) 20000))))
