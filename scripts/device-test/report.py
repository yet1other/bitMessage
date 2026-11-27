#!/usr/bin/env python3
"""Counts and times of one burst from the two pulled databases (scripts/device-test/dt.sh pull).

    report.py <pulled dir> <tag> <count> <sender a|i>

delivered  = sender rows of the burst with status DELIVERED
duplicated = receiver rows whose text appears more than once (a message shown twice)
lost       = burst texts with no receiver row
Times use the sender's clock only (sent_at and delivered_at are both written by the sender).
"""
import sqlite3
import sys


def rows(path, tag):
    db = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    q = "SELECT body, status, sender IS NULL, sent_at, delivered_at, received_at FROM message WHERE body LIKE ?"
    return db.execute(q, (f"{tag} %",)).fetchall()


def main():
    out, tag, count, sender = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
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


if __name__ == "__main__":
    main()
