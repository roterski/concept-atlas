(ns concept-atlas.interactive-check-test
  (:require [babashka.fs :as fs]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [concept-atlas.channel :as channel]
            [concept-atlas.interactive-check :as interactive-check]
            [concept-atlas.test-support :refer [temp-root]]))

(defn- check-with
  "What `check` says about two views, one of them without its file, when html-channel answers `report`."
  [report]
  (let [dir (temp-root)]
    (fs/create-dirs (fs/path dir "interactive"))
    (spit (fs/file dir "interactive/r-1.html") "<div data-instrument=\"a\"></div>")
    (with-redefs [channel/check-root (constantly (temp-root))
                  interactive-check/run-check (constantly report)]
      (interactive-check/check dir {"r" "interactive/r-1.html" "r.1" "interactive/r.1-1.html"} nil))))

(deftest a-view-nobody-could-try-is-unchecked-not-fine
  (is (= ["r"] (:unchecked (check-with {:chrome false :errors []}))))
  (is (= [] (:unchecked (check-with {:chrome true :errors []})))))

(deftest each-failure-names-its-node
  (let [texts (fn [report] (into {} (map (juxt #(get % "node") #(get % "text"))) (:problems (check-with report))))]
    (is (str/includes? (get (texts {:chrome true :errors []}) "r.1") "its file is missing"))
    (is (= "interactive: inert: no change" (get (texts {:chrome true :errors [{:kind "inert" :message "no change"}]}) "r")))
    (is (str/includes? (get (texts {:failed "no server"}) "r") "no server"))))
