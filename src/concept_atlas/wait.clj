(ns concept-atlas.wait
  "`concept-atlas wait`: block until the reader has something for the agent.
  An agent runs it as a background command; its exit is what wakes the agent."
  (:require [concept-atlas.channel :as channel]
            [concept-atlas.map-file :as map-file]
            [concept-atlas.requests :as requests]))

(def default-idle-s 1800)
(def default-poll-ms 500)

(defn- resolve-ends!
  "Marks every open end request resolved. Reporting Finish is all there is to
  serving it, so the wait that reports it also resolves it: it is reported once."
  [dir entries now]
  (map-file/update! dir
                    (fn [atlas]
                      (let [ends (filter #(= "end" (get % "type")) (requests/open-requests atlas entries))]
                        {:atlas (when (seq ends)
                                  (reduce (fn [a {:strs [id]}]
                                            (assoc-in a ["resolved" id]
                                                      {"request" (requests/request-of entries id) "by" [] "at" now}))
                                          atlas ends))}))))

(defn await-requests
  "Blocks until `requests/report` for the map `slug` has a status other than
  \"idle\", or `idle-s` seconds pass, and returns the report.
  Pre: the map exists; otherwise throws.
  Post: with status \"end\", the end requests are resolved in the map.
  A request recorded before the call counts like one recorded during it."
  [root slug {:keys [idle-s poll-ms] :or {idle-s default-idle-s poll-ms default-poll-ms}}]
  (let [dir (channel/map-dir root slug)
        deadline (+ (System/currentTimeMillis) (* 1000 idle-s))]
    (loop []
      (let [entries (vec (channel/reader-entries root slug))
            report (requests/report (map-file/read-atlas dir) entries)]
        (cond
          (= "end" (get report "status")) (do (resolve-ends! dir entries (str (java.time.Instant/now))) report)
          (= "requests" (get report "status")) report
          (>= (System/currentTimeMillis) deadline) report
          :else (do (Thread/sleep poll-ms) (recur)))))))
