#!/usr/bin/env python3
"""Ruslan's R7 watch rules for block D (V-RUN2), from one run directory of run.sh.

    r7watch.py <run dir> [--json]

Pixel only, and each figure from one clock:
  Timeline (stats-a.txt, the Pixel's monotonic clock, offsets from its last Mark = our hang-up for D and F):
    readyAfterHangUpMs  Mark -> the first LinkReady after it (the Pixel's next Ready)
    downs4to7s          LinkDowns 4.0-7.0 s after the Mark, other than the first LinkDown (a link killed ~5 s
                        after a hang-up: what R7 removes)
    shortLinks          links whose GattReady is followed within 100 ms by a LinkDown, with no LinkReady of their
                        own (review R7 finding 1: a write between our hang-up and the platform close)
  logcat-a.txt (the Pixel's wall clock):
    hangUps             our hang-ups: "disconnect (link state machine)" lines plus "drop" (the debug drop, run.sh D/F),
                        or the system's cancelConnection() lines of our GATT server if more (the radio's own
                        hang-ups: a stuck lane, a GATT server restart)
    notConfirmed        "hang-up not confirmed: <cause>" lines, by cause
    stalls              "write not ready after", "notify busy for", "notification lane stuck" (a stall next to a
                        not-confirmed line is a flag)
    shortGatt           GATT server connections (BluetoothGattServer onConnectionState) closed within 100 ms of
                        opening, per device; no address is kept or printed
"""
import json
import os
import re
import sys
from datetime import datetime

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import report  # noqa: E402

TS = re.compile(r"^(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})")
CONN = re.compile(r"onConnectionState\(\)")
CONNECTED = re.compile(r"connected=(true|false)")
DEVICE = re.compile(r"device=([^,\s]+)")
PID = re.compile(r"^\S+ \S+\s+(\d+)")


def at(line):
    m = TS.match(line)
    return datetime.strptime("2026-" + m.group(1), "%Y-%m-%d %H:%M:%S.%f").timestamp() * 1000 if m else None


def timeline_part(entries):
    marks = [e for e in entries if e[1] == "Mark"]
    if not marks:
        return {"readyAfterHangUpMs": None, "downs4to7s": None, "shortLinks": None}
    t0 = marks[-1][0]
    ready = next((e for e in entries if e[1] == "LinkReady" and e[0] >= t0), None)
    downs = [e[0] - t0 for e in entries if e[1] == "LinkDown" and e[0] >= t0]
    late = [d for d in downs[1:] if 4000 <= d <= 7000]
    short = []
    for i, e in enumerate(entries):
        if e[1] == "GattReady" and e[3] is not None and e[0] >= t0:
            if any(x[1] == "LinkReady" and x[3] == e[3] for x in entries):
                continue
            # Only a LinkDown recorded after this GattReady: a reopen records the old link's LinkDown first, at the
            # same ms, and that one is not this link's end.
            nxt = next((x for x in entries[i + 1:] if x[1] == "LinkDown"), None)
            if nxt and nxt[0] - e[0] <= 100:
                short.append({"link": f"L{e[3]}", "role": e[2], "atMs": e[0] - t0, "downAfterMs": nxt[0] - e[0]})
    return {"readyAfterHangUpMs": None if ready is None else ready[0] - t0, "downs4to7s": late, "shortLinks": short}


def logcat_part(lines):
    c = {"hangUps": 0, "cancelConnections": 0, "notConfirmed": {}, "stalls": 0, "shortGatt": 0,
         "shortGattAtWall": []}
    opened = {}
    for line in lines:
        if "disconnect (link state machine)" in line:
            c["hangUps"] += 1
        # Every peripheral hang-up of ours shows as the system's cancelConnection() line in our process, also the
        # radio's own (a stuck lane, a GATT server restart) that the link layer does not log (V3K8).
        if "BluetoothGattServer: cancelConnection()" in line:
            c["cancelConnections"] += 1
        m = re.search(r"hang-up not confirmed: (\S+)", line)
        if m:
            c["notConfirmed"][m.group(1)] = c["notConfirmed"].get(m.group(1), 0) + 1
        if "write not ready after" in line or "notify busy for" in line or "notification lane stuck" in line:
            c["stalls"] += 1
        if CONN.search(line) and CONNECTED.search(line) and DEVICE.search(line):
            # One key per process and device: GMS and our app each log every state change of the connection.
            key = (PID.match(line).group(1) if PID.match(line) else "", DEVICE.search(line).group(1))
            t = at(line)
            if CONNECTED.search(line).group(1) == "true":
                opened[key] = t
            elif key in opened and t is not None and opened[key] is not None:
                if t - opened.pop(key) <= 100:
                    c["shortGatt"] += 1
                    c["shortGattAtWall"].append(TS.match(line).group(1)[6:])
    return c


def watch(run):
    with open(os.path.join(run, "stats-a.txt"), encoding="utf-8", errors="replace") as f:
        tl = timeline_part(report.timeline(f.read()))
    with open(os.path.join(run, "logcat-a.txt"), encoding="utf-8", errors="replace") as f:
        lc = logcat_part(f)
    try:
        ev = open(os.path.join(run, "events.txt"), encoding="utf-8").read()
        lc["hangUps"] += len(re.findall(r" drop a\b", ev))
    except OSError:
        pass
    # A drop or a link-state-machine hang-up also makes a cancelConnection() line when the Pixel is the peripheral:
    # the larger count is the number of hang-ups (central hang-ups make none).
    lc["hangUps"] = max(lc["hangUps"], lc["cancelConnections"])
    return {**tl, **lc}


def fmt(r):
    ms = lambda v: "n/a" if v is None else f"{v / 1000:.1f} s"
    nc = sum(r["notConfirmed"].values())
    causes = ", ".join(f"{k} {v}" for k, v in sorted(r["notConfirmed"].items())) or "none"
    flags = []
    if r["shortLinks"] or r["shortGatt"]:
        flags.append("SHORT-LINK")
    if r["hangUps"] and nc > 2 * r["hangUps"]:
        flags.append("NOT-CONFIRMED>2/hang-up")
    if nc and r["stalls"]:
        flags.append("NOT-CONFIRMED+STALL")
    if r["downs4to7s"]:
        flags.append("DROP~5s")
    return "\n".join([
        f"R7: hang-up -> next Pixel Ready {ms(r['readyAfterHangUpMs'])} (Pixel Timeline); LinkDowns 4-7 s after the "
        f"hang-up: {r['downs4to7s']}",
        f"    hang-ups {r['hangUps']}; hang-up not confirmed {nc} ({causes}); stalls {r['stalls']}",
        f"    short links (Timeline, <=100 ms, no LinkReady): {r['shortLinks'] or 'none'}; short GATT connections "
        f"(logcat, <=100 ms): {r['shortGatt']} {r['shortGattAtWall'] or ''}",
        f"    flags: {' '.join(flags) or 'none'}",
    ])


if __name__ == "__main__":
    r = watch(sys.argv[1])
    print(json.dumps(r) if "--json" in sys.argv else fmt(r))
