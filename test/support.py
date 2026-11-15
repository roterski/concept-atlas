"""Shared helpers for the schema and browser tests.

Every test gets an isolated html-channel registry (HTML_CHANNEL_HOME) and port,
and the Claude Code session variables of the calling shell are removed, so
tests never touch a real server or a real project.
"""
import json, os, pathlib, shutil, socket, subprocess, sys, tempfile, time, urllib.request

REPO = pathlib.Path(__file__).resolve().parent.parent
EXAMPLE = REPO / "examples/git-history"
POLL_MS = 3000  # the viewer polls map.json every second


def fail(msg):
    raise AssertionError(msg)


def run(main):
    try:
        main()
    except AssertionError as e:
        print("FAIL:", e, file=sys.stderr)
        sys.exit(1)
    print(pathlib.Path(sys.argv[0]).name + ": all scenarios passed")


class Sandbox:
    """A temp project with its own html-channel registry, port and server."""

    def __init__(self, port):
        self.port = port
        self.dir = pathlib.Path(tempfile.mkdtemp(prefix="concept-atlas-e2e-"))
        self.root = self.dir / "proj/ai/html-channel"
        self.root.mkdir(parents=True)
        self.procs = []
        with socket.socket() as s:
            if s.connect_ex(("127.0.0.1", port)) == 0:
                fail("port %d is already in use" % port)

    def env(self):
        env = {k: v for k, v in os.environ.items()
               if not k.startswith("CLAUDE") and not k.startswith("HTML_CHANNEL")}
        env.update(HTML_CHANNEL_HOME=str(self.dir / "state"), HTML_CHANNEL_PORT=str(self.port))
        return env

    def atlas_start(self, *args):
        """Starts `concept-atlas <args>` and returns the process."""
        p = subprocess.Popen(["bb", "-m", "concept-atlas.cli", *args, "--root", str(self.root)], cwd=REPO,
                             env=self.env(), stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
        self.procs.append(p)
        return p

    def atlas(self, *args, ok=True):
        """Runs `concept-atlas <args>` to the end; returns its JSON output."""
        p = self.atlas_start(*args)
        out, err = p.communicate(timeout=60)
        if ok and p.returncode != 0:
            fail("concept-atlas %s exited %d: %s %s" % (" ".join(args), p.returncode, out, err))
        return json.loads(out) if out.strip().startswith(("{", "[")) else out

    def apply(self, slug, ops, name="patch.json"):
        f = self.dir / name
        f.write_text(json.dumps(ops))
        return self.atlas("apply", slug, str(f))

    def serve(self):
        p = subprocess.Popen(["html-channel", "serve", "--root", str(self.root)], env=self.env(),
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        self.procs.append(p)
        wait_for(lambda: get("http://127.0.0.1:%d/_health" % self.port)[0] == 200, 15, "html-channel serve did not come up")
        return p

    def html_channel(self, *args):
        out = subprocess.run(["html-channel", *args, "--root", str(self.root)], env=self.env(),
                             capture_output=True, text=True, timeout=120).stdout
        return json.loads(out)

    def entries(self, slug):
        f = self.root / ("atlas-" + slug) / "decisions.jsonl"
        return [json.loads(l) for l in f.read_text().splitlines()] if f.exists() else []

    def close(self):
        for p in self.procs:
            if p.poll() is None:
                p.terminate()
                p.wait()
        shutil.rmtree(self.dir, ignore_errors=True)


def wait_for(pred, timeout, msg):
    end = time.time() + timeout
    while time.time() < end:
        if pred():
            return
        time.sleep(0.05)
    fail(msg)


def get(url):
    try:
        with urllib.request.urlopen(url, timeout=2) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, ""
    except OSError:
        return None, ""


def example_patch(name):
    return json.loads((EXAMPLE / name).read_text())
