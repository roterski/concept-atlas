# Spike

## Question

When a viewer page sends a node request (`htmlChannel.record("deeper", …)`) or Done while no `ask_human` call is waiting, does html-channel 0.3.0's `--channel` path wake an idle Claude Code session, and does the event tell the agent which requests are new when the page's revision never changes?

## Prediction

Written before anything ran.

Server half (`html-channel mcp --channel`, driven over stdio):

- P1. `initialize` declares `experimental["claude/channel"]` and returns instructions.
- P2. A Deeper entry on a page of a session this process set up, with no `ask_human` waiting, produces one `notifications/claude/channel` within 2.5 s.
- P3. A second target at the same revision produces a second notification whose text names both targets, the served one included: the event doesn't say which is new.
- P4. Requesting an already-requested target again produces a notification too.
- P5. After Done at the same revision, a later Deeper request produces a notification that says "clicked Done", so the request is masked.
- P6. A Deeper request made while `ask_human` waits is returned by that call and produces no notification.
- P7. An ordinary answer (an annotation id) produces no notification.
- P8. A request on a session this process never set up produces no notification.

Client half (Claude Code 2.1.322):

- P9. A session started with `--dangerously-load-development-channels server:html-channel`, idle after its first turn, starts a new turn within 30 s of the Deeper request and calls `get_decisions`.

Falsified if: any of P1–P8 shows a different count, timing or text; for P9, the flag is refused, or no assistant turn follows the request within 30 s.

## Method

Versions: html-channel 0.3.0, Claude Code 2.1.322, babashka via `bbin`, macOS.
All state went to a git-ignored scratch dir `S=ai/spike/3-channel-wake` (deleted afterwards), on port 8799, with `HTML_CHANNEL_HOME=$S/home` so the user's registry was untouched.

**Server half (P1–P8):** a Python script spoke MCP to the server over stdio and posted entries the way page JS does.

```python
p = Popen(["html-channel", "mcp", "--channel", "--root", S+"/root", "--max-wait", "6"],
          env={..., "HTML_CHANNEL_HOME": S+"/home", "HTML_CHANNEL_PORT": "8799"})  # CLAUDE_CODE_SESSION_ID removed
send("initialize", {...}); call("channel_setup", {"session": "atlas-demo"})
# write <dir>/atlas.html (stub with /_kit/boot.js), then for each step:
POST <url_base>_decisions  {"page":"atlas","id":"deeper","value":"expand:a"}   # what htmlChannel.record sends
sleep 3; count stdout messages with method == "notifications/claude/channel"
```

Steps, in order: deeper `expand:a`; deeper `expand:b`; deeper `expand:a` again; answer `ann-1` (an object); `ask_human`; `ask_human` then deeper `expand:c` 1 s later; `status=done`; deeper `expand:d`; `status=null`; deeper `expand:e`; deeper on session `other-session` (dir under the same root, never set up); `get_decisions`.

**Client half (P9):** `$S/mcp.json` ran the same server command (`mcp --channel --root $S/root`, same env).

1. Headless: `claude -p --input-format stream-json --output-format stream-json --verbose --model haiku --mcp-config $S/mcp.json --strict-mcp-config --dangerously-load-development-channels server:html-channel`. First message: "Call channel_setup with session wake-with, reply ready, do not call ask_human". After the `result` event, stdin stayed open, a Deeper entry was posted, and stdout was watched for 40 s.
2. Interactive: the same flags without `-p`, run under a pty (Python `pty.fork`, 140×50). Accept the folder-trust dialog, accept the development-channels warning, send the same first message (session `wake-pty`), wait 30 s, post the Deeper entry, capture the screen for 45 s.

## Observed

**P1, confirmed.** `capabilities = {"tools": {}, "experimental": {"claude/channel": {}}}`, plus the `channel-instructions` text.

**P2, confirmed.** One notification 0.91 s after the request:
`meta = {"page":"atlas","session":"atlas-demo","rev":"1","status":"deeper"}`.

**Surprise: the notification's `content` names no page or session.** Every event read, verbatim:
`"…on html-channel page atlas (rev 1). Call get_decisions with page \n                          page  and session  session ."`
The page and session values are missing, and the source's line break and indentation are inside the string.
`meta` carries both correctly.
The cause is in `mcp.clj:68-71`, probably quoting in the `str` call (not investigated).

**P3, confirmed.** After `expand:b`, one notification naming `expand:a, expand:b`.

**P4, confirmed.** Repeating `expand:a` produced a third notification, again naming `expand:a, expand:b`.
Nothing in the event says which target is new.

**P7, confirmed.** An ordinary answer produced no notification.

**P6, confirmed, with a detail.**
- `ask_human` right after the unattended events returned `deeper: ["expand:a","expand:b"]` in 0.05 s: the requests the channel had already announced were returned a second time.
- `ask_human` waiting, then `expand:c`: it returned `["expand:c"]` 0.06 s after the request, and no notification was sent.

**P5, confirmed.**
- Done: one notification, "clicked Done", `status: done`.
- `expand:d` after Done: one notification saying "clicked Done" again; `expand:d` appears nowhere in it.
- `status=null`: no notification.
- `expand:e`: one notification naming `expand:a … expand:e`, every target at the revision.

**P8, confirmed.** No notification for a session this process never set up.

`get_decisions` at the end: `{"rev":1,"done":false,"deeper":["expand:a","expand:b","expand:c","expand:d","expand:e"]}`.

**P9, headless: no wake.** The flag was accepted. In `-p` stream-json mode, no stdout event of any kind followed the request within 40 s. The entry was stored in `decisions.jsonl`. Whether the client received the notification is unknown.

**P9, interactive: woke.**
- Startup showed a consent screen, "WARNING: Loading development channels … Channels: server:html-channel", which needs a keypress.
- The posted request appeared in the transcript as `← html-channel: The reader asked to go deeper on expand:attn.qkv on html-ch…`, and a turn started.
- The turn took 17 s and ended in minute 00:29 for a request at 00:29:42, so it started within about 1 s of the request. This is derived from the screen (`Cooked for 17s · done 12:29 AM`); no transcript file was written for this session.
- The agent called an html-channel tool, rewrote `atlas.html` with the target expanded, and reported a passing check. The tool names are not visible in the capture, so `get_decisions` specifically is unconfirmed.
- The page rewrite followed the server's instructions ("revise the page so the requested targets are expanded"), which create a new revision. Tool permissions came from the user's settings (the screen said "Allowed by auto mode"), not only `--allowedTools`.

## Verdict

**Answered.**
The `--channel` path does wake an idle interactive Claude Code 2.1.322 session, within about 1 s.
It did not wake a headless `-p` stream-json session within 40 s.
At a fixed revision the event does not say which requests are new: it lists every target at the revision, and after Done it hides new requests entirely.

Prediction: P1–P8 confirmed.
P9 confirmed for interactive sessions, refuted for headless ones; the "calls `get_decisions`" part is unconfirmed.
Not predicted: the event text is broken (no page or session), and the server's instructions steer the woken agent to rewrite the page.

Implication for a fixed viewer, inferred and not tested: the agent must track which requests it has served itself, and the page must clear `status` after Done, or the channel will keep re-announcing old work and hide new requests.

## Not shown

- Whether a headless session receives the notification and only never acts on it, or never receives it; and whether `--channels` (non-development) behaves differently.
- Behaviour when the session is mid-turn, not idle, when the event arrives.
- Several events in quick succession: one wake each, or merged.
- Reliability over many wakes and longer idle periods (one interactive trial).
- Other clients (desktop, ECA), and a real page with a reader clicking, instead of direct POSTs.
- Side effects outside the repo: Claude Code recorded folder trust and two headless transcripts for `$S/proj` under `~/.claude`.
