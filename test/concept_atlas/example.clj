(ns concept-atlas.example
  "Rebuilds examples/git-history/map.json from its two patches, the way an
  agent would: the skeleton first, then the fills. The result is committed, and
  doubles as the tests' fixture."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.patch :as patch]))

(def dir "examples/git-history")

(def scope {:concept "How Git stores history"
            :audience "A developer who uses Git every day and treats it as a black box"
            :goal "Predict what a Git command does to the repository"})

(defn- read-patch [name] (json/parse-string (slurp (fs/file dir name))))

(defn build
  "The example atlas, built in memory from its patches. Throws when a patch is refused."
  []
  (reduce (fn [atlas name]
            (let [{:keys [problems] changed :atlas}
                  (patch/apply-ops atlas (read-patch name) {:request-of (constantly nil) :now "2026-11-15T00:00:00Z"})]
              (when (seq problems) (throw (ex-info (str name " was refused") {:problems problems})))
              (assoc changed "version" (inc (get atlas "version")))))
          (map-file/empty-atlas scope)
          ["skeleton.patch.json" "fill.patch.json"]))

(defn -main [& _]
  (map-file/write-atlas! dir (build))
  (println "wrote" (str (map-file/file dir))))
