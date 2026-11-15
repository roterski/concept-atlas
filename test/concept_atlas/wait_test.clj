(ns concept-atlas.wait-test
  (:require [clojure.test :refer [deftest is testing]]
            [concept-atlas.channel :as channel]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.patch :as patch]
            [concept-atlas.requests :as requests]
            [concept-atlas.test-support :refer [ctx example-map! send-request! temp-root]]
            [concept-atlas.wait :as wait]))

(def ^:private fast {:poll-ms 20 :idle-s 30})

(defn- waiting [root slug & [opts]]
  (let [fut (future (wait/await-requests root slug (merge fast opts)))]
    (Thread/sleep 150)
    fut))

(defn- settled [fut] (deref fut 3000 ::timeout))

(defn- ids [report] (mapv #(get % "id") (get report "requests")))

(defn- resolve! [root slug id]
  (let [entries (vec (channel/reader-entries root slug))]
    (map-file/update! (channel/map-dir root slug)
                      #(patch/apply-ops % [{"op" "resolve" "request" id "by" []}]
                                        (assoc ctx :request-of (partial requests/request-of entries))))))

(deftest a-request-made-before-the-wait-ends-it-at-once
  (let [root (temp-root)]
    (example-map! root "m")
    (send-request! root "m" "req-1" {:type "expand" :node "r.1.1"})
    (let [started (System/currentTimeMillis)
          report (wait/await-requests root "m" fast)]
      (is (= ["requests" ["req-1"]] [(get report "status") (ids report)]))
      (is (< (- (System/currentTimeMillis) started) 1000)))
    (testing "once the map resolves it, the next wait blocks; a new request then ends it"
      (resolve! root "m" "req-1")
      (let [fut (waiting root "m")]
        (is (not (realized? fut)))
        (send-request! root "m" "req-2" {:type "rerepresent" :node "r.2" :kind "example"})
        (is (= ["req-2"] (ids (settled fut))))))))

(deftest finish-is-reported-once
  (let [root (temp-root)
        dir (example-map! root "m")
        before (get (map-file/read-atlas dir) "version")
        fut (waiting root "m")]
    (send-request! root "m" "end-1" {:type "end"})
    (is (= "end" (get (settled fut) "status")))
    (let [atlas (map-file/read-atlas dir)]
      (is (= {"type" "end"} (get-in atlas ["resolved" "end-1" "request"])) "the wait that reports Finish resolves it")
      (is (= (inc before) (get atlas "version"))))
    (is (= "idle" (get (wait/await-requests root "m" {:poll-ms 20 :idle-s 0}) "status")) "so the next wait doesn't see it")))

(deftest nothing-for-the-idle-time-ends-the-wait
  (let [root (temp-root)]
    (example-map! root "m")
    (let [report (wait/await-requests root "m" {:poll-ms 20 :idle-s 1})]
      (is (= ["idle" []] [(get report "status") (ids report)])))))

(deftest requests-wait-for-a-filling-map
  (let [root (temp-root)
        dir (example-map! root "m")]
    (map-file/update! dir #(patch/apply-ops % [{"op" "setStatus" "status" "filling"}] ctx))
    (send-request! root "m" "req-1" {:type "expand" :node "r.1.1"})
    (let [fut (waiting root "m")]
      (is (not (realized? fut)) "an expand recorded during filling does not end the wait")
      (map-file/update! dir #(patch/apply-ops % [{"op" "setStatus" "status" "ready"}] ctx))
      (is (= ["req-1"] (ids (settled fut))) "it does once the map is ready"))))

(deftest a-missing-map-is-a-caller-error
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"no map at" (wait/await-requests (temp-root) "m" fast))))
