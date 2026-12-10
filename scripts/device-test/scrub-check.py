#!/usr/bin/env python3
"""Finds device addresses and identifiers in text headed for a tracked file (plan §7: none may be committed).

    scrub-check.py <file|-> [<file> ...]

Exit 0 with no hits, 1 with hits (each printed as `<file>:<line>: <kind> <masked match>`), 2 on a usage error.
A match is printed masked (its first 2 characters, then ***), so the check itself never repeats an identifier.

Kinds:
  mac      a Bluetooth/MAC address, `AA:BB:CC:DD:EE:FF` or with `-`, also right after `:` or `-` (`device:AA:...`)
  maskedmac  a partly masked one, `XX:XX:XX:XX:EE:FF` (Android's log form; it still shows real octets)
  uuid     a UUID, except our own GATT profile's (read from GattProfile.kt: public protocol constants)
  udid     an iOS device id in the 8-16 form (`00008140-001A2B3C0E12801E`)
  peer     a `peer=<value>` field (the radio logs had one before R6)
  name     a personal device name, any case: `<name>'s iPhone|iPad|Pixel|Mac|MacBook|Galaxy` (model names alone, such as
           "Pixel 6a" and "iPhone 16 Pro", are fine)
  env      the exact value of IOS_UDID, ANDROID_SERIAL, or any comma-separated value in SCRUB_EXTRA (for example
           the phones' own names), when set
"""
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
GATT_PROFILE = os.path.join(HERE, "..", "..", "core", "transport", "src", "bleMain", "kotlin", "com", "yet1other",
                            "bit", "transport", "ble", "GattProfile.kt")

UUID = r"[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}"
# Boundaries (review 2026-12-10, finding 1): before a match only a hex digit is refused, so `device:42:...` and
# `uuid-8F1C...` are caught; after it a hex digit, or a separator and a hex digit (a longer run), is refused, which
# makes the scan move on to the aligned 6 octets of `de:vi:ce:42:...`-like runs. A longer hex run still gives a hit
# (on its tail): for a privacy gate a false hit is the safe side.
B = r"(?<![0-9A-Fa-f])"
E = r"(?![0-9A-Fa-f])(?![:-][0-9A-Fa-f])"
OCTET = r"(?:[0-9A-Fa-f]{2}|[Xx*]{2})"
PATTERNS = (
    ("mac", re.compile(rf"{B}[0-9A-Fa-f]{{2}}([:-])[0-9A-Fa-f]{{2}}(?:\1[0-9A-Fa-f]{{2}}){{4}}{E}")),
    # Android's partly masked form (`XX:XX:XX:XX:23:6A`) still shows real octets. A fully masked one shows none.
    ("maskedmac", re.compile(rf"(?<![0-9A-Za-z*]){OCTET}([:-]){OCTET}(?:\1{OCTET}){{4}}(?![0-9A-Za-z*])(?![:-][0-9A-Za-z*])")),
    ("uuid", re.compile(rf"{B}{UUID}{E}")),
    ("udid", re.compile(rf"{B}[0-9A-Fa-f]{{8}}-[0-9A-Fa-f]{{16}}{E}")),
    ("peer", re.compile(r"\bpeer=\S+")),
    ("name", re.compile(r"\b[A-Za-z][\w-]*['’]s (?:iPhone|iPad|Pixel|Mac|MacBook|Galaxy)\b")),
)


def is_partly_masked(s):
    octets = re.split(r"[:-]", s)
    masked = sum(1 for o in octets if not re.fullmatch(r"[0-9A-Fa-f]{2}", o))
    return 0 < masked < len(octets)


def allowed_uuids():
    try:
        return {u.lower() for u in re.findall(UUID, open(GATT_PROFILE, encoding="utf-8").read())}
    except OSError:
        return set()


def env_values():
    vals = [os.environ.get("IOS_UDID", ""), os.environ.get("ANDROID_SERIAL", "")]
    vals += os.environ.get("SCRUB_EXTRA", "").split(",")
    return [v.strip() for v in vals if len(v.strip()) >= 4]


def mask(s):
    return s[:2] + "***"


def scan(text, allow=None, extra=None):
    """[(line number, kind, match)] in line order."""
    allow = allowed_uuids() if allow is None else allow
    extra = env_values() if extra is None else extra
    hits = []
    for n, line in enumerate(text.splitlines(), 1):
        for kind, rx in PATTERNS:
            for m in rx.finditer(line):
                if kind == "uuid" and m.group(0).lower() in allow:
                    continue
                if kind == "maskedmac" and not is_partly_masked(m.group(0)):
                    continue                       # all hex: a `mac` hit already; all masked: nothing shown
                hits.append((n, kind, m.group(0)))
        for v in extra:
            if v in line:
                hits.append((n, "env", v))
    return hits


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    total = 0
    for path in argv:
        text = sys.stdin.read() if path == "-" else open(path, encoding="utf-8", errors="replace").read()
        for n, kind, match in scan(text):
            print(f"{path}:{n}: {kind} {mask(match)}")
            total += 1
    print(f"scrub-check: {total} hit(s)", file=sys.stderr)
    return 1 if total else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
