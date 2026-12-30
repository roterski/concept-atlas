(ns concept-atlas.cli-test
  "The command as an agent runs it: a process, its JSON and its exit code."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [cheshire.core :as json]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [concept-atlas.channel :as channel]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.test-support :refer [node-op record! send-request! temp-root]]
            [concept-atlas.viewer :as viewer]))

(def ^:private bb (str (fs/which "bb")))

(defn- env [root extra]
  (merge (into {} (remove (fn [[k _]] (or (str/starts-with? k "CLAUDE") (str/starts-with? k "HTML_CHANNEL"))))
               (System/getenv))
         {"HTML_CHANNEL_HOME" (str (fs/path root ".state")) "HTML_CHANNEL_PORT" "18799"}
         extra))

(defn- run
  "{:exit :out :err :json} of `concept-atlas <args>` against `root`."
  [root args & {:keys [extra-env no-root]}]
  (let [r @(p/process (concat [bb "-m" "concept-atlas.cli"] args (when-not no-root ["--root" root]))
                      {:out :string :err :string :env (env root extra-env)})]
    (assoc r :json (try (json/parse-string (:out r)) (catch Exception _ nil)))))

(defn- patch-file! [root name ops]
  (let [f (str (fs/path root name))]
    (spit f (json/generate-string ops))
    f))

(defn- new-map! [root slug]
  (let [r (run root ["new" slug "--concept" "Test" "--audience" "Testers" "--goal" "Pass"])]
    (is (zero? (:exit r)) (:err r))
    (get (:json r) "dir")))

(deftest new-creates-a-map-with-its-viewer
  (let [root (temp-root)
        r (run root ["new" "alpha" "--concept" "Test" "--audience" "Testers" "--goal" "Pass"])
        dir (get (:json r) "dir")
        atlas (map-file/read-atlas dir)]
    (is (= (str (fs/canonicalize (fs/path root "atlas-alpha"))) dir))
    (is (re-matches #"http://127\.0\.0\.1:18799/[^/]+/atlas-alpha/atlas\.html" (get (:json r) "url")))
    (is (= ["Test" "Testers" "Pass" 0 "filling" nil] (map #(get atlas %) ["concept" "audience" "goal" "version" "status" "root"])))
    (is (every? #(fs/regular-file? (fs/path dir %)) (viewer/files)))
    (testing "a second new with the same slug changes nothing"
      (let [before (slurp (fs/file dir "map.json"))
            again (run root ["new" "alpha" "--concept" "Other"])]
        (is (= 1 (:exit again)))
        (is (str/includes? (:err again) "already exists"))
        (is (= before (slurp (fs/file dir "map.json"))))))
    (testing "every map gets the same viewer, byte for byte, and it holds no map data"
      (let [other (new-map! root "beta")]
        (doseq [f (viewer/files)]
          (is (= (seq (fs/read-all-bytes (fs/path dir f))) (seq (fs/read-all-bytes (fs/path other f)))) f))))
    (testing "a bad slug, and a missing concept"
      (is (= 1 (:exit (run root ["new" "Not A Slug" "--concept" "x"]))))
      (is (= 1 (:exit (run root ["new" "gamma"])))))))

(deftest new-needs-html-channel
  (let [root (temp-root)
        bin (fs/create-dirs (fs/path root "bin"))
        _ (fs/create-sym-link (fs/path bin "bb") bb)
        r (run root ["new" "alpha" "--concept" "Test"] :extra-env {"PATH" (str bin)})]
    (is (= 1 (:exit r)))
    (is (str/includes? (:err r) "needs html-channel 1.3.0 or newer"))
    (is (not (fs/exists? (fs/path root "atlas-alpha"))))))

(deftest the-root-is-html-channels-root
  (let [project (temp-root)
        r (run project ["new" "alpha" "--concept" "Test"] :no-root true
               :extra-env {"CLAUDE_PROJECT_DIR" project "HTML_CHANNEL_ROOT" "docs/maps"})]
    (is (zero? (:exit r)) (:err r))
    (is (fs/regular-file? (fs/path project "docs/maps/atlas-alpha/map.json")))))

(deftest apply-merges-a-patch-or-refuses-it-whole
  (let [root (temp-root)
        dir (new-map! root "alpha")
        ok (run root ["apply" "alpha" (patch-file! root "p1.json" [(node-op "r") (node-op "r.1")])])]
    (is (= [0 true 1 []] [(:exit ok) (get (:json ok) "applied") (get (:json ok) "version") (get (:json ok) "warnings")]))
    (testing "one bad operation among five: exit 1, the problem named by position, map.json byte-identical"
      (let [before (seq (fs/read-all-bytes (fs/path dir "map.json")))
            bad (run root ["apply" "alpha" (patch-file! root "p2.json"
                                                        [(node-op "r.2") (node-op "r.3") (node-op "r.9.1") (node-op "r.4") (node-op "r.5")])])]
        (is (= [1 false [2]] [(:exit bad) (get (:json bad) "applied") (map #(get % "op") (get (:json bad) "problems"))]))
        (is (= before (seq (fs/read-all-bytes (fs/path dir "map.json")))))))
    (testing "a patch file that is missing or isn't JSON is refused the same way"
      (is (= [1 false] ((juxt :exit #(get (:json %) "applied")) (run root ["apply" "alpha" (str (fs/path root "none.json"))]))))
      (spit (str (fs/path root "bad.json")) "[{")
      (is (= 1 (:exit (run root ["apply" "alpha" (str (fs/path root "bad.json"))])))))
    (testing "four applies started together all land"
      (let [procs (doall (for [i (range 2 6)]
                           (p/process [bb "-m" "concept-atlas.cli" "apply" "alpha"
                                       (patch-file! root (str "c" i ".json") [(node-op (str "r." i))]) "--root" root]
                                      {:out :string :err :string :env (env root {})})))]
        (is (every? zero? (map #(:exit @%) procs)))
        (is (= 5 (get (map-file/read-atlas dir) "version")))
        (is (= 5 (count (get-in (map-file/read-atlas dir) ["nodes" "r" "children"]))))))
    (testing "a map that doesn't exist is the caller's error"
      (is (str/includes? (:err (run root ["apply" "nope" (patch-file! root "p3.json" [])])) "no map at")))))

(deftest wait-and-pending-print-the-same-report
  (let [root (temp-root)]
    (new-map! root "alpha")
    (run root ["apply" "alpha" (patch-file! root "p.json" [(node-op "r") (node-op "r.1") {"op" "setStatus" "status" "ready"}])])
    (send-request! root "alpha" "req-1" {:type "expand" :node "r.1"})
    (record! root "alpha" "note-1" {:type "comment" :node "r.1" :text "private"})
    (let [waited (run root ["wait" "alpha" "--idle" "5"])
          pending (run root ["pending" "alpha"])]
      (is (= "requests" (get (:json waited) "status")))
      (is (= ["req-1"] (map #(get % "id") (get (:json waited) "requests"))))
      (is (= (:json waited) (:json pending)))
      (is (not (str/includes? (:out waited) "private")) "a comment is never printed"))
    (testing "resolving it through a patch closes it"
      (is (zero? (:exit (run root ["apply" "alpha" (patch-file! root "r.json" [{"op" "resolve" "request" "req-1" "by" ["r.1"]}])]))))
      (is (= ["idle" []] ((juxt #(get % "status") #(get % "requests")) (:json (run root ["wait" "alpha" "--idle" "1"])))))
      (is (= "private" (-> (channel/reader-entries root "alpha") last (get-in ["value" "text"]))) "the comment stays on the page"))))

(deftest open-list-check-and-guide
  (let [root (temp-root)
        dir (new-map! root "alpha")]
    (new-map! root "beta")
    (run root ["apply" "alpha" (patch-file! root "p.json" [(node-op "r") (node-op "r.1")])])
    (testing "list shows every map"
      (is (= [["alpha" 2 "Test"] ["beta" 0 "Test"]]
             (map (juxt #(get % "slug") #(get % "nodes") #(get % "concept")) (:json (run root ["list"]))))))
    (testing "open prints the url and the tree"
      (let [o (:json (run root ["open" "alpha"]))]
        (is (str/ends-with? (get o "url") "/atlas-alpha/atlas.html"))
        (is (= "r  Node r: Gist of r\n  r.1  Node r.1: Gist of r.1" (get o "tree")))))
    (testing "open --upgrade replaces the viewer and leaves the map alone"
      (let [before (slurp (fs/file dir "map.json"))]
        (spit (fs/file dir "atlas.html") "an older viewer")
        (is (zero? (:exit (run root ["open" "alpha" "--upgrade"]))))
        (is (str/includes? (slurp (fs/file dir "atlas.html")) "viewer/atlas/main.mjs"))
        (is (= before (slurp (fs/file dir "map.json"))))))
    (testing "check reports gists that run over, and exits 1"
      (let [atlas (map-file/read-atlas dir)
            long-gist (str/join " " (repeat 17 "word"))]
        (map-file/write-atlas! dir (-> atlas
                                       (assoc-in ["nodes" "r" "gist"] long-gist)
                                       (assoc-in ["nodes" "r.1" "gist"] long-gist)))
        (let [c (run root ["check" "alpha"])]
          (is (= 1 (:exit c)))
          (is (= [["r" "gist has 17 words; the limit is 15"] ["r.1" "gist has 17 words; the limit is 15"]]
                 (map (juxt #(get % "node") #(get % "text")) (get (:json c) "problems")))))))
    (testing "guide prints ATLAS.md"
      (is (= (slurp "ATLAS.md") (:out (run root ["guide"] :no-root true)))))))

(deftest the-example-map-passes-check
  (let [root (temp-root)
        dir (fs/create-dirs (fs/path root "atlas-git-history"))]
    (fs/copy "examples/git-history/map.json" (fs/path dir "map.json"))
    (is (= {"slug" "git-history" "problems" [] "warnings" []} (:json (run root ["check" "git-history"]))))))

(deftest only-one-namespace-knows-html-channel
  (is (= ["channel.clj"]
         (for [f (sort (fs/glob "src/concept_atlas" "*.clj"))
               :when (re-find #"\[html-channel\." (slurp (fs/file f)))]
           (str (fs/file-name f))))))

(deftest the-viewer-only-displays
  (testing "no patch operation is named in the viewer's source: merging happens in the command alone"
    (doseq [f (fs/glob "viewer/src" "**.cljs")
            op ["addNode" "setRep" "addQA" "addLink" "setStatus" "setGlossary"]]
      (is (not (str/includes? (slurp (fs/file f)) op)) (str op " in " f)))))

(defn- one-line-error?
  "True when a failed run said what went wrong in one line, with no stack trace."
  [r]
  (and (= 1 (:exit r))
       (= 1 (count (str/split-lines (str/trim (:err r)))))
       (not (str/includes? (:err r) "Stack trace"))))

(deftest new-takes-its-header-as-text
  (let [root (temp-root)]
    (testing "a concept that looks like a number stays text"
      (is (zero? (:exit (run root ["new" "num" "--concept" "1984" "--audience" "42" "--goal" "7"]))))
      (is (= ["1984" "42" "7"] (map #(get (map-file/read-atlas (fs/path root "atlas-num")) %) ["concept" "audience" "goal"]))))
    (testing "a missing or empty concept is refused in one line, and nothing is created"
      (doseq [args [["new" "bare" "--concept"] ["new" "empty" "--concept" ""] ["new" "blank" "--concept" "   "]]]
        (let [r (run root args)]
          (is (one-line-error? r) (pr-str args (:err r)))
          (is (not (fs/exists? (fs/path root (str "atlas-" (second args)))))))))
    (testing "check refuses a header that isn't text"
      (let [dir (fs/path root "atlas-num")]
        (map-file/write-atlas! dir (assoc (map-file/read-atlas dir) "concept" 42))
        (is (some #(= "concept, audience and goal must be text" (get % "text"))
                  (get (:json (run root ["check" "num"])) "problems")))))))

(deftest every-failure-is-one-line
  (let [root (temp-root)
        dir (new-map! root "alpha")]
    (new-map! root "beta")
    (testing "a bad option value"
      (let [r (run root ["wait" "alpha" "--idle" "abc"])]
        (is (one-line-error? r) (:err r))
        (is (str/includes? (:err r) "--idle"))))
    (testing "a map directory that can't be written"
      (fs/set-posix-file-permissions dir "r-xr-xr-x")
      (try
        (let [r (run root ["apply" "alpha" (patch-file! root "p.json" [(node-op "r")])])]
          (is (one-line-error? r) (:err r))
          (is (str/starts-with? (:err r) "concept-atlas: permission denied: ")))
        (finally (fs/set-posix-file-permissions dir "rwxr-xr-x"))))
    (testing "a corrupt map.json: every command names the file in one line"
      (spit (fs/file dir "map.json") "{\"version\": 3, \"nod")
      (doseq [args [["pending" "alpha"] ["open" "alpha"] ["check" "alpha"] ["wait" "alpha" "--idle" "1"]
                    ["apply" "alpha" (patch-file! root "q.json" [])]]]
        (let [r (run root args)]
          (is (one-line-error? r) (pr-str args (:err r)))
          (is (str/includes? (:err r) "map.json is not valid JSON") (pr-str args)))))
    (testing "list reports the bad map in its place, and still lists the others"
      (let [r (run root ["list"])]
        (is (zero? (:exit r)))
        (is (= [["alpha" true] ["beta" false]]
               (map (juxt #(get % "slug") #(contains? % "error")) (:json r))))))))
