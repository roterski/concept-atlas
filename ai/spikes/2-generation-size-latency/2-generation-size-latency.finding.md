# Spike

## Question

How large a first map can one agent write in one turn, how long does it take, do parallel subagents shorten it, and how long does one node expansion take?

## Prediction

Written before any run.

- **A, one agent, one Write call:** an 85-node map (21 nodes filled, 64 gist-only) comes out as valid JSON meeting the brief, in 3–6 minutes, at 40–80 KB.
  Falsified if the file is invalid or incomplete, needs more than one Write call, or takes over 6 minutes.
- **B, skeleton agent then 4 parallel fill agents:** the same map takes at most 0.7 × A's wall time.
  Falsified if B takes more than 0.7 × A.
- **C, one expansion (4 gist-only children filled, written as a patch):** returns in under 90 seconds from spawn.
  Falsified if it takes 90 seconds or more.

## Method

All runs were Claude Code subagents (`general-purpose`), spawned from one session on 2026-11-13 and 2026-11-14.
Each was told to write from its own knowledge, with no web search, in one Write call, and not to re-read or revise.

**The brief.** Concept: CRDTs, for a software engineer who knows basic distributed systems.
- Tree: root `r`, child k of X is `X.k`, exactly 4 children at levels 0–2, so 1 + 4 + 16 + 64 = 85 nodes.
- Every node: `title`, `gist` (at most 15 words), `edgeType`, `children`, `childOrder`.
- The 21 nodes at levels 0–2 are filled: `summary` (about 3 sentences), `explanation` (120–180 words), `analogy` (60–100 words), `diagram` (Mermaid), `check` (2–3 questions with answers).
- The 64 leaves carry a gist only.

**Runs.**
- **A:** one agent reads the brief and writes the whole map to `a-map.json`.
- **B:** one agent writes `b-skeleton.json` (85 nodes, no summaries or representations).
  Then 4 agents run in parallel; each reads the brief and the skeleton, and fills one level-1 branch (the branch node and its 4 children; the first also fills the root) into `b-fill-k.json`.
  A script merges the fills into the skeleton.
- **C:** one agent reads a 3 KB context bundle built from map A (path gists, the node's summary and explanation, sibling gists, the 4 children's gists) for the request "expand `r.2.3`", and writes `c-patch.json` with 4 `fill` ops.
- A and the B skeleton ran at the same time; C ran alone the next day.

**Timing.** The session ran `date +%s > x.spawn` before spawning; each agent ran `date +%s > x.start` as its first action and `date +%s > x.end` after its Write.
Wall time is the output file's mtime (`stat -f %m`) minus the spawn stamp.
The fill agents' spawn stamp was written one session turn before the 4 Agent calls, so their wall time includes that turn.

**Validation.** A Node script parsed each file and checked: all 85 expected ids present, 4 children at levels 0–2 and none at level 3, title and gist on every node, gist word count, summary and 4 representation bodies on the 21 filled nodes, words per representation, and whether each diagram starts with a Mermaid diagram keyword.

## Observed

| Run | Wall time from spawn | Agent's own start → end | Output |
| --- | --- | --- | --- |
| A: whole map | 294 s | 293 s | 80,314 bytes, 85 nodes, 21 filled |
| B: skeleton | 68 s | 69 s | 17,013 bytes, 85 nodes |
| B: fill 1 (6 nodes) | 87 s | 66 s | 18,906 bytes |
| B: fill 2 (5 nodes) | 74 s | 54 s | 14,883 bytes |
| B: fill 3 (5 nodes) | 77 s | 57 s | 16,876 bytes |
| B: fill 4 (5 nodes) | 85 s | 65 s | 14,958 bytes |
| B: total, skeleton spawn → last fill written | 166 s | | 84,413 bytes merged |
| C: one expansion (4 nodes) | 52 s | 50 s | 13,362 bytes |

- **Every output parsed as JSON and passed every structural check, with 0 problems.** [confirmed: validation script]
- **Map A met the brief's lengths except explanations up to 183 words.** Explanations ran 159–183 words, analogies 68–88, and no gist exceeded 15 words.
- **Map B had 2 gists over 15 words.** Explanations ran 153–180 words, analogies 74–94.
- **Patch C ran over the explanation limit on all 4 nodes** (177–189 words; analogies 88–92).
- **All 42 map diagrams start with a Mermaid diagram keyword.** They were not parsed.
- **B took 0.56 × A** (166 s against 294 s).
- **Rates:** A wrote about 270 bytes/s, or 14 s per filled node; C took 13 s per filled node; a fill agent took 11–13 s per node by its own clock.
- **A subagent adds about 2 s before its first action** (spawn → start, runs A, B skeleton and C).
- **Reported one Write call, nothing cut off:** B skeleton, fill 2, fill 3 and C.
- **Final replies lost for A, fill 1 and fill 4.** Their agents hit the account's 5-hour usage limit after writing their output and end stamp, so their Write-call count is unreported.
  A's file mtime (294 s) is one second before its end stamp (295 s). [probable: one Write call]
- **Model:** the three interrupted agents' API errors name `claude-fable-5-2`. [confirmed for those three; probable for the rest]
- **Total tokens per agent, as the harness reported:** skeleton 39,043; fill 2 44,069; fill 3 44,290; C 36,586. Not reported for the interrupted three.

## Verdict

Answered.

- **A: confirmed on time and validity, unverified on the single Write call.** One agent wrote an 85-node, 80 KB map in 294 s. The size sits at the top of the predicted range (80,314 bytes).
- **B: confirmed.** A skeleton agent plus 4 parallel fill agents produced the same-sized map in 166 s, 0.56 × A.
- **C: confirmed.** One 4-node expansion took 52 s from spawn.

## Not shown

- Whether the maps are good decompositions, or factually right; nothing was read for quality.
- Whether the Mermaid diagrams parse or render.
- Whether A's and B's maps differ in consistency across branches (terms, overlap between siblings), which is what a single author or a glossary would buy.
- The limit of one Write call: no larger map was tried, so where a single turn fails is unknown.
- Latency for the session agent itself, which already holds the map in context and cannot be timed the same way; a fresh subagent stood in for it.
- Variance: each run happened once, on one concept.
- Usage cost: the six agents of runs A and B ended on the 5-hour limit, but how much of it they consumed is unknown.
- Other models, and parallelism above 4.
