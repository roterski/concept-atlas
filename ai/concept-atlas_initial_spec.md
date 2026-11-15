# Concept Atlas — spec

Nov 13, 2026 · @Piotr Roterski

## Framing

Concept Atlas turns one complex concept into a pre-built map that you can move around in. The map is a hierarchy of levels, every node has several representations, you explore it with up, down and sideways moves, and it grows through rounds of your questions.

**Problem.** Working memory holds about 4 chunks. A linear explanation forces the reader to hold three things at once: where they are, the context, and the unfamiliar parts. When they get lost, they can't see where they are or zoom out.

**Thesis.** Comprehension is movement along three axes:

- **Level:** where in the hierarchy you are.
- **Compression:** how much detail each unit carries.
- **Representation:** what format the content is in.

Most explanations fix all three. This tool puts all three under the user's control and makes moving along them instant.

**What it does**

1. **Map.** An LLM breaks the concept into a tree of nodes up front. Each node gets several representations and a detail dial: gist, summary, full.
2. **Navigate.** One HTML page. Every move is local and instant, because everything shown is computed in advance.
3. **Grow.** The user can comment, ask a question or request expansion on any node. The next LLM round returns a patch that grows the map where the confusion was.

**Non-goals:** a chat interface, a general knowledge graph, or a fixed course. Next/prev still gives a linear reading path for anyone who wants one.

## Core model

The map is a tree of nodes with typed cross-links on top. Each axis from the thesis maps onto a different part of the model:

| Axis | Lives in | User control |
| --- | --- | --- |
| Level | the node's position in the tree | moves |
| Compression | gist → summary → full, inside one node | detail dial |
| Representation | the node's set of renderings | format switch |

**Why a tree plus links.** Navigating by moves needs a tree: one parent, ordered siblings. Concepts form a graph, though. So one hierarchy is the spine, and every other relation is a typed cross-link you can jump along but don't navigate by. Link types: prerequisite, is-a, part-of, causes, contrasts-with, example-of.

**Node**

- **id, title.**
- **gist:** at most 15 words. The compressed form, shown when the node appears as a neighbour.
- **summary:** about 3 sentences. The middle setting of the detail dial.
- **representations:** the full renderings, each with a kind, a body and a status (ready / stub / pending).
- **children:** an ordered list, plus *childOrder*, which says why they're in that order (sequence, causal, importance).
- **edgeType:** how the node relates to its parent (part-of, kind-of, how-step), so the reader knows which ladder they're on.
- **links:** typed cross-links to other nodes.
- **annotations:** the user's comments, questions and expansion requests.

**Representation kinds (v1 menu)**

- **Plain explanation:** prose, the default.
- **Analogy:** maps the idea onto something familiar.
- **Diagram:** Mermaid or SVG.
- **Worked example:** a concrete instance, step by step.
- **Formal:** an equation, code or a precise definition.
- **Contrast:** what it is *not*, and the common confusions.
- **Check:** 2–3 questions for retrieval practice, answers hidden.

Not every node gets every kind. The generator chooses the kinds that suit the node's level. High levels lean toward diagrams and analogies, low levels toward formal and worked examples.

```json
{
  "concept": "Transformer attention",
  "audience": "software engineer, knows basic linear algebra",
  "goal": "understand why attention replaced RNNs",
  "version": 3,
  "root": "attn",
  "glossary": {"token": "..."},
  "nodes": {
    "attn.qkv": {
      "title": "Query, key, value",
      "gist": "Each token asks, advertises and offers via three projections",
      "summary": "...",
      "edgeType": "part-of",
      "children": ["attn.qkv.query", "attn.qkv.key", "attn.qkv.value"],
      "childOrder": "sequence",
      "representations": {
        "analogy": {"status": "ready", "body": "..."},
        "diagram": {"status": "ready", "format": "mermaid", "body": "..."},
        "formal": {"status": "stub"}
      },
      "links": [{"to": "softmax", "type": "prerequisite"}],
      "annotations": []
    }
  }
}
```

## Navigation

The screen always shows one focused node plus its immediate neighbourhood, so the user never has to remember where they are. Everything else stays out of view.

**Moves**

| Move | Does | Key | Gesture |
| --- | --- | --- | --- |
| up | to the parent | ↑ / k | swipe down |
| down | to a child (the last one visited, else the first) | ↓ / j | swipe up |
| left / right | previous / next sibling | ← → / h l | swipe left / right |
| next / prev | depth-first order: the book-style reading path | n / p | buttons |
| format | cycle or pick a representation | 1–7 / tab | tap a format chip |
| detail | gist → summary → full | + / − | pinch |
| follow link | jump along a cross-link | enter on the link | tap |
| back | undo the last jump (a history stack separate from the tree) | backspace | edge swipe |
| overview | the whole tree as a minimap, gists only | o | button |

**Semantics**

- The moves follow clojure.zip, with one change: *down* goes back to the child you last visited, not always the first. Returning to where you were matters more than strict semantics.
- At an edge (no right sibling, no parent), a move does nothing and gives a small bump animation. It never wraps around.
- **Format is sticky.** If you switch to diagrams, you stay in diagrams as you move. A node without that format shows its default and marks the missing format as “requestable”.
- **Detail is sticky too**, so you can skim a whole branch at gist level.
- The URL hash encodes node id + format + detail, so every view can be linked and reloaded.

**Layout**

- **Top:** a breadcrumb from the root to here. Each step shows its title, and its gist on hover or tap.
- **Centre:** the focused node in its current format and detail level, with format chips above it.
- **Sides:** the left and right siblings as gist cards.
- **Bottom:** the children as gist cards, at most about 5. A badge shows how deep the subtree goes and how much of it is generated.
- **Margin:** annotations on this node, plus a button to add one.

&#91;embedded content: navigation layout · focus, breadcrumb, siblings, children\]

Each arrow is one move. Anything outside this neighbourhood stays off screen until you move toward it.

## Generation pipeline

Generate the whole skeleton in one pass so the hierarchy hangs together. Then fill the nodes in parallel, top levels first.

1. **Scope.** Ask 2–3 questions: the concept, what the user already knows, what they want to be able to do afterwards. The answers set the root's framing, which analogies to use, and how deep to go.
2. **Skeleton.** One call returns the whole tree to the target depth: titles, gists, edgeType and childOrder. No bodies yet.
3. **Skeleton critique.** A second call checks the tree against the design rules:
   - Does each parent's gist compress its children faithfully?
   - Do the siblings cover the parent without overlapping?
   - Is branching at most 5?
   - Does the depth-first order come before anything that needs it, so prerequisites appear first? The skeleton is revised before anything is filled.
4. **Glossary.** Fix the key terms once, so every node uses the same words for the same things.
5. **Fill.** One call per node, run in parallel, breadth-first. Each call gets the node's path from the root (as gists), its siblings' gists, its children's gists and the glossary. It never gets the whole map. It writes the summary plus the representations that suit the node's level.
6. **Cross-links.** One pass over all gists proposes typed links between branches.
7. **Validation.**
   - Diagrams must parse.
   - Code in formal representations must run.
   - A cheap model checks that each node's representations make the same claims.
8. **Bake.** Write map.json. The viewer is fixed and only loads the data.

**What gets computed in advance.** A full tree with branching 5 has 156 nodes at depth 3 and 781 at depth 4. With about 4 representations per node, depth 4 means roughly 3,000 generations. That's too many to compute blind for every concept. So work in tiers:

| Tier | Levels | Generated up front |
| --- | --- | --- |
| 1 | root to level 2 | gist, summary, all chosen representations |
| 2 | level 3 | gist, summary, 2 representations |
| 3 | level 4+ | gist only: the structure is visible, the bodies are requestable |

Tiers 1–2 mean every move in the first three levels is instant. Tier 3 shows the user that there's more and lets them pull it in. Their requests also tell the next round where to spend effort.

## Feedback loop

The map grows in rounds. The user leaves annotations while exploring, sends them as one batch, and gets back a patch that's merged into the map.

**Annotation types.** Each annotation is anchored to a node, and optionally to one representation or a span of text in it.

| Type | User intent | LLM response |
| --- | --- | --- |
| Question | “why does X?” | short answer → a Q&A entry on the node; long or reusable answer → a new child or sibling node |
| Expand | “go deeper here” | generate the tier-3 bodies below this node, or add a new level |
| Re-represent | “explain as an analogy to cooking”, “show as code” | add a representation |
| Flag | “this is wrong / confusing” | revise the node and note what changed |
| Comment | a note to self | stored, never acted on |

**A round**

1. The user annotates while navigating. Annotations queue locally, and nothing blocks.
2. **Send round** packs each annotation with its context bundle: the path from the root as gists, the node's summary, the anchored representation, its siblings' gists, and the glossary. It never sends the whole map.
3. The LLM returns a patch: a list of operations, not a new map.
4. The viewer applies the patch, bumps the version, and marks new and changed nodes until they're visited.
5. Each annotation's status moves from open to answered or applied, with a link to what changed.

```json
{"baseVersion": 3, "ops": [
  {"op": "addNode", "parent": "attn.qkv", "after": "attn.qkv.key", "node": {}},
  {"op": "setRep", "node": "attn.qkv", "kind": "analogy", "rep": {}},
  {"op": "addQA", "node": "attn.scale", "q": "Why divide by sqrt(d)?", "a": "..."},
  {"op": "addLink", "from": "attn.scale", "to": "softmax", "type": "prerequisite"},
  {"op": "resolve", "annotation": "a17", "by": ["attn.scale#qa0"]}
]}
```

**Rules**

- Patches never touch the user's own words: comments, notes and edited labels stay as written.
- A patch built on an old `baseVersion` is rebased where it can be, and otherwise rejected.
- Question clusters are a signal. Three questions on one node mean the node is badly decomposed. The LLM may restructure it, adding an intermediate level or splitting the node, and says so.
- The history of annotations and the paths visited is a trace of how the user learns. Later rounds can use it to pick analogies and set depth.

## Architecture options

The one fixed decision: **the viewer and the data are separate.** The viewer is written once and is stable. The LLM only ever produces map.json and patches, never HTML. That makes generation cheaper, keeps output consistent, and stops the UI from drifting between rounds.

| Option | How a round works | Infra | Best for |
| --- | --- | --- | --- |
| A. Static file | viewer.html with embedded map.json; “export annotations” copies JSON → paste into an LLM chat → paste the patch back | none | testing whether the decomposition is any good |
| B. Viewer + thin backend | the viewer posts the round to one serverless endpoint, which calls the LLM API and streams the patch back | one function, an API key, storage | daily use: the loop takes seconds |
| C. Full app | B, plus background prefetch around the focused node, saved maps, sharing | a real backend | many users, large maps |

**Recommendation.** Build the viewer with the data and the patch format as its only interface, then start with A. The biggest risk is not the UI. It's whether LLM-generated hierarchies are actually good decompositions, and A tests that in a day. Move to B once the round trip is the bottleneck. Its endpoint only has to run the pipeline steps, which are the same prompts A uses by hand.

**Prefetch (B/C).** When a node gains focus, queue generation for its tier-3 children and for any formats the user has made sticky. Moves are cheap and predictable, so a one-node lookahead makes most expansions feel instant.

## Design rules

Each rule follows from a principle in the cognition discussion. The skeleton critique (pipeline step 3) checks against them.

| # | Rule | Principle |
| --- | --- | --- |
| 1 | Show at most \~7 items at once: breadcrumb, 2 siblings, up to 5 children | working memory is about 4 chunks, and position is offloaded to the screen |
| 2 | Branching of 3–5 per node; a 6th child means a missing intermediate level | chunks should fit the slots |
| 3 | **Unpack test:** a parent's gist must be recoverable from its children's gists, and the children must fully explain the parent | no empty chunks; compression must be reversible |
| 4 | One ladder per sibling set: don't mix part-of and kind-of children under one parent; edgeType is shown | mixing hierarchies is a hidden switch of level |
| 5 | Gists are the most carefully written text in the map: standalone, at most 15 words, no undefined terms | the gist *is* the chunk the user carries around |
| 6 | The default format depends on level: diagram or analogy high up, worked example or formal low down | each level needs its own format |
| 7 | Every format of a node makes the same claims | switching format should change the view, not the facts |
| 8 | The depth-first order puts prerequisites first | next/prev must work as a reading path |
| 9 | When a user flags confusion or keeps returning to a node, the UI suggests another format before going deeper | when stuck, translate; don't just push harder |
| 10 | Each node gets a check representation (2–3 retrieval questions) | retrieval practice turns explanations into the user's own chunks |

## Open questions

- [ ] **Which hierarchy is the spine?** Part-whole, kind-of, purpose (why/how) or prerequisite order. One option: let the scoping step choose per concept. Another, for v2: several “lenses”, meaning alternative trees over the same nodes, with a key to switch lens.
- [ ] **A node that belongs in two places:** one home plus a cross-link, or a duplicate node that stays in sync?
- [ ] **Representation menu:** a fixed v1 set, or the LLM picks and names kinds per node (for example “timeline”, “state machine”)?
- [ ] **Diagram format:** Mermaid (reliable, limited) or LLM-written SVG (expressive, breaks more often)?
- [ ] **Interactive representations** (sliders, small simulations): probably the most useful format and the most expensive to generate. When do they come in?
- [ ] **Direct editing:** can the user rename a node, rewrite a gist, or drag a node to a new parent? If so, patches must treat those edits as fixed.
- [ ] **Measuring comprehension:** check-question scores, self-rating per node, or how often the user goes back up? Without some measure, there's no way to tell whether a map is better than a good article.
- [ ] **Personal anchors:** let the user name things they already know (“I know databases, cooking, music theory”) so analogies aim at them?
- [ ] **Model split:** a strong model for skeleton and critique, a cheaper one for fills? Pipeline step 3 is where quality is won.
- [ ] **Size limits:** at what node count does one file plus browser storage stop working, and does the map then need paging?

## MVP and later versions

The MVP should answer one question: is a generated map a better way to understand a hard concept than the best single article on it?

**v0.1 (option A, no backend)**

- Input: one concept plus the scoping answers.
- The map: depth 3, branching at most 5.
- Formats: explanation, analogy, Mermaid diagram, worked example, check.
- Viewer:
  - moves
  - format and detail switching, both sticky
  - breadcrumb and neighbourhood layout
  - URL hash
  - annotations with export and patch import
- Pipeline: 4 prompts (skeleton, critique, fill, patch), run by a small script.

**Test.** Pick 3 concepts you half understand, for example CRDTs, transformer attention and monads. Spend 30 minutes on each with the map. Then answer the check questions and note every point where you got lost or had to leave the map. Compare against 30 minutes with the best article you can find.

**v0.2:** option B backend, one-node prefetch, cross-links, Q&A answers merged as nodes.

**v0.3:** lenses (several spines), interactive representations, direct structural editing, analogies tailored from the user's learning trace.
