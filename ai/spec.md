# concept-atlas spec: milestone 1, the working loop

Accepted 2026-11-14.
Supersedes the architecture, pipeline and MVP sections of [concept-atlas_initial_spec.md](concept-atlas_initial_spec.md); its core model, navigation and design rules still apply.
Background: [motivation.md](motivation.md), [frame.md](frame.md), [spikes/](spikes/).

## Goal

A session agent tagged `#atlas #html` builds a concept map.
The reader explores it in a fixed viewer served by html-channel.
The map grows from the reader's requests, in this conversation or a later one.

## Names

| Name | Is |
| --- | --- |
| concept-atlas | the project, the repo, the command, the skill, and `io.github.roterski/concept-atlas` |
| `#atlas` | the ai-behaviors tag |
| `ATLAS.md` | the agent's instructions, shipped with concept-atlas |
| `atlas.html` | the viewer page, the same for every map |
| `atlas-<slug>` | a map's directory: a named html-channel session |
| `map.json` | the map |
| request | something the reader sends to the agent: expand, re-represent, question, flag, end |
| patch | a list of operations the agent writes to change a map |

## Decisions this spec rests on

| Decision | Chosen |
| --- | --- |
| How the viewer reaches the page | `concept-atlas new` copies it into the map's directory |
| How requests reach the agent | `concept-atlas wait`, a background command that exits whenever the map has an unresolved request |
| What the viewer records | every request is a Deeper target with a unique id; Done is never used |
| How a session ends | in chat, or the viewer's Finish button, or a 30-minute idle timeout |
| Requests made during the first fill | queued, shown as queued, served after the fills |
| Where a map lives | `<html-channel root>/atlas-<slug>/` |
| How the agent changes the map | a patch file, checked and applied by the command |
| How the first map is built | a skeleton, then parallel fills, with the viewer open from the skeleton |
| When input goes to the agent | expand and re-represent at once; questions and flags on "Send round" |
| Where `#atlas` lives | a short behavior in ai-behaviors that works with `#html` |
| Stack | a babashka command and a squint-compiled viewer |
| Body format | HTML by default, Markdown also valid; each body declares its format |
| The reader's words | copied into the map, verbatim, when a request is resolved |
| Scoping a standalone map | the agent infers audience and goal, states them, and builds |

Basis labels below: *chosen* (a design or spec answer), *spike N* or *tested* (observed in a run), *spec* (the initial spec), *inferred* (not yet run).

## 1. Map format

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 1.1 | One file, `map.json`, holds the whole map: `concept`, `audience`, `goal`, `version` (integer), `status` (`filling` or `ready`), `root`, `glossary`, `nodes`, `resolved`. | MUST | The shipped JSON schema accepts the example map and rejects a map missing any of these fields | spec; `status` and `resolved` chosen |
| 1.2 | A node has `title`, `gist`, `edgeType`, `children`, `childOrder`; and, once filled, `summary` and `representations`. | MUST | The schema rejects a node without the first five | spec; spike 2 |
| 1.2.1 | Node ids are dotted paths from the root (`r.2.3`); a node's parent is its id minus the last segment. | MUST | `apply` refuses an `addNode` whose id does not extend its parent's | spike 2 |
| 1.2.2 | A node may carry `qa` (question and answer pairs) and `links` (typed cross-links). | SHOULD | The schema accepts both; the viewer shows `qa` | spec |
| 1.3 | Representation kinds: `explanation`, `analogy`, `diagram`, `example`, `check`. Each has `status` (`ready` or `stub`) and `body`. | MUST | The viewer shows a chip for each kind present on a node | spec |
| 1.3.1 | Kinds `formal` and `contrast`. | SHOULD | The schema and viewer accept them | spec |
| 1.3.2 | Kinds the agent names itself. | WONT | The schema rejects an unknown kind | spec open question |
| 1.3.3 | Each representation has a `format`: `html` or `markdown`. | MUST | The schema rejects any other value | chosen |
| 1.4 | `resolved` maps each served request id to the request's text, verbatim, what changed (node ids, representation kinds) and when. | MUST | After a patch with a `resolve` operation, the id appears there with its text and targets | chosen |
| 1.5 | An example map ships with the repo and is the test fixture. | MUST | `concept-atlas check` on it reports nothing | inferred |

## 2. The `concept-atlas` command

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 2.1 | `new <slug>` creates `<root>/atlas-<slug>/`, copies the viewer into it, writes an empty map (`version` 0, `status` `filling`), and prints the directory and URL. | MUST | The printed URL passes `html-channel check` with no errors | chosen |
| 2.1.1 | `new` refuses a slug that already exists. | MUST | A second `new` with the same slug exits 1 and changes nothing | inferred |
| 2.2 | `apply <slug> <patch>` checks a patch, merges it, raises `version` by one, and writes `map.json` atomically. | MUST | A reader polling every 50 ms during 100 applies never gets invalid JSON | chosen; spike 1 |
| 2.2.1 | Operations: `addNode`, `fill`, `setRep`, `addQA`, `addLink`, `revise`, `setStatus`, `setGlossary`, `resolve`. | MUST | A unit test applies each operation and reads the result back | spec; spike 2 |
| 2.2.2 | Structural operations: split a node, add an intermediate level, move a node. | WONT | `apply` rejects them as unknown | spec |
| 2.2.3 | A refused patch changes nothing, exits 1, and prints each problem as JSON with the operation's index. | MUST | After a patch with one bad operation among five, `map.json` is byte-identical | chosen |
| 2.2.4 | Refused: an unknown node or parent; a duplicate id; a gist over 15 words; an unknown kind or format; a seventh child; a body containing a script, an event-handler attribute, an iframe or an external resource. | MUST | One unit test per rule | spec design rules 2 and 5; spike 2; chosen |
| 2.2.5 | Warned, not refused: a sixth child, a body outside its length range, a diagram that does not start with a Mermaid keyword. | SHOULD | The patch applies, and the warnings are in the output | spike 2 |
| 2.2.6 | Concurrent applies are serialized with a lock file; none is lost. | MUST | Four applies started together all land, and `version` rises by four | inferred |
| 2.2.7 | A patch names no base version; operations are checked against the map as it is when the lock is held. | MUST | Two patches written against the same version both apply when they touch different nodes | inferred |
| 2.3 | `wait <slug>` blocks until the map has an unresolved request, then prints those requests and exits 0. | MUST | A request recorded while no wait runs makes the next wait exit within 1 s | chosen; tested on html-channel 0.4.0 |
| 2.3.1 | Unresolved means: a Deeper target in the page's decisions whose id is not in the map's `resolved`. | MUST | After a patch resolves the id, the next wait blocks | chosen |
| 2.3.2 | Each printed request carries its context: the path from the root as gists, the node's summary, the anchored representation, the siblings' and children's gists, and the glossary. | MUST | The output for one request on the example map is under 5 KB and holds all five parts | spec; spike 2 |
| 2.3.3 | The output's `status` is `requests`, `end` (the reader clicked Finish) or `idle` (30 minutes passed with no request). | MUST | One test per status | chosen |
| 2.3.4 | While the map's `status` is `filling`, `wait` reports only `end` requests. | MUST | An expand recorded during filling does not end the wait; it does once the status is `ready` | chosen |
| 2.4 | `pending <slug>` prints what `wait` would, without blocking. | MUST | Its output equals a wait's for the same state | inferred |
| 2.5 | `open <slug>` prints the URL and a digest of the map (tree of titles and gists, glossary, open requests) for an agent in a new conversation. | MUST | The digest of the 85-node example is under 20 KB | chosen; spike 2 |
| 2.5.1 | `open --upgrade` replaces the map's viewer with the installed one. | SHOULD | The page's revision rises by one and the map is unchanged | chosen |
| 2.6 | `list` prints every map under the root with its concept, version, node count and open requests. | SHOULD | Two maps created with `new` both appear | research |
| 2.7 | `guide` prints ATLAS.md. | MUST | Its output equals the file in the repo | chosen |
| 2.8 | `check <slug>` runs every rule of 2.2.4 and 2.2.5 over the whole map. | SHOULD | It reports the two over-long gists in spike 2's map B | spike 2 |
| 2.9 | The root is resolved exactly as html-channel resolves it (`--root`, `HTML_CHANNEL_ROOT`, the project directory). | MUST | A map made with `new` is served by html-channel without extra setup | research |
| 2.10 | All reading of html-channel's data goes through one namespace, using html-channel as a library pinned to a commit. | MUST | Only that namespace requires html-channel's code | chosen; risk R3 |

## 3. The viewer

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 3.1 | The page `atlas.html` and its assets are the same for every map and hold no map data. | MUST | The files of two different maps are byte-identical, and a page's revision stays 1 through a whole session | spike 1 |
| 3.1.1 | The page carries html-channel's required markup and no Done button. | MUST | `html-channel check` returns no errors | html-channel CONVENTION; chosen |
| 3.2 | The viewer polls `map.json` every second and merges a higher version in place. | MUST | After an apply, the change shows within 2 s with no reload | spike 1 |
| 3.2.1 | A merge keeps the focused node, format, detail level, scroll position and any unsent draft. | MUST | The spike 1 script, as an end-to-end test, passes | spike 1 |
| 3.2.2 | New and changed nodes are marked until visited. | MUST | The mark shows after a merge and is gone after focusing the node | spec |
| 3.2.3 | While `status` is `filling`, the viewer says so and shows which nodes are still gist-only. | MUST | A skeleton-only map is navigable and shows the note | chosen |
| 3.2.4 | The header shows the map's concept, audience and goal. | MUST | The example map's three values are visible | chosen: scope is inferred and stated |
| 3.3 | Layout: breadcrumb on top, the focused node in the centre, siblings at the sides and children below as gist cards. | MUST | The dark screenshot of the example map shows all four regions | spec |
| 3.3.1 | An overview of the whole tree, gists only. | SHOULD | Key `o` opens it, and choosing a node focuses it | spec |
| 3.4 | Moves by keyboard and by click: up, down, left, right; down returns to the child last visited. | MUST | An end-to-end test walks r → child → sibling → parent → the same child | spec |
| 3.4.1 | Next and previous in depth-first order. | SHOULD | Pressing `n` from the root visits every node once | spec |
| 3.4.2 | Following a cross-link, and a back stack. | SHOULD | A link jump followed by back returns to the origin | spec |
| 3.4.3 | Touch gestures and the edge "bump" animation. | MAY | Not tested | spec |
| 3.5 | Format and detail (gist, summary, full) are sticky across moves, and the URL hash holds node, format and detail. | MUST | Reloading the tab restores all three | spec; spike 1 |
| 3.5.1 | A node without the sticky format shows its default and offers the missing one as a request. | MUST | The chip is shown as requestable, and clicking it sends a re-represent request | spec |
| 3.6 | Mermaid diagrams render through the kit's `ready_BANG_()` with ids unique per render. | MUST | Moving across ten nodes with diagrams leaves each one drawn when revisited | spike 4 |
| 3.6.1 | A diagram that fails keeps its source visible, shows a notice, and is reported to html-channel as a `viz` error. | MUST | A bad diagram in the example yields one `viz` error in `html-channel check` | spike 4 |
| 3.6.2 | Math through the kit's KaTeX adapter. | SHOULD | A formula in the example renders | spike 4 |
| 3.6.3 | The viewer sanitizes every body before showing it. | MUST | A hand-edited map with a `<script>` body runs nothing | inferred |
| 3.6.4 | HTML bodies may hold the kit's blocks (`<pre data-viz="mermaid">`, KaTeX) and inline SVG; the viewer renders them as in 3.6. | MUST | An HTML body with a Mermaid block shows the diagram | spike 4 |
| 3.6.5 | Markdown bodies render through one pinned library and the same sanitizer. | MUST | A Markdown body with a list and a code block renders | chosen |
| 3.7 | Expand and re-represent are sent at once: the request is saved under a unique id (`req-…`), then that id is recorded as a Deeper target. | MUST | Both entries are in `decisions.jsonl`, content first | chosen |
| 3.7.1 | Questions and flags queue in the browser until "Send round", which saves each one and records one Deeper target for the round. | MUST | Three queued items produce three saved requests and one target | chosen |
| 3.7.2 | Comments are saved and never sent to the agent. | MUST | `wait` never prints a comment | spec |
| 3.7.3 | Request ids cannot collide across tabs. | MUST | Ids hold a timestamp and a random part | inferred |
| 3.7.4 | Queued and unsent input survives a reload, in the browser's storage. | MUST | A draft typed before a reload is there after it | spike 1 |
| 3.7.5 | Anchoring a request to a span of text. | WONT | A request names a node and at most one representation | spec |
| 3.8 | Every request shows its state: queued (map filling), sent, or resolved with a link to what changed. | MUST | The state changes without a reload when a patch resolves it | spec; chosen |
| 3.9 | A Finish button records an `end` request. | MUST | A running wait exits with status `end` | chosen |
| 3.10 | The viewer suggests another format before going deeper when a node is flagged or revisited often. | MAY | Not tested | spec design rule 9 |

## 4. Instructions for the agent (ATLAS.md)

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 4.1 | ATLAS.md is the one place that says how to build and grow a map; the behavior and the skill only point at it. | MUST | Neither the behavior prompt nor the skill restates a rule from it | chosen |
| 4.2 | Source: standalone, the concept in the prompt, with audience and goal inferred and written into the map; as a modifier, the mode's own output. The agent asks no scoping questions in either case. | MUST | Trials 7.2 and 7.4 build a map without a scoping question | chosen |
| 4.3 | Skeleton first: the whole tree to depth 3, 3–5 children per node, with titles, gists, `edgeType`, `childOrder` and the glossary, as one patch. | MUST | The first apply of a session adds every node | chosen; spike 2 |
| 4.3.1 | Before applying, the agent checks the skeleton against the design rules: the unpack test, one ladder per sibling set, prerequisites first. | MUST | ATLAS.md lists the rules as a checklist; not machine-checked | spec |
| 4.3.2 | Depth and the number of filled levels are stated defaults the user can override in the prompt. | SHOULD | A prompt asking for depth 2 yields a depth-2 map | inferred |
| 4.4 | After the skeleton: start `concept-atlas wait` in the background, give the URL, then fill. | MUST | In trial 7.2 the URL arrives before any fill is applied | chosen |
| 4.5 | Fill levels 0–2 with parallel subagents, one per top-level branch; each writes one patch and applies it. | MUST | Trial 7.2 shows several fill patches applied by different agents | chosen; spike 2 |
| 4.5.1 | Each fill agent gets the skeleton, the glossary and its branch; it writes a summary and the kinds that suit the node's level. Bodies are HTML, take colors only from html-channel's color tokens, and hold no scripts. | MUST | ATLAS.md holds the fill brief verbatim, with those three rules | spec; spike 2; chosen |
| 4.5.2 | Without subagents, the agent fills branch by branch itself. | SHOULD | ATLAS.md says so | inferred |
| 4.5.3 | When every fill has landed, the agent sets `status` to `ready` and serves the queued requests. | MUST | A request made during filling is resolved after it | chosen |
| 4.6 | On waking: for each request, write a patch that answers it and resolves its id, apply it, start the next wait, end the turn. | MUST | In trial 7.2 an expand request is resolved and a new wait is running afterwards | chosen |
| 4.6.1 | The agent never writes `atlas.html` or `map.json` itself. | MUST | In trial 7.2 the page's revision is 1 at the end | spike 1; spike 3 |
| 4.6.2 | Response per request type: expand fills or adds children; re-represent adds a representation; a question becomes a Q&A entry or a new node; a flag revises the node and says what changed. | MUST | ATLAS.md holds this table | spec |
| 4.6.3 | Several questions on one node may lead the agent to restructure it. | WONT | Not in ATLAS.md | spec |
| 4.7 | On `end`, or when the user says so in chat, the agent stops the wait and reports what the map now holds. On `idle`, it reports that the map can be reopened and starts no new wait. | MUST | No wait process is left after each of the three endings | chosen |
| 4.8 | Reopening: `list`, then `open`, then the loop of 4.6. | MUST | Trial 7.3 passes | frame |
| 4.9 | A skill that points at ATLAS.md, for use without ai-behaviors. | SHOULD | The skill file exists and names the `guide` command | html-channel's skill pattern |

## 5. Changes in ai-behaviors

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 5.1 | A new `#atlas` behavior: a prompt of at most six lines, and a README. | MUST | The hook's tests pass with `#atlas` in a prompt | chosen |
| 5.1.1 | With `#html`: run `concept-atlas guide` and follow it. | MUST | Trial 7.2 | chosen |
| 5.1.2 | Without `#html`: a nested markdown outline, each node a gist with its summary beneath. | MUST | A prompt with `#atlas` alone yields that outline | chosen |
| 5.1.3 | concept-atlas not installed: the agent says so and falls back to 5.1.2. | MUST | Stated in the prompt | the `#html` prompt's fallback rule |
| 5.2 | One line added to the `#html` prompt: with `#atlas`, never rewrite the page, and wait with `concept-atlas wait`. | MUST | The line is in the prompt, and trial 7.2 passes 4.6.1 | chosen |
| 5.3 | The install scripts install concept-atlas with `bbin` when it is present. | SHOULD | A fresh install prints "installed: concept-atlas" | the existing install step for html-channel |

## 6. Repository and packaging

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 6.1 | A babashka command, installed with `bbin install io.github.roterski/concept-atlas`. | MUST | A fresh install runs `concept-atlas version` | chosen |
| 6.1.1 | Requires babashka 1.13.220 or newer and html-channel 0.4.0 or newer; says so when either is older or missing. | MUST | `new` exits 1 with that message when html-channel is absent | html-channel's minimum; chosen |
| 6.2 | The viewer is written in ClojureScript and compiled with squint; build output is committed. | MUST | Installing needs no Node, and CI fails when the committed build differs from a fresh one | chosen |
| 6.3 | The patch-merge logic exists once and is used by the command only; the viewer just displays a map. | MUST | No operation name appears in the viewer's source | inferred |
| 6.4 | Unit tests for apply, the checks and wait; one browser end-to-end test of the loop. | MUST | `bb test` runs both and passes | html-channel's test layout |
| 6.5 | A README covering install, the loop and the command. | MUST | It exists and its commands run as written | inferred |
| 6.6 | No change to html-channel. | MUST | html-channel's repository has no commit for this milestone | chosen |

## 7. Acceptance

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 7.1 | A scripted loop with no model: new, skeleton, open the viewer, fills while it is open, a request, wait, a patch, Finish. | MUST | The test passes; the page's revision is 1 at the end; position and draft survive every merge | spikes 1 and 2; closes R1 |
| 7.2 | A real session: "explain CRDTs `#atlas #html`" in Claude Code. | MUST | All of: the URL within 120 s; the map `ready` within 5 minutes; one expand resolved within 120 s of the click; revision 1 at the end; no model-written file other than patches; every body readable in the dark scheme | spike 2 with margin; closes R2, R4, R6 |
| 7.3 | Reopening: a new conversation finds that map, opens it, and resolves one new request. | MUST | The request is resolved, and the map's earlier content is unchanged | frame |
| 7.4 | As a modifier: a research question with `#=research #atlas #html`. | SHOULD | The map's nodes carry the findings, and no scoping question was asked | frame |
| 7.5 | Reading with no agent: `html-channel serve`, then the map's URL. | MUST | The map is navigable, and a request shows as sent and stays unresolved | research |
| 7.6 | Whether a map explains better than the best article. | WONT | Not measured in this milestone | frame |

## 8. Out of scope

| # | Item | Level | Done when | Basis |
| --- | --- | --- | --- | --- |
| 8.1 | Lenses, interactive representations, direct editing of the map by the reader. | WONT | Absent from the viewer and the schema; scripts in bodies are stripped | spec |
| 8.2 | Prefetching around the focused node, and tailoring from the reader's history. | WONT | Absent from ATLAS.md | spec |
| 8.3 | Several readers or several tabs writing to one map at once. | WONT | Only id collisions are prevented (3.7.3) | frame |
| 8.4 | Maps too large for one file. | WONT | Nothing above 85 nodes is tested | spike 2 |

## Risks

| Risk | Assumption | Confidence | Proved wrong if | Then |
| --- | --- | --- | --- | --- |
| R1 | The viewer stays usable while four agents apply fills | probable: each half ran alone | Test 7.1 loses position, or an apply is lost | Fill before opening the viewer |
| R2 | A real session follows ATLAS.md and leaves the page alone | uncertain: spike 3's agent rewrote the page, without these instructions | Trial 7.2 ends at a revision above 1 | Reopen the "live page kind" candidate in html-channel |
| R3 | html-channel's decision-reading code is stable enough to use as a library | uncertain: not a documented interface | An html-channel release breaks 2.10's namespace | Pin the commit, or read through `html-channel decisions` |
| R4 | A background wait's exit wakes the agent while its subagents are still running, or right after | unknown: not run | In trial 7.2 a Finish click during filling is not acted on within 60 s of the fills ending | Start the wait only after the fills |
| R5 | Polling an 80 KB file every second is unnoticeable | probable: spike 1 polled a small map | The viewer's poll takes over 50 ms on the example map | Poll a small version file first |
| R6 | Agent-written HTML stays readable inside the viewer in both color schemes | uncertain: not run | In trial 7.2 any body is unreadable in the dark screenshot or breaks the layout | Restrict bodies to an allow-list of tags |
