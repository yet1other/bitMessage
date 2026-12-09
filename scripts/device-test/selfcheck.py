#!/usr/bin/env python3
"""Self-check of the device-test scripts without phones: `python3 scripts/device-test/selfcheck.py`.

1. `dt.sh stats a` against a fake adb whose logcat holds a ~10 KB stats text in DebugTools chunks
   (`stats[<id>:<k>/<n>] <part>`, 1000 chars each, as `statsLogLines`), interleaved with noise, an older request
   and an incomplete one: the output must be `stats <text>` of this request, whole.
2. `report.py phases` on that text: the recovery link's AdvertisementSeen comes EARLIER than the LinkDown
   (the address rotated), so discovery is 0; and a second timeline where it comes later.
   Links after the drop: a GattReady with no LinkReady is a hello or reopen timeout, never a connect attempt.
3. `report.py logs`: the forced-D6 verdict, write give-ups and connection priority; `dt.sh stuck a on|off`.
4. `report.py delivered` on a synthetic database.
5. `wait-for.sh` holds and times out.
Exit 0 when every check passes.
"""
import json
import os
import sqlite3
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import report  # noqa: E402

CHUNK = 1000
failures = []


def check(name, ok, detail=""):
    print(f"{'PASS' if ok else 'FAIL'} {name}{': ' + detail if detail and not ok else ''}")
    if not ok:
        failures.append(name)


def chunks(id_, text):
    """The same lines as DebugTools.statsLogLines."""
    parts = [text[i:i + CHUNK] for i in range(0, len(text), CHUNK)] or [""]
    return [f"stats[{id_}:{k}/{len(parts)}] {p}" for k, p in enumerate(parts, 1)]


def stats_text(rotated):
    """AppGraph.diagnostics() shape: ~290 old link steps, then a Mark, the drop and the recovery, oldest first."""
    steps = ["AdvertisementSeen", "ConnectStarted", "GattReady", "LinkReady"]
    old = [f"{100000 + i * 600}:{steps[i % 4]}/{'Central' if i % 2 else 'Peripheral'}/L{i // 4}" for i in range(288)]
    t = 400000
    adv = t + 1200 if rotated else t + 2400
    tail = sorted([
        (t, "Mark"), (t + 1500, "LinkDown"), (t + 1500, "SessionDown"),
        (adv, "AdvertisementSeen/Central/L76"), (t + 2600, "ConnectStarted/Central/L76"),
        (t + 3100, "GattReady/Central/L76"), (t + 3300, "LinkReady/Central/L76"), (t + 3300, "LinkUp"),
        (t + 3600, "SessionUp"), (t + 3650, "Resend"),
    ], key=lambda e: e[0])
    timeline = ", ".join(old + [f"{a}:{p}" for a, p in tail])
    return ("mode=Running identity=Ready Diagnostics(mesh=MeshCounters(framesSent=1200, framesReceived=1180), "
            "sessions=SessionCounters(established=3), inbox=InboxCounters(acksResentOnLinkDrop=1), "
            f"linkUnexpectedEvents=0, deliveryUnexpectedEvents=0, openDeliveries=0, timeline=[{timeline}])")


def logcat_line(msg):
    return f"12-08 10:00:00.000  4242  4300 I DebugTools: {msg}"


def fake_adb(dir_, text):
    """An adb that records the stats id of `am start` and serves a logcat with that request's chunks."""
    state = os.path.join(dir_, "id")
    older = chunks("dt1", "mode=Running OLD " + "x" * 2500)
    incomplete = chunks("dt2", "y" * 3500)[:-1]
    with open(os.path.join(dir_, "text"), "w") as f:
        f.write(text)
    with open(os.path.join(dir_, "fixed"), "w") as f:
        f.write("\n".join(logcat_line(l) for l in older + incomplete) + "\n")
    script = f"""#!/usr/bin/env python3
import sys, re
sys.path.insert(0, {HERE!r})
args = sys.argv[1:]
if args[:2] == ["shell", "am"]:
    m = re.search(r"id=([A-Za-z0-9_-]+)", " ".join(args))
    open({state!r}, "w").write(m.group(1) if m else "-")
elif args[:2] == ["logcat", "-d"]:
    print(open({os.path.join(dir_, "fixed")!r}).read(), end="")
    import selfcheck
    id_ = open({state!r}).read()
    for i, line in enumerate(selfcheck.chunks(id_, open({os.path.join(dir_, "text")!r}).read())):
        print(selfcheck.logcat_line(line))
        if i % 3 == 0:
            print(selfcheck.logcat_line("burst committed: 100"))
"""
    path = os.path.join(dir_, "adb")
    with open(path, "w") as f:
        f.write(script)
    os.chmod(path, 0o755)
    return path


def main():
    text = stats_text(rotated=True)
    check("synthetic stats are about 10 KB", 9000 < len(text) < 12000, str(len(text)))
    check("one logcat line would be cut at 4 KB", len(f"stats {text}".encode()) > 4068)

    with tempfile.TemporaryDirectory() as d:
        adb = fake_adb(d, text)
        env = dict(os.environ, ADB=adb, STATS_TIMEOUT="5")
        r = subprocess.run([os.path.join(HERE, "dt.sh"), "stats", "a"], env=env, capture_output=True, text=True)
        check("dt.sh stats a exits 0", r.returncode == 0, r.stderr)
        out = r.stdout.strip()
        check("dt.sh stats a prints the whole text of its own request", out == f"stats {text}",
              f"got {len(out)} chars, head {out[:60]!r}")
        stats_file = os.path.join(d, "stats-a.txt")
        with open(stats_file, "w") as f:
            f.write(r.stdout)

        r = subprocess.run([sys.executable, os.path.join(HERE, "report.py"), "phases", stats_file],
                           capture_output=True, text=True)
        check("report.py phases runs on the joined text", r.returncode == 0, r.stderr)
        print("    " + r.stdout.strip().replace("\n", "\n    "))

    # Missing chunk: no output, exit 1 (dt.sh keeps waiting, then times out).
    lines = chunks("z", text)
    check("stats-join waits for a missing chunk", report.stats_join(lines[:2] + lines[3:], "z") is None)
    check("stats-join takes chunks in any order", report.stats_join(list(reversed(lines)), "z") == text)

    p = report.phases(report.timeline(text))
    check("rotated: start is the Mark", p["from"] == "Mark" and p["LinkDown"] == 1500, str(p))
    check("rotated: AdvertisementSeen before LinkDown", p["AdvertisementSeen"] == 1200 and p["seenBeforeDown"])
    check("rotated: discovery counts as 0", p["discovery"] == 0, str(p["discovery"]))
    check("rotated: link L76 and its steps", p["link"] == "L76" and p["ConnectStarted"] == 2600
          and p["GattReady"] == 3100 and p["LinkReady"] == 3300 and p["connect"] == 500 and p["hello"] == 200, str(p))
    check("rotated: Link, Session, Resend", (p["Link"], p["Session"], p["Resend"]) == (3300, 3600, 3650), str(p))
    check("rotated: one handshake, no SessionDown after LinkReady",
          p["handshakes"] == 1 and p["sessionDownAfterReady"] == 0, str(p))
    twice = text.replace("])", ", 403400:SessionDown, 408000:SessionUp])")
    t2 = report.phases(report.timeline(twice))
    check("second handshake after a SessionDown is counted", t2["handshakes"] == 2 and t2["sessionDownAfterReady"] == 1
          and t2["Session"] == 3600, str(t2))

    q = report.phases(report.timeline(stats_text(rotated=False)))
    check("not rotated: discovery from LinkDown", q["discovery"] == 900 and not q["seenBeforeDown"], str(q))
    q = report.phases(report.timeline(stats_text(rotated=False)), "linkdown")
    check("--from linkdown: offsets from the LinkDown", q["from"] == "LinkDown" and q["Link"] == 1800, str(q))

    old = report.phases(report.timeline("Diagnostics(timeline=[10:Mark, 20:LinkDown, 30:LinkUp, 40:SessionUp, 45:Resend])"))
    check("old format without link steps still parses", (old["Link"], old["Session"], old["Resend"]) == (20, 30, 35)
          and "link" not in old, str(old))

    # ADR-031: a GattReady with no LinkReady is a timed-out hello (with a ConnectStarted) or a timed-out reopen
    # (without one), never a connect attempt. L77: reopen timed out; L78: central hello timed out; L79: reopen up.
    outcomes = text.replace("])", ", 403400:Mark, 403500:LinkDown, 404000:GattReady/Peripheral/L77, "
                                  "409000:ConnectStarted/Central/L78, 409400:GattReady/Central/L78, "
                                  "415000:GattReady/Central/L79, 415200:LinkReady/Central/L79])")
    o = report.phases(report.timeline(outcomes))
    check("reopen timeout is not a connect attempt", (o["connects"], o["helloTimeouts"], o["reopenTimeouts"]) == (1, 1, 1)
          and o["link"] == "L79" and o["connect"] is None and o["hello"] == 200, str(o))
    check("the earlier recovery has no timeouts", (p["connects"], p["helloTimeouts"], p["reopenTimeouts"]) == (1, 0, 0), str(p))
    check("outcomes are printed without a recovery link",
          "reopen timeouts 1" in report.fmt(report.phases(report.timeline(
              "Diagnostics(timeline=[10:Mark, 20:LinkDown, 30:GattReady/Peripheral/L1])"))))


    # Pixel log lines: forced D6 verdict, write give-ups, connection priority.
    lm = lambda m: f"12-09 10:00:00.000  4242  4300 W LinkManager: {m}"
    br = lambda m, p="W": f"12-09 10:00:00.000  4242  4300 {p} BleRadio: {m}"
    on = lm("debug: stuck reopen on")
    f1 = lm("debug: stuck reopen forced, the neighbor's LINK_HELLO is ignored (1 since armed)")
    f2 = lm("debug: stuck reopen forced, the neighbor's LINK_HELLO is ignored (2 since armed)")
    idle_line = lm("debug: stuck reopen armed, but no mesh frame came first: this LINK_HELLO is taken, nothing forced")

    # Review R6 finding 1: the exact sequence of the fake forced-D6 test (recovered in 6.45 s) must count.
    fake = report.log_counts([on, f1, idle_line])
    check("logs: the fake test's forced D6 sequence counts", fake["forcedD6Counts"]
          and (fake["stuckForced"], fake["stuckIdleBeforeForced"], fake["stuckIdleAfterForced"]) == (1, 0, 1)
          and "COUNTS (" in report.fmt_logs(fake), report.fmt_logs(fake))
    # The radio engineer stops the idle line after a loss: the same run without it counts too.
    quiet = report.log_counts([on, f1, f2])
    check("logs: forced D6 without the later idle line counts", quiet["forcedD6Counts"] and quiet["stuckForced"] == 2,
          str(quiet))
    early = report.log_counts([on, idle_line, f1])
    check("logs: an idle arming before any forced loss voids the run", not early["forcedD6Counts"]
          and "DOES NOT COUNT (a HELLO passed an idle arming" in report.fmt_logs(early), report.fmt_logs(early))
    rearmed = report.log_counts([on, f1, lm("debug: stuck reopen off"), on, idle_line])
    check("logs: a new arming starts over (idle before its first loss voids)", not rearmed["forcedD6Counts"]
          and rearmed["stuckIdleBeforeForced"] == 1, str(rearmed))
    none = report.log_counts([on])
    check("logs: armed with nothing lost is not a forced run", not none["forcedD6Counts"]
          and "not a forced D6 run" in report.fmt_logs(none), report.fmt_logs(none))

    mac = "42:2C:2E:34:23:6A"
    lines = [br("write failed, hanging up: backpressured"), br("write not ready after 8000 ms, link given up"),
             br("notify busy for 10500 ms, hung up"), br("notify threw, hung up: IllegalStateException"),
             br(f"priority request HIGH peer={mac} call=ok", "I"), br("priority request HIGH call=ok", "I"),
             br("priority request BALANCED call=ok", "I"),
             br(f"priority request BALANCED peer={mac} call=threw error=IllegalStateException"),
             br("connection priority High refused: SecurityException")]  # the old line: no longer counted
    c = report.log_counts(lines)
    check("logs: give-ups", (c["writeFailedHangUp"], c["writeNotReady"], c["notifyThrew"]) == (1, 1, 1)
          and c["notifyBusy"] == {"10500": 1}, str(c))
    check("logs: priority by level and call, with and without peer",
          c["priorityRequests"] == {"HIGH call=ok": 2, "BALANCED call=ok": 1, "BALANCED call=threw": 1}
          and c["priorityErrors"] == {"IllegalStateException": 1}, str(c))
    text = report.fmt_logs(c) + json.dumps(c)
    check("logs: the peer address is never printed or kept", mac not in text and "peer" not in text, text)
    check("logs: call=ok is labelled as not applied", "not that Android applied it" in report.fmt_logs(c))

    with tempfile.TemporaryDirectory() as d:
        calls = os.path.join(d, "calls")
        adb = os.path.join(d, "adb")
        with open(adb, "w") as f:
            f.write(f'#!/bin/sh\necho "$@" >> {calls!r}\n')
        os.chmod(adb, 0o755)
        env = dict(os.environ, ADB=adb)
        r1 = subprocess.run([os.path.join(HERE, "dt.sh"), "stuck", "a", "on"], env=env, capture_output=True, text=True)
        r0 = subprocess.run([os.path.join(HERE, "dt.sh"), "stuck", "a", "off"], env=env, capture_output=True, text=True)
        rx = subprocess.run([os.path.join(HERE, "dt.sh"), "stuck", "a", "maybe"], env=env, capture_output=True, text=True)
        sent = open(calls).read() if os.path.exists(calls) else ""
        check("dt.sh stuck a on/off sends the deep links", r1.returncode == 0 and r0.returncode == 0
              and "'bitmessage://debug/stuck?on=1'" in sent and "'bitmessage://debug/stuck?on=0'" in sent, sent)
        check("dt.sh stuck refuses anything but on/off", rx.returncode == 2 and sent.count("stuck") == 2, sent)

    with tempfile.TemporaryDirectory() as d:
        db = os.path.join(d, "app.db")
        c = sqlite3.connect(db)
        c.execute("CREATE TABLE message (body TEXT, status TEXT, sender BLOB, sent_at INT, delivered_at INT, received_at INT)")
        c.executemany("INSERT INTO message VALUES (?, ?, NULL, 0, 1, NULL)",
                      [(f"T {i}/3", "DELIVERED" if i < 3 else "SENT") for i in range(1, 4)])
        c.commit()
        check("delivered: 2 of 3 is not done", not report.delivered(db, "T", 3))
        c.execute("UPDATE message SET status = 'DELIVERED'")
        c.commit()
        check("delivered: 3 of 3 is done", report.delivered(db, "T", 3))
        c.close()

    w = os.path.join(HERE, "wait-for.sh")
    r = subprocess.run([w, "-t", "5", "-i", "1", "--", "true"], capture_output=True, text=True)
    check("wait-for holds at once", r.returncode == 0)
    r = subprocess.run([w, "-t", "2", "-i", "1", "--", "false"], capture_output=True, text=True)
    check("wait-for times out with exit 1", r.returncode == 1 and "timeout" in r.stderr)

    print(f"{len(failures)} failed" if failures else "all checks passed")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
