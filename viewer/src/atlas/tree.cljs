(ns atlas.tree
  "Reading the tree out of an atlas (the parsed map.json). Pure.
  A node's id is a dotted path, so its parent is its id minus the last segment.")

(defn node [atlas id] (get (:nodes atlas) id))

(defn parent-id
  "The parent's id, or nil for the root."
  [id]
  (let [i (.lastIndexOf id ".")]
    (when (pos? i) (.slice id 0 i))))

(defn children [atlas id] (or (:children (node atlas id)) []))

(defn siblings
  "The ordered sibling set `id` belongs to, itself included."
  [atlas id]
  (if-let [p (parent-id id)] (children atlas p) [id]))

(defn sibling
  "The sibling `step` places away (-1 left, 1 right), or nil at an edge."
  [atlas id step]
  (let [s (siblings atlas id)]
    (get s (+ (.indexOf s id) step))))

(defn path
  "Ids from the root down to `id`."
  [id]
  (loop [at id acc []]
    (if at (recur (parent-id at) (.concat [at] acc)) acc)))

(defn reading-order
  "Every node id in depth-first order: the book-style reading path."
  [atlas]
  (let [acc []
        walk (fn walk [id]
               (.push acc id)
               (doseq [c (children atlas id)] (walk c)))]
    (when (:root atlas) (walk (:root atlas)))
    acc))

(defn filled? [n] (some? (:summary n)))
