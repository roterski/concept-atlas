# concept-atlas

Concept maps an agent builds and a reader explores.

Asked to explain something, an agent writes a map instead of a wall of text: a tree of nodes, each with a one-line gist, a summary, and the same idea in several forms (explanation, analogy, diagram, example, check questions, or something to drive).
You walk the map in a browser, one node and its neighbours at a time, and ask for more where you need it.
The agent answers by growing the map, in this conversation or a later one.

concept-atlas provides the viewer, the map format, a command the agent drives, and the agent's instructions ([ATLAS.md](ATLAS.md)).
[html-channel](https://github.com/roterski/html-channel) serves the page and carries your requests back.
Why it exists is in [ai/motivation.md](ai/motivation.md); what it must do is in [ai/spec.md](ai/spec.md).

## Install

```sh
bbin install io.github.roterski/html-channel
bbin install io.github.roterski/concept-atlas
```

It needs [babashka](https://babashka.org) 1.13.220 or newer, [bbin](https://github.com/babashka/bbin), and html-channel 1.3.0 or newer. It needs no Node.

## Use with an agent

With [ai-behaviors](https://github.com/roterski/ai-behaviors), add `#atlas #html` to a prompt:

```
How does Git store history? #atlas #html
What did we learn about the cache layer? #=research #atlas #html
```

Without ai-behaviors, install the skill in [skill/concept-atlas/](skill/concept-atlas/), or tell the agent to run `concept-atlas guide` and follow it.

What happens:

1. The agent creates the map and writes its outline. You get a URL and can start reading.
2. The agent fills the top levels, in parallel where it can. The open page updates in place.
3. You move around, and ask: go deeper here, explain this differently, a question, a flag.
   "Go deeper" and a new format go to the agent at once. Questions and flags wait until you click **Send round**. Notes to yourself are never sent.
4. Each request wakes the agent. It changes the map, and the page shows the answer without reloading, so you keep your place.
5. Click **Finish**, or say so in chat. The map stays in the project and can be reopened later.

Moving around: arrows or `h j k l`, `n` and `p` to read on and back, `1`–`8` or `f` for the format, `+` and `−` for detail, `o` for the whole tree, backspace to go back.

## Where maps live

A map is a directory under html-channel's root, `<project>/ai/html-channel/atlas-<slug>/` by default:

| File | What it is |
|---|---|
| `map.json` | The map. Only `concept-atlas apply` writes it. |
| `version.json` | The map's version, so an open page knows when to read the map again. |
| `interactive/` | The interactive views, one file per version. `map.json` names the current ones. |
| `atlas.html`, `viewer/` | The viewer, the same for every map. |
| `decisions.jsonl` | What you sent, kept by html-channel. |

All of these can be committed. To read a map with no agent running, start `html-channel serve` in the project and open the map's URL (`concept-atlas list` prints it).

## The command

```
concept-atlas new <slug> --concept C [--audience A] [--goal G]
concept-atlas apply <slug> <patch.json>
concept-atlas wait <slug> [--idle 1800]
concept-atlas pending <slug>
concept-atlas open <slug> [--upgrade]
concept-atlas list
concept-atlas check <slug>
concept-atlas guide
concept-atlas version
```

- `new` creates an empty map with its viewer and prints its `url`.
- `apply` checks a patch, a JSON list of operations, and merges it. A refused patch changes nothing: it exits 1 and names each problem by the operation's position. Applies from several processes are serialized.
- `wait` blocks until you have sent something the map hasn't answered, then prints those requests with the context an agent needs for each. An agent runs it as a background command, and its exit wakes the agent. Its `status` is `requests`, `end` (you clicked Finish) or `idle` (nothing for `--idle` seconds).
- `pending` prints the same without waiting.
- `open` prints a map's URL, tree, glossary and open requests, for an agent in a new conversation. `--upgrade` replaces the map's viewer with the installed one.
- `check` runs every content rule over a whole map, and tries each instrument of its interactive views in headless Chrome, until one of its controls changes it. Without Chrome it lists them as `unchecked`.
- `guide` prints ATLAS.md.

`--root` and `--port` work as in html-channel, and so do `HTML_CHANNEL_ROOT` and `HTML_CHANNEL_PORT`.

The patch operations, the content rules and the request types are described in [ATLAS.md](ATLAS.md). The map's shape is in [map.schema.json](resources/concept_atlas/map.schema.json), and [examples/git-history/](examples/git-history/) holds a worked map with the two patches that built it.

## What is checked, and what isn't

`apply` refuses a gist over 15 words, a seventh child, an unknown kind or format, a body with a script, an event handler, an iframe or anything loaded from another host, and a `<` inside a diagram or formula block that the page would read as a tag (write `&lt;`).
The viewer sanitizes every body again before showing it, keeps each body in a box it can't cover the page from, and its content policy lets the page load nothing from other hosts but the pinned CDN.
It warns about a sixth child, a body far from its advised length, and a diagram without a Mermaid diagram type.

An interactive view may hold scripts, and is shown in a sandboxed frame that can load only html-channel's kit and the pinned CDN. It can't reach the page, the map or your answers. `apply` refuses one that loads anything else.

Nothing checks that a map is a good decomposition or that it is right. ATLAS.md gives the agent a checklist for the first; the second is the agent's job and yours.

## Development

```sh
npm i                                    # squint, for building the viewer only
bb build                                 # viewer/ -> resources/concept_atlas/viewer/; copies ATLAS.md
python3 -m venv .venv && .venv/bin/pip install playwright jsonschema && .venv/bin/playwright install chromium
bb test                                  # unit tests, then the schema and browser loop tests
bb example                               # rebuild examples/git-history/map.json from its patches
```

Build output (`resources/concept_atlas/`) is committed, so installing needs only `bb`.
Edit `ATLAS.md` at the repo root, never its copy.

html-channel is used as a library, pinned to a commit in `bb.edn`, and only [channel.clj](src/concept_atlas/channel.clj) touches it.
