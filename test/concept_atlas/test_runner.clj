(ns concept-atlas.test-runner
  (:require [clojure.test :as t]
            [concept-atlas.cli-test]
            [concept-atlas.interactive-check-test]
            [concept-atlas.map-file-test]
            [concept-atlas.patch-test]
            [concept-atlas.requests-test]
            [concept-atlas.wait-test]))

(defn passed?
  "Runs every unit test; true when none failed or errored."
  []
  (let [{:keys [fail error]} (t/run-tests 'concept-atlas.patch-test
                                          'concept-atlas.map-file-test
                                          'concept-atlas.requests-test
                                          'concept-atlas.wait-test
                                          'concept-atlas.interactive-check-test
                                          'concept-atlas.cli-test)]
    (zero? (+ fail error))))
