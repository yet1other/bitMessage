#!/usr/bin/env python3
"""Self-check of the device-test scripts without phones: `python3 scripts/device-test/selfcheck.py`.

1. `dt.sh stats a` against a fake adb whose logcat holds a ~10 KB stats text in DebugTools chunks
   (`stats[<id>:<k>/<n>] <part>`, 1000 chars each, as `statsLogLines`), interleaved with noise, an older request
   and an incomplete one: the output must be `stats <text>` of this request, whole.
2. `report.py phases` on that text: the recovery link's AdvertisementSeen comes EARLIER than the LinkDown
   (the address rotated), so discovery is 0; and a second timeline where it comes later.
3. `report.py delivered` on a synthetic database.
4. `wait-for.sh` holds and times out.
Exit 0 when every check passes.
"""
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
