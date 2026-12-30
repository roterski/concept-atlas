"""The whole loop, scripted, with no model: a script plays the agent, a browser the reader.

  .venv/bin/python test/loop.py

  A  an empty map shows a placeholder
  B  the skeleton appears in the open tab without a reload; moves by key
  C  a request made while the map is filling is queued, and doesn't end the wait
  D  four fills applied at once: the reader keeps position, detail, scroll and draft
  E  the map turns ready: the wait reports the queued request; a patch answers it
  F  formats: sticky, in the URL hash, restored by a reload; diagrams stay drawn
  G  a number key only chooses the format; a missing format is requested with one click
  H  drafts survive a reload; a round is sent as one target; a comment is never sent
  I  a diagram that fails is reported; a hand-edited body runs no script, loads nothing from
     another host (the page's content policy) and can't cover the viewer
  J  overview, reading order, links and back
  K  with no agent, a request stays "sent"; "go deeper" can't be sent twice
  L  request labels don't overlap their text; a long request doesn't widen the page; a second tab sees drafts
  M  Finish ends the wait; the page is still at revision 1 and passes html-channel's check
"""
import json, subprocess
from playwright.sync_api import sync_playwright, expect
from support import POLL_MS, Sandbox, example_patch, fail, get, run, wait_for

PORT = 18791
SLUG = "git"


def view(page):
    """{node, format, detail} from the URL hash."""
    return page.evaluate("Object.fromEntries(new URLSearchParams(location.hash.slice(1)))")


def press(page, *keys):
    page.evaluate("document.activeElement && document.activeElement.blur()")
    for k in keys:
        page.keyboard.press(k)


def go(page, node):
    page.evaluate("id => { location.hash = 'node=' + id }", node)
    expect(page.locator("#atlas-title")).to_have_text(TITLES[node])


TITLES = {}


def main():
    sb = Sandbox(PORT)
    try:
        made = sb.atlas("new", SLUG, "--concept", "How Git stores history",
                        "--audience", "A developer who treats Git as a black box", "--goal", "Predict what a command does")
        url, map_dir = made["url"], sb.root / ("atlas-" + SLUG)
        sb.serve()
        skeleton, fill = example_patch("skeleton.patch.json"), example_patch("fill.patch.json")
        TITLES.update({op["id"]: op["node"]["title"] for op in skeleton if op["op"] == "addNode"})
        rev = lambda: json.loads(get(url.rsplit("/", 1)[0] + "/_rev?page=atlas")[1])["rev"]

        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            profile = browser.new_context(viewport={"width": 1100, "height": 900})
            page = profile.new_page()
            page_errors = []
            # the page's content policy. Playwright reports a request the policy stops as one that
            # failed with "csp", so `outside` lists requests to another host it let go
            blocked, tried = [], []
            page.on("requestfailed", lambda r: blocked.append(r.url) if "csp" in (r.failure or "").lower() else None)
            page.on("request", lambda r: tried.append(r.url)
                    if not r.url.startswith(("http://127.0.0.1", "data:", "https://cdn.jsdelivr.net/")) else None)
            outside = lambda: [u for u in tried if u not in blocked]
            page.on("pageerror", lambda e: page_errors.append(str(e)))

            # --- A: empty map
            page.goto(url)
            expect(page.locator("#decide-offline")).to_be_hidden(timeout=5000)
            expect(page.locator("#atlas-empty")).to_be_visible()
            expect(page.locator("#atlas-head h1")).to_have_text("How Git stores history")
            expect(page.locator(".atlas-scope")).to_contain_text("A developer who treats Git as a black box")
            expect(page.locator(".atlas-scope")).to_contain_text("Predict what a command does")
            page.evaluate("window.__loadId = Math.random()")
            load_id = page.evaluate("window.__loadId")
            print("A ok: placeholder and scope shown for an empty map")

            # --- B: skeleton arrives in the open tab
            sb.apply(SLUG, skeleton)
            expect(page.locator("#atlas-title")).to_have_text("Git history", timeout=POLL_MS)
            expect(page.locator(".atlas-filling")).to_contain_text("85 of 85 nodes have only a gist")
            expect(page.locator("#atlas-children .atlas-card")).to_have_count(4)
            expect(page.locator("#atlas-children .atlas-card.atlas-gist-only")).to_have_count(4)
            press(page, "ArrowDown")
            expect(page.locator("#atlas-title")).to_have_text("Objects")
            press(page, "ArrowRight")
            expect(page.locator("#atlas-title")).to_have_text("The commit graph")
            expect(page.locator("#atlas-prev .atlas-card strong")).to_have_text("Objects")
            expect(page.locator("#atlas-next .atlas-card strong")).to_have_text("References")
            expect(page.locator("#atlas-crumbs")).to_contain_text("Git history")
            press(page, "ArrowUp")
            expect(page.locator("#atlas-title")).to_have_text("Git history")
            press(page, "ArrowDown")
            expect(page.locator("#atlas-title")).to_have_text("The commit graph")  # the child last visited, not the first
            press(page, "h")
            expect(page.locator("#atlas-title")).to_have_text("Objects")
            press(page, "h")
            expect(page.locator("#atlas-title")).to_have_text("Objects")  # an edge: no wrap-around
            press(page, "l")
            assert page.evaluate("window.__loadId") == load_id, "the tab reloaded"
            print("B ok: skeleton merged without a reload; up, down, left, right; down returns to the last child")

            # --- C: a request while filling is queued
            wait = sb.atlas_start("wait", SLUG, "--idle", "120")
            press(page, "-")  # detail: full -> summary
            page.fill("#atlas-compose-text", "half a thought")
            page.click(".atlas-expand")
            page.set_viewport_size({"width": 1100, "height": 400})
            page.evaluate("window.scrollTo(0, 150)")
            scrolled = page.evaluate("window.scrollY")
            assert scrolled > 0, "the page is too short to test the scroll position"
            row = page.locator(".atlas-request[data-state=queued]")
            expect(row).to_have_count(1)
            expect(row).to_contain_text("Go deeper")
            wait_for(lambda: any(e["id"] == "deeper" for e in sb.entries(SLUG)), 5, "the request never reached the server")
            sent = [e for e in sb.entries(SLUG)]
            assert [e["id"][:4] for e in sent] == ["req-", "deep"], "the request must be saved before it becomes a target: %s" % sent
            assert sent[0]["value"] == {"type": "expand", "node": "r.2"}, sent[0]
            assert sent[1]["value"] == sent[0]["id"], sent
            request_id = sent[0]["id"]
            page.wait_for_timeout(1200)
            assert wait.poll() is None, "the wait ended on a request made while the map was filling"
            print("C ok: a request made during filling is queued, saved before its target, and the wait keeps waiting")

            # --- D: four fills at once, reader undisturbed
            fills = [op for op in fill if op["op"] == "fill"]
            procs = []
            for i, op in enumerate(fills[1:]):  # r.1 … r.4, as four agents would
                f = sb.dir / ("fill-%d.json" % i)
                f.write_text(json.dumps([op]))
                procs.append(sb.atlas_start("apply", SLUG, str(f)))
            assert [p.wait(timeout=60) for p in procs] == [0, 0, 0, 0], "a concurrent apply failed"
            sb.apply(SLUG, [fills[0]])
            expect(page.locator(".atlas-summary")).to_contain_text("Each commit stores the hashes", timeout=POLL_MS)
            assert view(page) == {"node": "r.2", "detail": "summary"}, view(page)
            expect(page.locator("#atlas-compose-text")).to_have_value("half a thought")
            assert page.evaluate("window.scrollY") == scrolled, "a merge moved the scroll position"
            page.set_viewport_size({"width": 1100, "height": 900})
            expect(page.locator(".atlas-filling")).to_contain_text("80 of 85")
            expect(page.locator("#atlas-prev .atlas-new")).to_have_count(1)  # r.1 was filled since we looked
            assert page.evaluate("window.__loadId") == load_id, "the tab reloaded"
            assert json.loads((map_dir / "map.json").read_text())["version"] == 6
            print("D ok: four concurrent fills landed; focus, detail, scroll and draft kept; the filled neighbour is marked new")

            # --- E: ready -> the wait reports the queued request -> a patch answers it
            sb.apply(SLUG, [op for op in fill if op["op"] != "fill"])  # Q&A, links, status ready
            out, _ = wait.communicate(timeout=10)
            report = json.loads(out)
            assert report["status"] == "requests" and [r["id"] for r in report["requests"]] == [request_id], report
            context = report["requests"][0]["context"]
            assert [n["id"] for n in context["path"]] == ["r", "r.2"] and len(context["children"]) == 4, context
            expect(page.locator(".atlas-filling")).to_have_count(0, timeout=POLL_MS)
            expect(page.locator(".atlas-request[data-state=sent]")).to_have_count(1)
            sb.apply(SLUG, [{"op": "fill", "id": "r.2.1",
                             "summary": "A commit lists the hashes of its parents and nothing about its children. The links therefore run from newer commits to older ones, and adding a commit never changes an existing one.",
                             "representations": {"example": {"format": "markdown", "body": "Run `git cat-file -p HEAD`:\n\n- the `parent` line names the commit before\n- no line names a commit after"}}},
                            {"op": "resolve", "request": request_id, "by": ["r.2.1", "r.2.1#example"]}])
            answered = page.locator(".atlas-request[data-state=answered]")
            expect(answered).to_have_count(1, timeout=POLL_MS)
            expect(page.locator("#atlas-children .atlas-card").first.locator(".atlas-new")).to_have_count(1)
            answered.locator("button", has_text="(example)").click()
            expect(page.locator("#atlas-title")).to_have_text("Parent links")
            press(page, "+")
            expect(page.locator(".atlas-rep li")).to_have_count(2)  # a Markdown body, rendered
            expect(page.locator(".atlas-rep code").first).to_have_text("git cat-file -p HEAD")
            assert view(page) == {"node": "r.2.1", "format": "example", "detail": "full"}, view(page)
            assert page.evaluate("window.__loadId") == load_id, "the tab reloaded"
            print("E ok: ready map -> wait printed the queued request with context -> patch answered it -> shown as answered")

            # --- F: formats
            go(page, "r")
            press(page, "3")  # diagram
            expect(page.locator(".atlas-kinds button[aria-pressed=true]")).to_have_text("diagram")
            expect(page.locator(".atlas-rep .hc-viz svg")).to_have_count(1, timeout=10000)
            for node in ["r.1", "r.2", "r.3", "r.4", "r", "r.1", "r.2", "r.3", "r.4", "r"]:
                go(page, node)
                expect(page.locator(".atlas-rep[data-kind=diagram] .hc-viz svg")).to_have_count(1, timeout=10000)
            go(page, "r.1.1")  # gist only: nothing to show in any format
            expect(page.locator(".atlas-note")).to_contain_text("Only the gist exists so far")
            go(page, "r.2.1")  # has no diagram: its own format shows, and the sticky one is offered
            expect(page.locator(".atlas-note")).to_contain_text("No diagram here yet")
            go(page, "r.3")
            press(page, "-")
            assert view(page) == {"node": "r.3", "format": "diagram", "detail": "summary"}, view(page)
            page.reload()
            expect(page.locator("#atlas-title")).to_have_text("References", timeout=5000)
            expect(page.locator(".atlas-dial button[aria-pressed=true]")).to_have_text("summary")
            press(page, "+")
            expect(page.locator(".atlas-rep[data-kind=diagram] .hc-viz svg")).to_have_count(1, timeout=10000)
            expect(page.locator("#atlas-compose-text")).to_have_value("half a thought")
            go(page, "r.1")
            press(page, "5")  # formal: KaTeX
            expect(page.locator(".atlas-rep .katex-display")).to_have_count(1, timeout=10000)
            expect(page.locator(".atlas-rep span.hc-viz .katex")).to_have_count(1)
            poll_ms = page.evaluate("""async () => {
                const t = performance.now();
                for (let i = 0; i < 20; i++) await (await fetch("map.json", {cache: "no-store"})).json();
                return (performance.now() - t) / 20 }""")
            assert poll_ms < 50, "one poll of map.json takes %.1f ms" % poll_ms
            print("F ok: diagrams stay drawn over ten moves; format and detail are sticky, in the hash, and survive a reload; KaTeX renders; a poll takes %.1f ms" % poll_ms)

            # --- G: a missing format, requested with one click
            go(page, "r.2")
            before = len(sb.entries(SLUG))
            press(page, "6")  # contrast, which r.2 lacks: it becomes the format to read, and nothing is sent
            expect(page.locator(".atlas-note")).to_contain_text("No contrast here yet")
            page.wait_for_timeout(800)
            assert len(sb.entries(SLUG)) == before, "a number key sent a request"
            assert not blocked and not outside(), (blocked, outside())  # the policy blocks nothing the viewer needs
            page.locator(".atlas-kinds button.atlas-requestable", has_text="contrast").click()
            wait_for(lambda: len(sb.entries(SLUG)) == before + 2, 5, "the re-represent request never reached the server")
            req, target = sb.entries(SLUG)[-2:]
            assert req["value"] == {"type": "rerepresent", "node": "r.2", "kind": "contrast"}, req
            assert (target["id"], target["value"]) == ("deeper", req["id"]), target
            expect(page.locator(".atlas-kinds button:disabled")).to_have_text("contrast …")
            print("G ok: a number key for a missing format sends nothing; its dashed chip sends the request, then its target")

            # --- H: drafts, a round, a comment
            page.select_option("#atlas-compose-type", "question")
            page.fill("#atlas-compose-text", "Why do links point backward?")
            page.click("#atlas-compose-add")
            page.select_option("#atlas-compose-type", "flag")
            page.fill("#atlas-compose-text", "The analogy lost me")
            page.click("#atlas-compose-add")
            page.fill("#atlas-compose-text", "unsent words")
            expect(page.locator(".atlas-request[data-state=draft]")).to_have_count(2)
            before = len(sb.entries(SLUG))
            page.reload()
            expect(page.locator(".atlas-request[data-state=draft]")).to_have_count(2, timeout=5000)
            expect(page.locator("#atlas-compose-text")).to_have_value("unsent words")
            assert len(sb.entries(SLUG)) == before, "a draft was sent before the round"
            page.select_option("#atlas-compose-type", "comment")
            page.fill("#atlas-compose-text", "remember to try this at work")
            page.click("#atlas-compose-add")
            page.click(".atlas-send")
            wait_for(lambda: len(sb.entries(SLUG)) == before + 5, 5, "the round never reached the server")
            note, q, f, rnd, target = sb.entries(SLUG)[-5:]
            assert note["id"].startswith("note-") and note["value"]["type"] == "comment", note
            assert [q["value"]["type"], f["value"]["type"]] == ["question", "flag"], (q, f)
            assert rnd["value"] == {"type": "round", "requests": [q["id"], f["id"]]}, rnd
            assert (target["id"], target["value"]) == ("deeper", rnd["id"]), target
            expect(page.locator(".atlas-request[data-state=draft]")).to_have_count(0)
            expect(page.locator(".atlas-request[data-state=note]")).to_contain_text("remember to try this at work")
            pending = sb.atlas("pending", SLUG)
            assert [r["type"] for r in pending["requests"]] == ["rerepresent", "question", "flag"], pending
            assert "remember to try this" not in json.dumps(pending), "a comment reached the agent"
            print("H ok: drafts and typed text survive a reload; a round is one target listing its requests; the comment stays private")

            # --- I: a failing diagram, and a script in a hand-edited map
            sb.apply(SLUG, [{"op": "setRep", "id": "r.4", "kind": "diagram",
                             "rep": {"format": "html", "body": "<pre data-viz=\"mermaid\">flowchart TD\n  A --> --> B</pre>"}}])
            go(page, "r.4")
            page.locator(".atlas-kinds button", has_text="diagram").click()
            expect(page.locator(".atlas-rep .hc-viz-error")).to_contain_text("mermaid in r.4#diagram", timeout=10000)
            expect(page.locator(".atlas-rep pre[data-viz=mermaid]")).to_be_visible()  # the source stays
            errors_file = map_dir / "errors.jsonl"
            wait_for(lambda: errors_file.exists() and "r.4#diagram" in errors_file.read_text(), 5, "the failed diagram was not reported")
            viz = [json.loads(l) for l in errors_file.read_text().splitlines()]
            assert [(e["kind"], e["source"]) for e in viz] == [("viz", "r.4#diagram")], viz

            atlas = json.loads((map_dir / "map.json").read_text())
            atlas["nodes"]["r.4"]["representations"]["analogy"]["body"] = (
                "<script>window.__ran = 1</script><img src=\"x\" onerror=\"window.__ran = 1\">"
                "<button data-deeper=\"hijack\">go</button><p id=\"kept\" style=\"color:var(--hc-good)\">kept</p>"
                "<p style=\"background:u\\72l(https://evil.example/escaped.png)\">styled</p>"
                "<a href=\"https://evil.example/phish\" style=\"position:fixed;inset:0;z-index:99;background:var(--hc-bg)\">cover</a>")
            atlas["nodes"]["r.4"]["changed"] = atlas["version"] = atlas["version"] + 1
            (map_dir / "map.json").write_text(json.dumps(atlas))  # by hand: `apply` would refuse this body
            (map_dir / "version.json").write_text(json.dumps({"version": atlas["version"]}))
            page.wait_for_timeout(1500)
            page.locator(".atlas-kinds button", has_text="analogy").click()
            expect(page.locator(".atlas-rep #kept")).to_have_text("kept")
            page.wait_for_timeout(300)
            assert page.evaluate("window.__ran") is None, "a script from a body ran"
            assert page.locator(".atlas-rep [data-deeper], .atlas-rep script, .atlas-rep button").count() == 0
            wait_for(lambda: "https://evil.example/escaped.png" in blocked, 3, "the external image was not blocked")
            assert not outside(), "requests left for another host: %s" % outside()
            finish = page.locator("#atlas-head button", has_text="Finish").bounding_box()
            on_top = page.evaluate("([x, y]) => document.elementFromPoint(x, y).textContent",
                                   [finish["x"] + finish["width"] / 2, finish["y"] + finish["height"] / 2])
            assert on_top == "Finish", "a fixed-position body covers the viewer: %r is on top" % on_top
            print("I ok: a failed diagram keeps its source, shows a notice and is reported as viz; a body runs no script, loads nothing from another host, and stays in its box")

            # --- J: overview, reading order, links, back
            go(page, "r")
            press(page, "o")
            expect(page.locator("#atlas-overview")).to_be_visible()
            expect(page.locator(".atlas-overview-node")).to_have_count(85)
            page.locator(".atlas-overview-node", has=page.locator("strong", has_text="Reflog")).click()
            expect(page.locator("#atlas-overview")).to_be_hidden()
            expect(page.locator("#atlas-title")).to_have_text("Reflog")
            go(page, "r")
            seen = ["r"]
            for _ in range(84):
                press(page, "n")
                seen.append(view(page)["node"])
            assert len(set(seen)) == 85 and seen[1:4] == ["r.1", "r.1.1", "r.1.1.1"], seen[:6]
            press(page, "n")
            assert view(page)["node"] == seen[-1], "next moved past the last node"
            go(page, "r.4")
            page.locator(".atlas-links button").click()
            expect(page.locator("#atlas-title")).to_have_text("Unreachable commits")
            press(page, "Backspace")
            expect(page.locator("#atlas-title")).to_have_text("Changing history")
            print("J ok: overview focuses a node; n visits all 85 once; a link jump and back")

            # --- K: with no agent, a request stays sent
            page.click(".atlas-expand")
            mine = page.locator(".atlas-request.atlas-request-here[data-state=sent]", has_text="Go deeper")
            expect(mine).to_have_count(1)
            expect(page.locator(".atlas-expand")).to_be_disabled()
            expect(page.locator(".atlas-expand")).to_have_text("Asked to go deeper …")
            sent_expand = lambda: [e for e in sb.entries(SLUG) if e["value"] == {"type": "expand", "node": "r.4"}]
            wait_for(lambda: len(sent_expand()) == 1 and sb.entries(SLUG)[-1]["value"] == sent_expand()[0]["id"], 5,
                     "the first go deeper never reached the server")
            before = len(sb.entries(SLUG))
            page.locator(".atlas-expand").click(force=True)
            page.wait_for_timeout(2500)
            expect(mine).to_have_count(1)
            assert len(sb.entries(SLUG)) == before, "go deeper was sent twice"
            print("K ok: with nothing waiting, a request shows as sent and stays unresolved; go deeper can't be sent again meanwhile")

            # --- L: request list layout, and a second tab
            for row in page.locator(".atlas-request[data-state=answered]").all():
                label = row.locator(".atlas-request-state").bounding_box()
                text = row.locator(":scope > span").nth(1).bounding_box()
                assert label["x"] + label["width"] < text["x"], "a request's label runs into its text"
            other = profile.new_page()  # same browser profile, so the same storage
            other.goto(url + "#node=r.4")
            expect(other.locator("#atlas-title")).to_have_text("Changing history", timeout=5000)
            page.select_option("#atlas-compose-type", "question")
            page.fill("#atlas-compose-text", "a" * 400)  # one long word
            page.click("#atlas-compose-add")
            assert page.evaluate("document.documentElement.scrollWidth <= document.documentElement.clientWidth + 1"), \
                "a long request widens the page"
            expect(other.locator(".atlas-request[data-state=draft]")).to_have_count(1)  # no reload in the other tab
            page.click(".atlas-send")
            expect(other.locator(".atlas-request[data-state=draft]")).to_have_count(0)
            other.close()
            print("L ok: labels clear their text; a long request wraps; a second tab follows drafts without a reload")

            # --- M: Finish
            wait = sb.atlas_start("wait", SLUG, "--idle", "120")
            page.wait_for_timeout(800)
            assert wait.poll() is not None, "a wait started with open requests must exit at once"
            assert json.loads(wait.communicate()[0])["status"] == "requests"
            sb.apply(SLUG, [{"op": "resolve", "request": r["id"], "by": [], "note": "not served in this test"}
                            for r in sb.atlas("pending", SLUG)["requests"]])
            wait = sb.atlas_start("wait", SLUG, "--idle", "120")
            page.wait_for_timeout(1200)
            assert wait.poll() is None, "with every request resolved, the wait must block"
            page.locator("#atlas-head button", has_text="Finish").click()
            out, _ = wait.communicate(timeout=10)
            assert json.loads(out)["status"] == "end", out
            expect(page.locator(".atlas-finished")).to_be_visible()
            assert sb.atlas("pending", SLUG)["status"] == "idle", "Finish was reported twice"
            assert rev() == 1, "the page changed revision during the session"
            assert page.evaluate("window.__loadId") is None  # reloaded only by the test itself, in F and H
            assert not page_errors, page_errors
            browser.close()

        checked = sb.html_channel("check", "atlas-%s/atlas" % SLUG)
        assert checked["rev"] == 1, checked
        if checked["chrome"]:  # without Chrome, check lists what readers' loads reported, the failed diagram of I included
            assert checked["errors"] == [], checked
        print("M ok: Finish ended the wait once; the page is at revision 1 and html-channel's check reports no errors")
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
