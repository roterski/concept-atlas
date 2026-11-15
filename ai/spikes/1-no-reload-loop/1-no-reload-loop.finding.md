# Spike

## Question

Can a fixed viewer page served by unmodified html-channel 0.3.0 send a node-expansion request to a waiting agent, and receive the agent's patch, without the tab reloading or the reader losing their position?

## Prediction

Yes, with three frictions.

- Page JS calls `htmlChannel.record("deeper", "expand:<node>")`; a waiting `ask_human` returns `status: "deeper"` with that target in under 1.5 s.
- The agent writes `map.json` next to the page; the viewer polls it and merges it; the page revision stays 1, so the tab never reloads, and focus, detail level and an unsent draft survive.
- The next `ask_human` blocks (returns `waiting`), rather than returning the served target again.
- A request made while no `ask_human` is waiting is returned by the next call.
- Friction 1: after Done, the next `ask_human` returns `done` at once until the page records `status: null`.
- Friction 2: `get_decisions` still lists served targets.
- Friction 3: if the HTML itself is rewritten, the tab reloads, and only the URL hash keeps the position.

Falsified if: the tab reloads on a `map.json` change; `ask_human` takes over 1.5 s or misses the request; or a second `ask_human` returns an already-served target.

## Method

html-channel 0.3.0 (installed via bbin), driven over MCP stdio by a Python script standing in for the agent, with the page in headless Chromium (Playwright from html-channel's `.venv`).
State was isolated in scratch dirs; port 8799, `--max-wait 5`.

```sh
HTML_CHANNEL_HOME=$S/home CLAUDE_PROJECT_DIR=$S/proj \
  html-channel mcp --root $S/root --port 8799 --max-wait 5   # spoken to over stdio
# channel_setup {session: "atlas-spike"}; write atlas.html + map.json (version 1) into its dir
```

The viewer (`atlas.html`) has the required kit markup, a Done button, and this inline logic:

```js
window.__loadId = Math.random();                          // changes only on reload
st.focus = hash.get("node"); st.detail = hash.get("detail");
document.getElementById("expand").onclick = () => htmlChannel.record("deeper", "expand:" + st.focus);
async function poll() {                                   // every 1 s
  const m = await (await fetch("map.json", {cache: "no-store"})).json();
  if (!st.map || m.version > st.map.version) { markNew(m); st.map = m; render(); }  // render keeps st.focus
}
// render() also does history.replaceState(null, "", "#node=" + focus + "&detail=" + detail)
```

The patch was written atomically (tmp file + `os.replace`) as `map.json` version 2, adding two children to `b2`.

Steps, in one tab:
0. Navigate r → b → b2, switch detail to summary, type into an unsent draft textarea.
A. Call `ask_human`; after 1 s, click Expand on b2.
B. Write the patch; wait for the viewer to show version 2.
C. Call `ask_human` again with nothing new.
D. With no `ask_human` waiting, go to b2x and click Expand; then call `ask_human`.
E. Call `get_decisions`.
F. Click Done; call `ask_human` twice; record `status: null` from page JS; call `ask_human`.
G. Rewrite `atlas.html` (append a comment); wait for the tab to reload.

## Observed

| Step | Result |
|---|---|
| A | `status: "deeper"`, `deeper: ["expand:b2"]`, 0.51 s after the click |
| A | hint: "Rewrite the page with those parts expanded (a new revision), then call ask_human again." |
| B | merged 0.29 s after the write; `__loadId` unchanged; page rev 1 |
| B | focus B2, breadcrumb `r / b / b2`, detail summary, hash, draft text: all unchanged; children `B2X (new)`, `B2Y (new)` |
| C | `status: "waiting"`, `deeper: []`, after 5.04 s (the max-wait) |
| D | `status: "deeper"`, `deeper: ["expand:b2x"]`, returned in 0.0 s |
| E | `get_decisions.deeper`: `["expand:b2", "expand:b2x"]` (both, served or not) |
| F | Done → `done` (0.0 s); again → `done` (0.0 s); after `status: null` → `waiting` (5.05 s) |
| F | no reload; page rev 1 throughout A–F |
| G | tab reloaded 1.41 s after the rewrite; page rev 2 |
| G | focus B2X, breadcrumb, detail and map version 2 restored from the hash and `map.json`; draft text lost |

## Verdict

**Answered: yes. Unmodified html-channel 0.3.0 supports the no-reload loop.** Prediction confirmed in every point, all three frictions included. [confirmed, for this script-driven setup]

- **Request path:** `htmlChannel.record("deeper", "expand:<node>")` reaches a waiting `ask_human` in about 0.5 s (its poll interval), and a request made while the agent is busy is returned by the next call.
- **Patch path:** a data file beside the page, polled by the viewer, merges in under 1 s with no reload, so focus, detail, hash and unsent input survive.
- **Served targets aren't returned again** by `ask_human` within one MCP process.
- **Friction 1, stale Done:** after Done, every `ask_human` returns `done` at once until the page records `status: null`. The viewer (or the agent's loop) must clear it.
- **Friction 2, `get_decisions` lists every target at the revision**, served or not. Anything reading it (the `--channel` wake-up path tells the agent to call it) can't tell new requests from served ones.
- **Friction 3, a viewer HTML change reloads the tab:** the hash restores the position, and in-memory state such as a draft is lost. So the HTML must stay fixed across rounds, and drafts would need their own persistence.
- **The `deeper` hint contradicts this design:** it tells the agent to rewrite the page, which would trigger friction 3. [probable effect on an LLM; not tested]

## Not shown

- A real Claude Code session as the agent: the hint's effect, and whether the session writes a correct patch.
- The `--channel` wake-up path, and the MCP-restart case where served targets return once more.
- Patches touching the focused node itself (removing or renaming it); the viewer falls back to the root, which is untested.
- A patch landing mid-interaction (during a click or while typing).
- Mermaid, KaTeX or other kit-rendered blocks inside patched content.
- Map sizes beyond 7 nodes, and poll cost on a large `map.json`.
- Multiple tabs on one map.
