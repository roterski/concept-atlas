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
# posts what an old or careless frame script may: settings longer than the viewer keeps
LONG = SLIDER + """<script>x.oninput = () => setTimeout(() => parent.postMessage({hcFrame: "state", state: null,
  settings: x.value === "2" ? "\U0001F600".repeat(400) : Array.from({length: 40}, (_, i) => "Parameter " + i + " = 123456").join(", ")}, "*"), 300)</script>"""
# Play moves the slider on a timer, which sends no event
PLAYING = SLIDER + """<button id="play" type="button">Play</button><script>play.onclick = () => {
  const t = setInterval(() => { if (++x.valueAsNumber >= 7) clearInterval(t); }, 40); };</script>"""
# goes on moving the slider once started, so its settings change all the time
MOVING = SLIDER + """<button id="play" type="button">Play</button><script>play.onclick = () => setInterval(() => { x.value = 1 + x.value % 9; }, 200);</script>"""
# the arrow keys move the slider, which sends no event
KEYED = SLIDER + """<canvas id="c" tabindex="0" width="50" height="50"></canvas><script>c.onkeydown = () => { x.valueAsNumber++; };</script>"""
# a field that takes effect when the reader leaves it, which pressing "Add" on the map does
LEFT = SLIDER + """<label>guess <input id="t" type="number" value="1"></label><script>t.onblur = () => {
  x.value = t.value; x.dispatchEvent(new Event("input", {bubbles: true})); };</script>"""
COMMITTED = SLIDER + """<label>guess <input id="t" type="number" value="1"></label><script>t.onchange = () => {
  x.value = t.value; htmlChannel.saveState({guess: +t.value}); };</script>"""
# never answers the map's question for the latest settings, as an older kit
SILENT = SLIDER + """<label>guess <input id="t" type="number" value="1"></label><script>
  addEventListener("message", e => { if (e.data.hcFrame === "ask") e.stopImmediatePropagation(); }, true);</script>"""
# a field whose change takes the view longer to work out than the map waits for its answer
SLOW = SLIDER + """<label>guess <input id="t" type="number" value="1"></label><script>t.onchange = () => {
  const start = performance.now(); while (performance.now() - start < 500); x.value = t.value; x.dispatchEvent(new Event("input", {bubbles: true})); };</script>"""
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
                       {"op": "addNode", "id": "r.3", "node": node("Long", LONG, "part-of")},
                       {"op": "addNode", "id": "r.4", "node": node("Playing", PLAYING, "part-of")},
                       {"op": "addNode", "id": "r.5", "node": node("Moving", MOVING, "part-of")},
                       {"op": "addNode", "id": "r.6", "node": node("Keyed", KEYED, "part-of")},
                       {"op": "addNode", "id": "r.6.1", "node": node("Left", LEFT, "part-of")},
                       {"op": "addNode", "id": "r.6.2", "node": node("Committed", COMMITTED, "part-of")},
                       {"op": "addNode", "id": "r.6.3", "node": node("Silent", SILENT, "part-of")},
                       {"op": "addNode", "id": "r.6.4", "node": node("Slow", SLOW, "part-of")},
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

            def sent_settings():
                page.locator("#atlas-compose-text").fill("why?")
                page.locator("#atlas-compose-add").click()
                return page.evaluate("JSON.parse(Object.entries(localStorage).find(([k]) => k.endsWith(':drafts'))[1]).at(-1).settings")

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

            page.evaluate("location.hash = '#node=r.3&format=interactive&detail=full'")
            started()
            for value, right in (("5", lambda s: s.endswith(" = 123456, …") and s.count("123456") == s.count("Parameter")),
                                 ("2", lambda s: s == "\U0001F600" * 249 + "…")):
                slider.fill(value)
                page.wait_for_timeout(600)
                sent = sent_settings()
                case("settings-cut", "long settings end after a whole one, marked (%s)" % value, len(sent) <= 500 and right(sent), repr(sent[-60:]))

            page.evaluate("location.hash = '#node=r.4&format=interactive&detail=full'")
            started()
            slider.fill("3")
            page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#play").click()
            page.wait_for_timeout(1500)
            sent = sent_settings()
            case("later-changes-missed", "a question carries what Play has set since", (slider.input_value(), sent) == ("7", "speed = 7"),
                 "the slider is at %s, the question says %r" % (slider.input_value(), sent))

            page.evaluate("location.hash = '#node=r.5&format=interactive&detail=full'")
            started()
            page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#play").click()
            leave_out = page.locator("#atlas-compose-settings button")
            leave_out.focus()
            page.wait_for_timeout(1500)
            case("leave-out-loses-focus", "\"leave out\" keeps the focus while a view moves", leave_out.evaluate("b => b === document.activeElement"), "focus lost")
            for words in ("Send your settings along", "leave out"):
                page.keyboard.press("Enter")
                page.wait_for_timeout(300)
                seen = page.evaluate("document.activeElement.textContent")
                case("leave-out-loses-focus", "pressed, it says \"%s\" and keeps the focus" % words, seen == words, seen[:80])

            page.evaluate("location.hash = '#node=r.6&format=interactive&detail=full'")
            started()
            seen = []
            for _ in range(3):   # a look each second may come just in time once
                slider.fill("3")
                page.wait_for_timeout(1300)
                page.locator("#atlas-compose-text").fill("why?")
                page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#c").press("ArrowRight")
                page.wait_for_timeout(200)
                page.locator("#atlas-compose-add").click()
                seen.append(page.evaluate("JSON.parse(Object.entries(localStorage).find(([k]) => k.endsWith(':drafts'))[1]).at(-1).settings"))
            case("drag-not-counted", "a question sent right after a key carries what the key set", seen == ["speed = 4"] * 3, seen)

            finger = browser.new_context(has_touch=True).new_page()
            for name, tab, press in (("a click", page, lambda x, y: (page.mouse.move(x, y), page.mouse.down(), page.wait_for_timeout(60), page.mouse.up())),
                                     ("a tap", finger, finger.touchscreen.tap)):
                for id, how, right in (("r.6.1", "leaving", "speed = {0}, guess = {0}"), ("r.6.2", "changing", 'speed = {0}, guess = {0}, {{"guess":{0}}}')):
                    tab.goto(url + "#node=%s&format=interactive&detail=full" % id)
                    field = tab.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#t")
                    field.wait_for()
                    tab.wait_for_timeout(1000)
                    seen = []
                    for value in ("4", "5", "6"):
                        tab.locator("#atlas-compose-text").fill("why?")
                        field.click()
                        tab.keyboard.press("Control+a")
                        tab.keyboard.press(value)
                        tab.wait_for_timeout(500)
                        box = tab.locator("#atlas-compose-add").bounding_box()
                        press(box["x"] + box["width"] / 2, box["y"] + box["height"] / 2)
                        tab.wait_for_timeout(300)
                        seen.append(tab.evaluate("JSON.parse(Object.entries(localStorage).find(([k]) => k.endsWith(':drafts'))[1]).at(-1).settings"))
                    case("later-changes-missed", "%s on Add that leaves a field carries what %s it sets" % (name, how),
                         seen == [right.format(v) for v in "456"], seen)
            finger.context.close()

            # what "Explain differently" sends can't be changed after, so it waits for the frame, but not for ever
            posted = []
            page.on("request", lambda r: posted.append(r.post_data or "") if r.method == "POST" else None)
            for id, how, right in (("r.6.1", "carries what the press on Add set", "speed = 4, guess = 4"),
                                   ("r.6.3", "goes with the last known settings when the frame doesn't answer", "speed = 1, guess = 4")):
                page.goto(url + "#node=%s&format=interactive&detail=full" % id)
                field = page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#t")
                field.wait_for()
                page.wait_for_timeout(1000)
                page.locator("#atlas-compose-type").select_option("rerepresent")
                page.locator("#atlas-compose-text").fill("simpler")
                field.click()
                page.keyboard.press("Control+a")
                page.keyboard.press("4")
                page.wait_for_timeout(500)
                posted.clear()
                page.locator("#atlas-compose-add").click()
                page.wait_for_timeout(900)
                sent = [p for p in posted if "rerepresent" in p]
                case("later-changes-missed", "\"Explain differently\" %s" % how, len(sent) == 1 and right in sent[0], posted)

            page.goto(url + "#node=r.6.4&format=interactive&detail=full")
            field = page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#t")
            field.wait_for()
            page.wait_for_timeout(1000)
            page.locator("#atlas-compose-type").select_option("question")
            seen = []
            for value in "456":
                page.locator("#atlas-compose-text").fill("why?")
                field.click()
                page.keyboard.press("Control+a")
                page.keyboard.press(value)
                page.wait_for_timeout(500)
                page.locator("#atlas-compose-add").click()
                page.wait_for_timeout(1500)
                seen.append(page.evaluate("JSON.parse(Object.entries(localStorage).find(([k]) => k.endsWith(':drafts'))[1]).at(-1).settings"))
            case("later-changes-missed", "a question waiting to be sent gets what a slow view sets",
                 seen == ["speed = %s, guess = %s" % (v, v) for v in "456"], seen)

            kept = []
            for i in range(3):
                page.goto("about:blank")
                page.goto(url + "#node=r.6.3&format=interactive&detail=full")
                field = page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#t")
                field.wait_for()
                page.wait_for_timeout(1000)
                page.locator("#atlas-compose-type").select_option("rerepresent")
                page.locator("#atlas-compose-text").fill("left %d" % i)
                page.evaluate("document.getElementById('atlas-compose-add').click(); setTimeout(() => location.reload(), 100)")
                page.wait_for_timeout(1200)
                there = page.evaluate("fetch('_decisions?page=atlas', {cache: 'no-store'}).then(r => r.text())")
                kept.append("left %d" % i in there or page.locator("#atlas-compose-text").input_value() == "left %d" % i)
            case("request-lost-on-leave", "\"Explain differently\" isn't lost when the reader leaves before the frame answers", kept == [True] * 3, kept)

            page.goto("about:blank")
            page.goto(url + "#node=r.6.3&format=interactive&detail=full")
            page.frame_locator(".atlas-frame:not([hidden]) iframe").locator("#t").wait_for()
            page.wait_for_timeout(1000)
            page.locator("#atlas-compose-type").select_option("rerepresent")
            page.locator("#atlas-compose-text").fill("once")
            posted.clear()
            page.evaluate("""() => { const add = document.getElementById('atlas-compose-add'), text = document.getElementById('atlas-compose-text');
              add.click(); add.click(); setTimeout(() => { text.value = 'typed on'; text.dispatchEvent(new Event('input')); }, 100); }""")
            page.wait_for_timeout(900)
            sent, left = [p for p in posted if "rerepresent" in p], page.locator("#atlas-compose-text").input_value()
            case("request-lost-on-leave", "a second press while the first waits sends nothing more, and text typed on meanwhile stays",
                 len(sent) == 1 and "once" in sent[0] and left == "typed on", (sent, left))
            page.locator("#atlas-compose-add").click()
            page.wait_for_timeout(900)
            sent, left = [p for p in posted if "rerepresent" in p], page.locator("#atlas-compose-text").input_value()
            case("request-lost-on-leave", "the next request goes out, and then the box is empty", len(sent) == 2 and "typed on" in sent[1] and left == "", (sent, left))
            browser.close()
        if broken:
            fail("%d cases: %s" % (len(broken), "; ".join(broken)))
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
