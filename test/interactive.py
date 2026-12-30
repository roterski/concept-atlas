"""Interactive node views in a real browser: shown in a sandboxed frame, kept while the
reader is elsewhere, reported when they fail, and driven by `concept-atlas check`.

  .venv/bin/python test/interactive.py
"""
import json, os
from playwright.sync_api import sync_playwright, expect
from support import Sandbox, fail, get, run, wait_for

PORT = 18795

SLIDER = """<p>Speed <span data-scrub="v" data-target="road" data-min="0" data-max="9" data-value="4">4</span></p>
<div data-instrument="road"><output id="o"></output></div>
<script>
  const road = document.querySelector("[data-instrument=road]");
  road.addEventListener("hc-param", e => { document.getElementById("o").textContent = "v" + e.detail.value; });
</script>"""
DEAD = '<div data-instrument="dead"><button type="button">Press</button></div>'
NOISY = """<div data-instrument="n"><label>x <input id="x" type="range" min="0" max="9" value="1"></label><output id="o"></output></div>
<script>
  document.getElementById("x").oninput = e => {
    document.getElementById("o").textContent = e.target.value;
    parent.postMessage({hcFrame: "state", state: "x".repeat(20000)}, "*");
    parent.postMessage({hcFrame: "navigate", to: "r.9"}, "*");
    if (e.target.value === "7") throw new Error("seven is broken");
  };
</script>"""


def rep(body):
    return {"format": "html", "body": body}


def node(title, **extra):
    return {"title": title, "gist": "What %s is" % title.lower(), "edgeType": "part-of", "summary": "About %s." % title.lower(), **extra}


def main():
    sb = Sandbox(PORT)
    try:
        sb.atlas("new", "m", "--concept", "Motion")
        root = node("Motion", representations={"explanation": rep("<p>Things move.</p>"), "interactive": rep(SLIDER)})
        root["edgeType"] = "root"
        sb.apply("m", [{"op": "addNode", "id": "r", "node": root},
                       *[{"op": "addNode", "id": "r.%d" % i, "node": node("Part %d" % i, representations={"interactive": rep(SLIDER)})}
                         for i in (1, 2, 3)],
                       {"op": "addNode", "id": "r.4", "node": node("Noisy", representations={"interactive": rep(NOISY)})},
                       {"op": "addNode", "id": "r.5", "node": node("Plain", representations={"explanation": rep("<p>x</p>")})},
                       {"op": "setStatus", "status": "ready"}])
        d = sb.root / "atlas-m"
        atlas = json.loads((d / "map.json").read_text())
        kept = atlas["nodes"]["r"]["representations"]["interactive"]
        if kept != {"status": "ready", "file": "interactive/r-1.html"} or not (d / kept["file"]).is_file():
            fail("the map holds %s" % kept)
        print("A ok: the map holds a file name, and the file is there")

        sb.serve()
        url = "http://127.0.0.1:%d" % PORT
        page_url = sb.atlas("open", "m")["url"]
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = browser.new_context().new_page()  # a context of its own, so a second tab can share it
            asked = []
            page.on("request", lambda r: asked.append(r.url.rsplit("/", 1)[-1]))
            page.goto(page_url + "#node=r&format=interactive&detail=full")
            shown = lambda: page.frame_locator(".atlas-frame:not([hidden]) iframe")
            expect(shown().locator("#o")).to_have_text("v4")
            if page.locator(".atlas-frame iframe").get_attribute("sandbox") != "allow-scripts":
                fail("the frame's sandbox isn't allow-scripts alone")
            shown().locator("[data-scrub]").press("ArrowRight")
            expect(shown().locator("#o")).to_have_text("v5")
            if "node=r&" not in page.evaluate("location.hash"):
                fail("an arrow key inside the interactive moved the map")
            shown().locator("[data-scrub]").press("Escape")
            expect(page.locator("#atlas-title")).to_be_focused()  # Escape arrives as a message
            page.keyboard.press("ArrowDown")
            expect(page.locator("#atlas-title")).to_have_text("Part 1")
            print("B ok: arrows drive the interactive; Escape gives them back to the map")

            page.keyboard.press("ArrowUp")
            expect(shown().locator("#o")).to_have_text("v5")
            for n in range(4):                       # r.1, r.2, r.3, r.4: r's frame is dropped
                page.keyboard.press("n")
                expect(page.locator(".atlas-frame:not([hidden])")).to_have_count(1)
            if page.locator(".atlas-frame").count() != 3:
                fail("%d frames alive, expected 3" % page.locator(".atlas-frame").count())
            page.evaluate("location.hash = '#node=r&format=interactive&detail=full'")
            expect(shown().locator("#o")).to_have_text("v5")
            print("C ok: three frames stay alive; a dropped one comes back with its settings")

            chip = page.locator("#atlas-compose-settings")
            expect(chip).to_contain_text("Sent along: v = 5")
            ask = lambda text: (page.locator("#atlas-compose-text").fill(text), page.locator("#atlas-compose-add").click())
            ask("why 5?")
            chip.get_by_role("button").click()
            ask("in general?")
            expect(chip).to_contain_text("Sent along")         # leaving out counts once
            page.locator("button", has_text="Send round (2)").click()
            wait_for(lambda: sb.atlas("pending", "m")["requests"], 10, "the round didn't arrive")
            sent = sb.atlas("pending", "m")["requests"]
            if [(r["text"], r.get("settings")) for r in sent] != [("why 5?", "v = 5"), ("in general?", None)]:
                fail("the agent got %s" % sent)
            sb.apply("m", [{"op": "resolve", "request": r["id"], "by": [], "note": "seen"} for r in sent])
            print("C2 ok: a question takes the interactive's settings along, unless the reader leaves them out")

            page.evaluate("location.hash = '#node=r&format=explanation&detail=gist'")
            things = page.locator("#atlas-things-to-try button")
            expect(things).to_have_text(["Motion", "Part 1", "Part 2", "Part 3", "Noisy"])  # not Plain
            things.nth(2).click()
            expect(page.locator("#atlas-title")).to_have_text("Part 2")
            expect(shown().locator("#o")).to_have_text("v4")   # shown in full, though the reader was at gist
            expect(things).to_have_count(0)                    # only on the opening screen
            page.keyboard.press("Backspace")
            expect(page.locator("#atlas-title")).to_have_text("Motion")
            things.first.click()                               # the root's own interactive
            expect(shown().locator("#o")).to_have_text("v5")
            print("C3 ok: the opening screen links every interactive, and opens it in full")

            other = page.context.new_page()
            other.goto(page_url + "#node=r&format=interactive&detail=full")
            theirs = other.frame_locator(".atlas-frame:not([hidden]) iframe")
            expect(theirs.locator("#o")).to_have_text("v5")
            expect(other.locator("#atlas-compose-settings")).to_contain_text("v = 5")  # restored, not touched here
            theirs.locator("[data-scrub]").press("End")
            expect(other.locator("#atlas-compose-settings")).to_contain_text("v = 9")
            other.close()
            page.locator("#atlas-compose-type").select_option("comment")
            expect(chip).to_be_empty()                         # a note is never sent
            page.locator("#atlas-compose-type").select_option("question")
            expect(chip).to_contain_text("v = 5")              # not the other tab's 9
            print("C4 ok: settings are those on screen in this tab, and a note to self claims to send none")

            page.evaluate("location.hash = '#node=r.4&format=interactive&detail=full'")
            shown().locator("#x").fill("5")
            expect(shown().locator("#o")).to_have_text("5")
            page.wait_for_timeout(400)
            stored = page.evaluate("Object.entries(localStorage).find(([k]) => k.endsWith('interactive-state'))[1]")
            if "xxxx" in stored or "Noisy" not in page.locator("#atlas-title").inner_text():
                fail("a message that is too long or of an unknown type had an effect")
            shown().locator("#x").fill("7")
            expect(page.locator(".atlas-frame:not([hidden]) .atlas-note")).to_be_visible()
            wait_for(lambda: sb.atlas("pending", "m").get("interactiveErrors"), 10, "the error didn't reach the agent")
            errors = sb.atlas("pending", "m")["interactiveErrors"]
            if [(e["node"], e["file"]) for e in errors] != [("r.4", "interactive/r.4-1.html")] or "seven is broken" not in errors[0]["message"]:
                fail("the agent sees %s" % errors)
            print("D ok: unknown and oversized messages are ignored; a script error is shown and reaches the agent")

            page.evaluate("location.hash = '#node=r.5&format=explanation&detail=full'")
            expect(page.locator("#atlas-compose-settings")).to_be_empty()
            page.locator("button", has_text="+ interactive").click()
            wait_for(lambda: sb.atlas("pending", "m")["requests"], 10, "asking for an interactive sent nothing")
            r = sb.atlas("pending", "m")["requests"][0]
            if (r["type"], r["node"], r["kind"]) != ("rerepresent", "r.5", "interactive"):
                fail("the request is %s" % r)
            sb.apply("m", [{"op": "setRep", "id": "r.5", "kind": "interactive", "rep": rep(SLIDER)},
                           {"op": "resolve", "request": r["id"], "by": ["r.5#interactive"]}])
            page.get_by_role("button", name="interactive", exact=True).click()
            expect(shown().locator("#o")).to_have_text("v4")
            print("E ok: + interactive asks for one, and the answer appears without a reload")

            asked.clear()
            page.wait_for_timeout(5000)
            if "map.json" in asked or asked.count("version.json") < 3:
                fail("an idle map asked for %s" % asked)
            (d / "version.json").unlink()
            asked.clear()
            page.wait_for_timeout(2500)
            if "map.json" not in asked:
                fail("without version.json the map isn't read")
            print("F ok: an idle map downloads only version.json; without that file it reads the map as before")

            page.emulate_media(color_scheme="light")
            color = lambda: shown().locator("body").evaluate("getComputedStyle(document.body).color")
            light = color()
            page.emulate_media(color_scheme="dark")
            wait_for(lambda: color() != light, 5, "the interactive didn't follow dark mode")
            if os.environ.get("SHOTS"):
                page.screenshot(path=os.environ["SHOTS"] + "/dark.png")
            page.set_viewport_size({"width": 390, "height": 800})
            wide = page.evaluate("document.documentElement.scrollWidth")
            if wide > 390:
                fail("the page is %d px wide at 390 px" % wide)
            if os.environ.get("SHOTS"):
                page.screenshot(path=os.environ["SHOTS"] + "/phone.png")
            print("G ok: a running interactive follows dark mode, and fits a phone")
            browser.close()

        # an older viewer refuses, and says what to do
        (d / "viewer/atlas/frames.mjs").unlink()
        f = sb.dir / "more.json"
        f.write_text(json.dumps([{"op": "setRep", "id": "r", "kind": "interactive", "rep": rep(SLIDER)}]))
        refused = sb.atlas("apply", "m", str(f), ok=False)
        if refused["applied"] or "--upgrade" not in refused["problems"][0]["text"]:
            fail("an older viewer took an interactive: %s" % refused)
        sb.atlas("open", "m", "--upgrade")
        sb.apply("m", json.loads(f.read_text()))
        print("H ok: a map with an older viewer refuses an interactive until it is upgraded")

        sb.atlas("new", "c", "--concept", "Check")
        top = {**root, "representations": {"interactive": rep(SLIDER)}}
        sb.apply("c", [{"op": "addNode", "id": "r", "node": top},
                       {"op": "addNode", "id": "r.1", "node": node("Dead", representations={"interactive": rep(DEAD)})}])
        if os.environ.get("HTML_CHANNEL_CHROME"):
            env = sb.env
            sb.env = lambda: {**env(), "HTML_CHANNEL_CHROME": os.environ["HTML_CHANNEL_CHROME"]}
        report = sb.atlas("check", "c", ok=False)
        if "unchecked" in report:
            if report["unchecked"] != ["r", "r.1"] or "Tell the user" not in report["hint"]:
                fail("without a browser the check said %s" % report)
            print("I ok: without a browser the check lists every view as unchecked")
        else:
            if [p["node"] for p in report["problems"]] != ["r.1"] or "inert" not in report["problems"][0]["text"]:
                fail("the check said %s" % report)
            print("I ok: the check drives each view, and names the one whose control does nothing")
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
