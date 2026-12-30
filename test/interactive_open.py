"""Interactive views in the viewer: cases that reproduce findings of the review.

  .venv/bin/python test/interactive_open.py

Each failure is listed with its finding's id. The cases of SKIPPED are left out, because their
finding waits for the user's decision.
"""
import json
from playwright.sync_api import sync_playwright
from support import Sandbox, fail, run

PORT = 18796

# finding: why its cases don't run
SKIPPED = {"window-sized-height": "open: the user chooses between 25A, stop following a height that only climbs, and 25B, refuse innerHeight"}

SLIDER = '<div data-instrument="s"><label>speed <input id="x" type="range" min="0" max="9" value="1"></label></div>'
TICKING = SLIDER + "<script>let n = 0; setInterval(() => htmlChannel.saveState({n: ++n}), 200)</script>"
# what Three.js examples do: the canvas follows the window
WINDOW_SIZED = """<div data-instrument="w"><canvas id="c"></canvas><button type="button" onclick="this.textContent += 1">Go</button></div>
<script>const size = () => { c.width = innerWidth; c.height = innerHeight; }; addEventListener("resize", size); size();</script>"""
BROKEN = SLIDER + "<script>null.f</script>"
TYPED = SLIDER + "<script>/** @returns {Promise<object>} */ async function load() { return {}; }</script>"


def rep(body):
    return {"format": "html", "body": body}


def main():
    sb = Sandbox(PORT)
    broken = []

    def case(finding, name, ok, seen):
        print("%s  %s%s" % ("ok  " if ok else "FAIL", name, "" if ok else ": %s [%s]" % (seen, finding)))
        if not ok:
            broken.append(name)

    try:
        node = lambda title, body, edge: {"title": title, "gist": "What it is", "edgeType": edge, "summary": "About it.",
                                          "representations": {"interactive": rep(body)}}
        sb.atlas("new", "m", "--concept", "Motion")
        sb.apply("m", [{"op": "addNode", "id": "r", "node": node("Ticking", TICKING, "root")},
                       {"op": "addNode", "id": "r.1", "node": node("Sized", WINDOW_SIZED, "part-of")},
                       {"op": "addNode", "id": "r.2", "node": node("Broken", BROKEN, "part-of")},
                       {"op": "setStatus", "status": "ready"}])
        f = sb.dir / "typed.json"
        f.write_text(json.dumps([{"op": "setRep", "id": "r.1", "kind": "interactive", "rep": rep(TYPED)}]))
        answer = sb.atlas("apply", "m", str(f), ok=False)
        case("typed-code-refused", "a type in a comment isn't an element", answer["applied"], answer.get("problems"))
        if answer["applied"]:
            sb.apply("m", [{"op": "setRep", "id": "r.1", "kind": "interactive", "rep": rep(WINDOW_SIZED)}])

        sb.serve()
        url = sb.atlas("open", "m")["url"]
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = browser.new_page()
            iframe = page.locator(".atlas-frame:not([hidden]) iframe")
            slider = page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#x")

            def started():
                """Waits for the kit in the frame on screen: before that it keeps only what a reader sets, and `fill` sends events as a script does."""
                slider.wait_for()
                src = iframe.get_attribute("src")
                next(f for f in page.frames if f.url.endswith(src)).wait_for_function("window.htmlChannel?.stateChanged")

            page.goto(url + "#node=r.1&format=interactive&detail=full")
            iframe.wait_for()
            sized = "a canvas sized to the window settles"
            if "window-sized-height" in SKIPPED:
                print("skip  %s [window-sized-height, %s]" % (sized, SKIPPED["window-sized-height"]))
            else:
                page.wait_for_timeout(1500)
                first = iframe.evaluate("e => e.offsetHeight")
                page.wait_for_timeout(1500)
                later = iframe.evaluate("e => e.offsetHeight")
                case("window-sized-height", sized, first == later, "%d px, then %d px" % (first, later))

            page.evaluate("location.hash = '#node=r&format=interactive&detail=full'")
            started()
            slider.fill("3")
            sb.apply("m", [{"op": "setRep", "id": "r", "kind": "interactive", "rep": rep(SLIDER)}])   # the agent fixes the view
            page.locator("iframe[src$='r-1.html']").wait_for(state="hidden")
            started()
            slider.press("ArrowRight")   # fill() sends a script's event, which counts only after one of the reader's
            slider.fill("8")
            page.wait_for_timeout(800)
            page.reload()
            slider.wait_for()
            page.wait_for_timeout(800)
            case("replaced-view-overwrites", "a replaced view leaves the new one's settings alone",
                 slider.input_value() == "8", "set to 8, a reload shows %s" % slider.input_value())

            page.evaluate("location.hash = '#node=r.2&format=interactive&detail=full'")
            slider.wait_for()
            page.wait_for_timeout(500)
            case("failure-notice-erased", "a view that fails while loading says so",
                 page.locator(".atlas-frame:not([hidden]) .atlas-note").is_visible(), "no notice")
            browser.close()
        if broken:
            fail("%d cases: %s" % (len(broken), "; ".join(broken)))
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
