(ns concept-atlas.viewer
  "The viewer's files, as built into resources/concept_atlas/viewer/ by `bb build`.
  Every map gets the same copy: the files hold no map data."
  (:require [babashka.fs :as fs]
            [clojure.edn :as edn]
            [clojure.java.io :as io]))

(def ^:private resource-dir "concept_atlas/viewer/")

(defn files
  "Paths of the viewer's files, relative to a map's directory."
  []
  (edn/read-string (slurp (io/resource (str resource-dir "files.edn")))))

(defn shows-interactives?
  "Whether the viewer copied into `dir` can show an interactive view; one
  from before 0.2.0 would hide it without a word."
  [dir]
  (fs/regular-file? (fs/path dir "viewer/atlas/frames.mjs")))

(defn install!
  "Copies the viewer into `dir`, replacing an earlier copy.
  Post: `dir`/atlas.html and its assets equal the installed version's, byte for byte."
  [dir]
  (doseq [rel (files)
          :let [dest (fs/path dir rel)]]
    (fs/create-dirs (fs/parent dest))
    (with-open [in (io/input-stream (io/resource (str resource-dir rel)))]
      (io/copy in (fs/file dest)))))
