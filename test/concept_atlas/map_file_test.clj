(ns concept-atlas.map-file-test
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.patch :as patch]
            [concept-atlas.test-support :refer [ctx new-map! node-op temp-root]]))

(defn- apply! [dir ops] (map-file/update! dir #(patch/apply-ops % ops ctx)))

(deftest concurrent-updates-all-land
  (let [dir (new-map! (temp-root) "m")]
    (apply! dir [(node-op "r")])
    ;; four patches written against the same version, touching different nodes
    (run! deref (doall (for [i (range 1 5)] (future (apply! dir [(node-op (str "r." i))])))))
    (let [atlas (map-file/read-atlas dir)]
      (is (= 5 (get atlas "version")) "one version per update, none lost")
      (is (= #{"r.1" "r.2" "r.3" "r.4"} (set (get-in atlas ["nodes" "r" "children"]))))
      (is (not (fs/exists? (fs/path dir "map.lock"))) "the lock is released"))))

(deftest a-reader-never-sees-a-partial-file
  (let [dir (new-map! (temp-root) "m")
        _ (apply! dir [(node-op "r")])
        stop (atom false)
        reads (atom 0)
        bad (atom 0)
        reader (future (while (not @stop)
                         (try (json/parse-string (slurp (fs/file (map-file/file dir))))
                              (swap! reads inc)
                              (catch Exception _ (swap! bad inc)))))]
    (dotimes [i 100]
      (apply! dir [{"op" "setGlossary" "glossary" {(str "term-" i) (apply str (repeat 2000 "x"))}}]))
    (reset! stop true)
    @reader
    (is (zero? @bad))
    (is (> @reads 100) "the reader really was reading throughout")
    (is (= 101 (get (map-file/read-atlas dir) "version")))))

(deftest an-update-that-changes-nothing-writes-nothing
  (let [dir (new-map! (temp-root) "m")
        before (slurp (fs/file (map-file/file dir)))]
    (is (nil? (:atlas (apply! dir [{"op" "fill" "id" "nope"}]))))
    (is (= before (slurp (fs/file (map-file/file dir)))))))

(deftest a-missing-map-is-a-caller-error
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"no map at" (map-file/read-atlas (temp-root)))))

(deftest a-map-file-that-isnt-a-map-is-named-in-one-line
  (let [dir (new-map! (temp-root) "m")
        f (str (map-file/file dir))]
    (doseq [[content expected] [["{\"version\": 3, \"nod" "is not valid JSON"]
                                ["[]" "is not a concept-atlas map"]
                                ["{\"version\": \"7\", \"nodes\": {}, \"resolved\": {}}" "is not a concept-atlas map"]]]
      (spit f content)
      (let [e (try (map-file/read-atlas dir) nil (catch clojure.lang.ExceptionInfo e e))]
        (is (some? e) content)
        (is (re-find (re-pattern (str "^" (java.util.regex.Pattern/quote f) " " expected)) (str (ex-message e))) content)
        (is (not (str/includes? (str (ex-message e)) "\n")) "one line")))))

(deftest an-interactive-body-becomes-a-file-of-its-own
  (let [dir (new-map! (temp-root) "m")
        _ (apply! dir [(node-op "r")])
        size #(fs/size (map-file/file dir))
        before (size)
        set-view! (fn [text] (apply! dir [{"op" "setRep" "id" "r" "kind" "interactive"
                                           "rep" {"format" "html" "body" (str "<div data-instrument=\"a\">" text "</div>")}}]))
        file #(get-in (map-file/read-atlas dir) ["nodes" "r" "representations" "interactive" "file"])]
    (set-view! (str/join (repeat 5000 "first ")))
    (is (= "interactive/r-2.html" (file)))
    (is (< (- (size) before) 200) "the map holds only the name")
    (set-view! "second")
    (is (= "interactive/r-3.html" (file)) "a new version gets a new name")
    (is (str/includes? (slurp (fs/file dir "interactive/r-2.html")) "first") "and the old file stays as it was")
    (apply! dir [{"op" "addQA" "id" "r" "q" "Why?" "a" "Because."}])
    (is (= "interactive/r-3.html" (file)) "touching the node otherwise leaves its view alone")
    (is (= {"version" 4} (json/parse-string (slurp (fs/file (map-file/version-file dir))))) "version.json follows the map")))
