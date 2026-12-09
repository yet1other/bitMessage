#!/usr/bin/env python3
"""Device-test reports (docs/architecture/14-device-results.md).

    report.py <pulled dir> <tag> <count> <sender a|i>
        Counts and times of one burst from the two pulled databases (dt.sh pull).
    report.py phases <stats file|-> [--from mark|linkdown] [--json]
        Recovery phases from one phone's stats (Android: `dt.sh stats a`, iOS: diagnostics.txt). One clock only.
    report.py delivered <app.db> <tag> <count>
        Exit 0 when every burst text of <tag> sent from this database is DELIVERED (dt.sh delivered / await).
    report.py logs <logcat file> [--json]
        Counts of the Pixel log lines a run is judged by (forced D6, write give-ups, connection priority) and the
        forced-D6 verdict.
    report.py stats-join <id>
        Reads logcat on stdin, joins the chunks `stats[<id>:<k>/<n>] <part>` of one stats request (DebugTools) and
        prints `stats <text>`. Exit 1 while the set is incomplete.

Burst counts:
delivered  = sender rows of the burst with status DELIVERED
duplicated = receiver rows whose text appears more than once (a message shown twice)
lost       = burst texts with no receiver row
Times use the sender's clock only (sent_at and delivered_at are both written by the sender).

Phases: offsets in ms from the start (the last Mark, or the first LinkDown after it with --from linkdown).
Link = first LinkUp, Session = first SessionUp, Resend = first Resend; handshakes = SessionUps after the start
(more than 1, with a SessionDown after the recovery LinkReady, is the duplicate-link close fixed in M3). The recovery link is the first link
whose LinkReady step comes after the start; its steps (`<atMs>:<Phase>/<Central|Peripheral>/L<id>`) give
discovery (LinkDown -> AdvertisementSeen), connect (ConnectStarted -> GattReady) and hello (GattReady ->
LinkReady). An AdvertisementSeen EARLIER than the LinkDown (the peer was already seen, e.g. at a new private
address, before this phone noticed the drop) counts as discovery 0.

Links with a step at or after the drop (or the start), by their steps. ADR-031: a reopen is a link with GattReady at
the neighbor's new HELLO and no ConnectStarted of its own.
connects       = links with a ConnectStarted (connect attempts as central)
helloTimeouts  = of those, GattReady but no LinkReady (connected, the hello never finished)
reopenTimeouts = GattReady with no ConnectStarted and no LinkReady: a reopen that timed out (B1's 5 s), or on a
                 peripheral a fresh session whose hello timed out (the timeline cannot tell those apart). Never
                 counted as a connect attempt. The newest link may still be in Hello when the stats were taken.
"""
import json
import re
import sqlite3
import sys

LINK_STEPS = ("AdvertisementSeen", "ConnectStarted", "GattReady", "LinkReady")
TOKEN = re.compile(r"^(\d+):([A-Za-z]+)(?:/(Central|Peripheral)/L(\d+))?$")
CHUNK = re.compile(r"stats\[([A-Za-z0-9_-]+):(\d+)/(\d+)\] (.*)$")


# ---- burst counts -------------------------------------------------------------------------------------------

def rows(path, tag):
    db = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    q = "SELECT body, status, sender IS NULL, sent_at, delivered_at, received_at FROM message WHERE body LIKE ?"
    return db.execute(q, (f"{tag} %",)).fetchall()


def burst(out, tag, count, sender):
    receiver = "i" if sender == "a" else "a"
    sent = [r for r in rows(f"{out}/{sender}/app.db", tag) if r[2] == 1]
    got = [r for r in rows(f"{out}/{receiver}/app.db", tag) if r[2] == 0]
    texts = {f"{tag} {i}/{count}" for i in range(1, count + 1)}
    bodies = [r[0] for r in got]
    delivered = [r for r in sent if r[1] == "DELIVERED"]
    duplicated = sum(1 for b in set(bodies) if bodies.count(b) > 1)
    lost = len(texts - set(bodies))
    print(f"{tag}: sent {len(sent)}/{count}, delivered {len(delivered)}, duplicated {duplicated}, lost {lost}, "
          f"statuses {sorted({r[1] for r in sent})}")
    if delivered:
        first = min(r[3] for r in sent)
        last = max(r[4] for r in delivered)
        lat = sorted(r[4] - r[3] for r in delivered)
        p = lambda q: lat[min(len(lat) - 1, int(q * len(lat)))]
        print(f"  burst {len(delivered)} delivered in {(last - first) / 1000:.1f} s "
              f"({len(delivered) / max(0.001, (last - first) / 1000):.1f} msg/s); "
              f"send→ack latency p50 {p(0.5)} ms, p95 {p(0.95)} ms, max {lat[-1]} ms")


def delivered(db, tag, count):
    """True when all `count` texts of the burst were sent from this database and are DELIVERED."""
    sent = {r[0]: r[1] for r in rows(db, tag) if r[2] == 1}
    texts = {f"{tag} {i}/{count}" for i in range(1, count + 1)}
    done = sum(1 for t in texts if sent.get(t) == "DELIVERED")
    print(f"{tag}: {done}/{count} delivered")
    return done == count


# ---- stats chunks -------------------------------------------------------------------------------------------

def stats_join(lines, want):
    """The text of the stats request `want`, or None while a chunk is missing. Chunks may repeat or interleave."""
    parts, total = {}, None
    for line in lines:
        m = CHUNK.search(line.rstrip("\r\n"))
        if not m or m.group(1) != want:
            continue
        k, n = int(m.group(2)), int(m.group(3))
        total = n
        parts[k] = m.group(4)
    if total is None or any(k not in parts for k in range(1, total + 1)):
        return None
    return "".join(parts[k] for k in range(1, total + 1))


# ---- timeline phases ----------------------------------------------------------------------------------------

def timeline(text):
    """[(atMs, phase, role, link)] in the order written (time order). Unknown tokens are skipped."""
    m = re.search(r"timeline=\[([^\]]*)\]", text)
    if not m:
        raise SystemExit("no timeline=[...] in the stats")
    out = []
    for tok in m.group(1).split(","):
        t = TOKEN.match(tok.strip())
        if t:
            out.append((int(t.group(1)), t.group(2), t.group(3), int(t.group(4)) if t.group(4) else None))
    return out


def phases(entries, start="auto"):
    first = lambda pred: next((e for e in entries if pred(e)), None)
    marks = [e for e in entries if e[1] == "Mark"]
    mark = marks[-1] if marks else None
    after_mark = lambda e: mark is None or e[0] >= mark[0]
    down = first(lambda e: e[1] == "LinkDown" and after_mark(e))
    if start == "mark" or (start == "auto" and mark):
        if not mark:
            raise SystemExit("no Mark in the timeline")
        t0, origin = mark[0], "Mark"
    else:
        if not down:
            raise SystemExit("no LinkDown in the timeline")
        t0, origin = down[0], "LinkDown"
    at = lambda e: None if e is None else e[0] - t0
    since = lambda name: first(lambda e: e[1] == name and e[0] >= t0)
    r = {"from": origin, "t0": t0, "LinkDown": at(down), "Link": at(since("LinkUp")),
         "Session": at(since("SessionUp")), "Resend": at(since("Resend")),
         "handshakes": sum(1 for e in entries if e[1] == "SessionUp" and e[0] >= t0)}

    # The recovery link: the first LinkReady after the drop (or the start), and its steps wherever they sit.
    ref = down[0] if down else t0
    ready = first(lambda e: e[1] == "LinkReady" and e[3] is not None and e[0] >= ref)
    if ready:
        steps = {e[1]: e for e in entries if e[3] == ready[3] and e[1] in LINK_STEPS}
        r["link"] = f"L{ready[3]}"
        r["role"] = ready[2]
        for s in LINK_STEPS:
            r[s] = at(steps.get(s))
        adv, conn, gatt = steps.get("AdvertisementSeen"), steps.get("ConnectStarted"), steps.get("GattReady")
        # Discovery is measured from the drop this phone saw; a sighting before it means no wait at all.
        r["discovery"] = None if adv is None else max(0, adv[0] - ref)
        r["seenBeforeDown"] = adv is not None and down is not None and adv[0] < down[0]
        r["connect"] = None if conn is None or gatt is None else gatt[0] - conn[0]
        r["hello"] = None if gatt is None else ready[0] - gatt[0]
        # Known M2 issue (fixed in M3): the losing duplicate link closed while the winner is only GattReady
        # ends the new session right after LinkReady and costs a second handshake.
        r["sessionDownAfterReady"] = sum(1 for e in entries if e[1] == "SessionDown" and e[0] >= ready[0])
    r.update(link_outcomes(entries, ref))
    return r


def link_outcomes(entries, since):
    """Connect attempts and timed-out hellos and reopens among the links with a step at or after `since`."""
    steps = {}
    for e in entries:
        if e[3] is not None and e[1] in LINK_STEPS:
            steps.setdefault(e[3], {})[e[1]] = e[0]
    recent = [v for v in steps.values() if max(v.values()) >= since]
    connects = [v for v in recent if "ConnectStarted" in v]
    return {
        "connects": len(connects),
        "helloTimeouts": sum(1 for v in connects if "GattReady" in v and "LinkReady" not in v),
        "reopenTimeouts": sum(1 for v in recent if "GattReady" in v and "ConnectStarted" not in v and "LinkReady" not in v),
    }


# ---- Pixel log lines ----------------------------------------------------------------------------------------

STUCK_ARMED = "debug: stuck reopen on"            # LinkManager, and DebugTools' "(deep link)" line
STUCK_FORCED = "debug: stuck reopen forced"
STUCK_IDLE = "armed, but no mesh frame came first"
LOG_LINES = (
    ("writeFailedHangUp", "write failed, hanging up"),
    ("writeNotReady", "write not ready after"),
    ("notifyThrew", "notify threw, hung up"),
)
# The give-up of a busy notification: "notify busy for <budget> ms, hung up" (10500 since PR #3's review). Matched
# by any number, and the numbers seen are reported, so a changed budget shows instead of counting 0.
NOTIFY_BUSY = re.compile(r"notify busy for (\d+) ms")
# BleRadio, every connection priority request (0b59207). `peer=` is optional: it is being removed (no device
# identifiers in logs), and its value is never kept. call=ok only means Blue Falcon's call returned: 3.8.1 drops
# Android's answer, so it says neither that Android took the request nor that the connection interval changed.
PRIORITY = re.compile(r"priority request (HIGH|BALANCED|LOW)(?: peer=\S+)? call=(ok|threw)(?: error=(\S+))?")


def log_counts(lines):
    c = {k: 0 for k, _ in LOG_LINES}
    c.update(stuckForced=0, stuckIdleBeforeForced=0, stuckIdleAfterForced=0, notifyBusy={}, priorityRequests={},
             priorityErrors={})
    forced_since_armed = False
    for line in lines:
        for k, needle in LOG_LINES:
            if needle in line:
                c[k] += 1
        if STUCK_ARMED in line:
            forced_since_armed = False
        elif STUCK_FORCED in line:
            c["stuckForced"] += 1
            forced_since_armed = True
        elif STUCK_IDLE in line:
            # After a forced loss the neighbor's fresh connection sends its normal LINK_HELLO before any mesh frame,
            # which logs this line too while the toggle is still on: that is the recovery, not an idle arming
            # (review R6, finding 1). Only an idle line before the first forced one of an arming voids the run.
            c["stuckIdleAfterForced" if forced_since_armed else "stuckIdleBeforeForced"] += 1
        m = NOTIFY_BUSY.search(line)
        if m:
            c["notifyBusy"][m.group(1)] = c["notifyBusy"].get(m.group(1), 0) + 1
        m = PRIORITY.search(line)
        if m:
            key = f"{m.group(1)} call={m.group(2)}"
            c["priorityRequests"][key] = c["priorityRequests"].get(key, 0) + 1
            if m.group(3):
                c["priorityErrors"][m.group(3)] = c["priorityErrors"].get(m.group(3), 0) + 1
    # ADR-031 item 1: a forced D6 run counts only when a HELLO was really lost and none passed an idle arming first.
    c["forcedD6Counts"] = c["stuckForced"] > 0 and c["stuckIdleBeforeForced"] == 0
    return c


def fmt_logs(c):
    counts = lambda d: ", ".join(f"{k} {v}" for k, v in sorted(d.items())) or "none"
    if c["stuckForced"] == 0 and c["stuckIdleBeforeForced"] == 0:
        verdict = "not armed, or no HELLO reached it (not a forced D6 run)"
    elif c["forcedD6Counts"]:
        verdict = "COUNTS (a HELLO was lost, none passed an idle arming before it)"
    else:
        verdict = "DOES NOT COUNT (" + ("a HELLO passed an idle arming before any loss" if c["stuckIdleBeforeForced"]
                                        else "no HELLO lost") + ")"
    busy = ", ".join(f"{ms} ms: {n}" for ms, n in sorted(c["notifyBusy"].items())) or "0"
    return "\n".join([
        f"stuck reopen forced: {c['stuckForced']}; armed, but no mesh frame came first: "
        f"{c['stuckIdleBeforeForced']} before the first loss, {c['stuckIdleAfterForced']} after; forced D6: {verdict}",
        f"write failed, hanging up: {c['writeFailedHangUp']}; write not ready after: {c['writeNotReady']}; "
        f"notify busy for: {busy}; notify threw, hung up: {c['notifyThrew']}",
        f"priority requests: {counts(c['priorityRequests'])}; errors: {counts(c['priorityErrors'])} "
        "(call=ok: Blue Falcon's call returned, not that Android applied it)",
    ])


def fmt(r):
    ms = lambda v: "n/a" if v is None else f"{v / 1000:+.1f} s"
    dur = lambda v: "n/a" if v is None else f"{v / 1000:.1f} s"
    out = [f"from {r['from']} (t0 {r['t0']} ms): LinkDown {ms(r['LinkDown'])}, Link {ms(r['Link'])}, "
           f"Session {ms(r['Session'])}, Resend {ms(r['Resend'])}"]
    if "link" in r:
        steps = ", ".join(f"{s} {ms(r[s])}" for s in LINK_STEPS)
        note = " (seen before LinkDown: 0)" if r["seenBeforeDown"] else ""
        out.append(f"  link {r['link']} ({r['role']}): {steps}")
        out.append(f"  discovery {dur(r['discovery'])}{note}, connect {dur(r['connect'])}, hello {dur(r['hello'])}")
        out.append(f"  handshakes {r['handshakes']}, SessionDown after LinkReady {r['sessionDownAfterReady']}")
    else:
        out.append("  no link steps after the start (build without link steps, or the timeline was cut)")
    out.append(f"  links since the drop: connects {r['connects']}, hello timeouts {r['helloTimeouts']}, "
               f"reopen timeouts {r['reopenTimeouts']}")
    return "\n".join(out)


def read(path):
    return sys.stdin.read() if path == "-" else open(path, encoding="utf-8").read()


def main(argv):
    if argv and argv[0] == "phases":
        args = argv[1:]
        start = "auto"
        if "--from" in args:
            start = args[args.index("--from") + 1].lower()
        r = phases(timeline(read(args[0])), start)
        print(json.dumps(r) if "--json" in args else fmt(r))
    elif argv and argv[0] == "delivered":
        sys.exit(0 if delivered(argv[1], argv[2], int(argv[3])) else 1)
    elif argv and argv[0] == "logs":
        with open(argv[1], encoding="utf-8", errors="replace") as f:
            c = log_counts(f)
        print(json.dumps(c) if "--json" in argv else fmt_logs(c))
    elif argv and argv[0] == "stats-join":
        text = stats_join(sys.stdin, argv[1])
        if text is None:
            sys.exit(1)
        print(f"stats {text}")
    elif len(argv) == 4:
        burst(argv[0], argv[1], int(argv[2]), argv[3])
    else:
        print(__doc__)
        sys.exit(2)


if __name__ == "__main__":
    main(sys.argv[1:])
