# Spike

## Question

Can an agent's script run inside a map node, in `<iframe sandbox="allow-scripts">`, with html-channel's explorable controls, without reaching the page, the map or the reader's answers?

## Prediction

Yes, once html-channel lets such a frame load its kit.
The frame's origin is opaque, so its module scripts are fetched with CORS, which html-channel didn't allow.

Falsified if: a kit control doesn't work in the frame; the page can't tell which frame sent a message; hiding the frame loses its state; or the frame saves an answer, reads `map.json` or reaches another host.

## Method

Two frames on one page, served by html-channel with `Access-Control-Allow-Origin: *` on `/_kit/` files only, in headless Chromium 159 driven by Playwright.
Each frame held a kit slider, and tried in turn to save, read the map, fetch another host, read the parent's DOM and use storage.
Repeated with the frame's own content policy removed, so the sandbox stood alone.

## Findings

| Tested | Result |
| --- | --- |
| Kit slider in the frame | works; the other frame is unaffected |
| Messages, both ways | arrive; `event.origin` is `"null"`, so only `event.source` tells the frames apart |
| Hide, then show | state kept |
| Save an answer, read the map, another host, parent's DOM, storage | all blocked, also without the frame's own policy |
| Frame navigates itself to another site | blocked by the page's policy |

The prediction held.

Found later, while building: Squint's `=` compares structurally and throws on another frame's window, so the sender check needs `identical?`.

## Consequence

An interactive view is a file shown in a sandboxed frame. html-channel's kit doesn't have to be inlined into it.
