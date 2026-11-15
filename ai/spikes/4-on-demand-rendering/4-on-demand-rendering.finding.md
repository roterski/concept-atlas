# Spike

## Question

On a page served by unmodified html-channel 0.3.0, can a viewer render Mermaid and KaTeX in content it inserts after page start, by calling the kit's own adapters, and does that hold when it renders repeatedly, as it would on every move between nodes?

## Prediction

Yes for a single render; repeated Mermaid renders through the adapter collide.

- P1: page JS can `import("/_kit/viz/mermaid.mjs")` and call `render_BANG_([pre], fail)` on a `<pre data-viz="mermaid">` inserted after start; an `<svg>` appears after it, with no `hc-libs` meta on the page.
  Falsified if the import fails or no `<svg>` appears.
- P2: the same works with `/_kit/viz/katex.mjs` for a `<pre>` (display) and a `<span>` (inline); a `.katex` element appears for each.
  Falsified if either has no `.katex` element.
- P3: a second `render_BANG_` call, while the first diagram is still in the DOM, reuses the id `hc-mermaid-0` and removes or replaces the first diagram.
  Falsified if both diagrams remain in the DOM, each with its own node labels.
- P4: a block that fails to parse calls `fail(pre, i, message)`, and nothing reaches the server's `errors.jsonl` unless the caller reports it.
  Falsified if `fail` isn't called, or a `viz` entry appears in `errors.jsonl`.
- P5: `ready_BANG_()` resolves to `window.mermaid`; calling `mermaid.render(<unique id>, src)` three times gives three diagrams that all remain.
  Falsified if fewer than three remain, or their labels are mixed up.
- P6 (control): a block inserted after start, with no adapter call, stays as text, and the kit reports no error for it.
  Falsified if it renders by itself, or an `undeclared` entry appears.

## Method

A throwaway html-channel 0.3.0 server served one page, `late.html`, with the required kit markup, no `hc-libs` meta and no `data-viz` blocks in its source.
An inline module on the page inserted blocks 500 ms after `load` and wrote its observations into the page as JSON.

```sh
S=<repo>/ai/spike/4-on-demand-rendering
HTML_CHANNEL_HOME=$S/home html-channel serve --root $S/root --port 8794 &
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless --disable-gpu \
  --user-data-dir=$S/chrome-profile --virtual-time-budget=20000 --dump-dom \
  http://127.0.0.1:8794/<mount>/s4/late.html > dom.html
HTML_CHANNEL_HOME=$S/home html-channel check s4/late --root $S/root --port 8794
```

The lines the result depends on:

```js
const add = (tag, lib, text) => { const el = document.createElement(tag); el.dataset.viz = lib; el.textContent = text; host.append(el); return el; };
const fail = (pre, i, msg) => fails.push({ i, msg });

const ctl = add("pre", "mermaid", "graph TD; C1-->C2");          // P6: no adapter call, wait 1.5 s
const M = await import("/_kit/viz/mermaid.mjs");
const a = add("pre", "mermaid", "graph TD; A1-->A2");
await M.render_BANG_([a], fail);                                  // P1
const b = add("pre", "mermaid", "graph TD; B1-->B2");
await M.render_BANG_([b], fail);                                  // P3: a's diagram still in the DOM
const bad = add("pre", "mermaid", "graph TD; -->-->");
await M.render_BANG_([bad], fail);                                // P4
const m = await M.ready_BANG_();                                  // P5
for (const [i, src] of ["graph TD; D1-->D2", "graph TD; E1-->E2", "graph TD; F1-->F2"].entries()) {
  const { svg } = await m.render("cz-" + i, src);
  const d = document.createElement("div"); d.innerHTML = svg; host.append(d);
}
const K = await import("/_kit/viz/katex.mjs");                    // P2
await K.render_BANG_([add("pre", "katex", "\\frac{a}{b}"), add("span", "katex", "x^2"), add("span", "katex", "\\frac{")], kfail);
```

Environment: macOS, Google Chrome headless, Mermaid and KaTeX loaded from jsDelivr at the versions the kit pins.

## Observed

All from one headless run, read from the dumped DOM.

- P6: the control block got no sibling and stayed visible as text after 1.5 s. `errors.jsonl` was never created.
- P1: `/_kit/viz/mermaid.mjs` imported, exporting `ready_BANG_` and `render_BANG_`. The first call produced an `<svg id="hc-mermaid-0">` with labels `A1`, `A2`, and hid the source `<pre>`.
- P3: after the second call the page held one `<svg>`, id `hc-mermaid-0`, labels `B1`, `B2`. The first diagram's `<svg>` was detached and its container's `innerHTML` had length 0.
- P4: the bad block called `fail` once, with `i` 0 and `Parse error on line 1: …`. No notice was shown, the source stayed visible, and `errors.jsonl` was never created.
- Beyond the prediction: the failed call also removed the second diagram. In the final DOM both `hc-viz` containers from P1 and P3 were empty, and the only `<svg>` ids were `cz-0`, `cz-1`, `cz-2`.
- P5: `ready_BANG_()` returned `window.mermaid`. Three `render` calls with ids `cz-0` to `cz-2` left three diagrams in the DOM, labelled `D1 D2`, `E1 E2`, `F1 F2`.
- P2: the `<pre>` got a `.katex-display` element in a `<div class="hc-viz">`; the `<span>` got a `.katex` element in a `<span class="hc-viz">`; the KaTeX stylesheet was loaded. The bad span called `fail` with `i` 2 and stayed as source text.
- `html-channel check` returned `"errors": []`. Its dark screenshot showed the three direct diagrams in the dark theme, the display fraction centred, and `x²` inline.

## Verdict

Answered: yes, a viewer can render Mermaid and KaTeX in late-inserted content with the kit's adapters, but not Mermaid through `render_BANG_` more than one diagram at a time.

- P1, P2, P4, P5 and P6 confirmed.
- P3 confirmed, and stronger than predicted: every `render_BANG_` call starts its ids at `hc-mermaid-0`, so each call, including one that fails, removes the diagram the previous call drew.
- The path that holds for repeated renders is `ready_BANG_()` plus `mermaid.render` with an id the caller keeps unique.
- KaTeX rendered in the single call tried; its adapter assigns no ids (read in `runtime/viz/katex.cljs`), so the Mermaid collision has no counterpart there, though repeated calls were not run.
- On this path, failures reach only the caller's `fail` callback: the reader sees no notice and the agent sees no `viz` error unless the viewer adds both.

## Not shown

- Whether `ready_BANG_` and `render_BANG_` are a stable interface: they are squint-compiled names of internal functions, not documented in CONVENTION.md.
- A real browser tab; only headless Chrome ran.
- Two diagrams from one `render_BANG_` call (ids `hc-mermaid-0` and `-1`), which the kit's own start does and which should not collide.
- KaTeX rendered in several separate calls, Vega-Lite, and the statechart control.
- A colour-scheme change after the first render: Mermaid's theme is set once in `ready_BANG_`.
- Render time per diagram, and behaviour offline or with the CDN unreachable.
- Reporting a late failure with `htmlChannel.reportError("viz", …)` from the viewer.
