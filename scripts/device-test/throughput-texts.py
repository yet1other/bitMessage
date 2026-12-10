#!/usr/bin/env python3
"""The texts of the release throughput runs (M2 rerun plan §4, T1-T6), each exactly 4 096 bytes.

    throughput-texts.py [out dir]     default: build/device-test/throughput/ (git ignores it)

Writes TPa1-1..TPa3-5 (Pixel sends) and TPi1-1..TPi3-5 (iPhone sends), 30 files `<tag>.txt`, 5 per burst, plus
TPa0 (P2's 4 096-byte pre-check) and TPover (4 097 bytes, which the chat must refuse). Each text starts with its
tag and a space, is ASCII letters, digits and single spaces only, has no leading or trailing space and no newline,
so `MessageText.normalize` keeps it as is and `report.py throughput` finds its tag. 4 096 is the most the chat
accepts (`MessageText.MAX_BYTES`, UTF-8 bytes after trimming). For `adb shell input text`, spaces go as `%s`.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
SIZE = 4096
TAGS = [f"TP{p}{b}-{k}" for p in "ai" for b in (1, 2, 3) for k in range(1, 6)]


def text(tag, size=SIZE):
    words, i = [tag], 0
    while len(" ".join(words)) < size:
        i += 1
        words.append(f"line{i:04d} bitmessage throughput text")
    t = " ".join(words)[:size]
    if t.endswith(" "):
        t = t[:-1] + "x"
    return t


def write_all(out):
    os.makedirs(out, exist_ok=True)
    files = []
    for tag, size in [(t, SIZE) for t in TAGS] + [("TPa0", SIZE), ("TPover", SIZE + 1)]:
        path = os.path.join(out, f"{tag}.txt")
        with open(path, "w", encoding="ascii", newline="") as f:
            f.write(text(tag, size))
        files.append(path)
    return files


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "..", "..", "build", "device-test", "throughput")
    files = write_all(out)
    print(f"{len(files)} files in {os.path.normpath(out)}")
