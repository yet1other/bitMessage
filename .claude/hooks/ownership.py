#!/usr/bin/env python3
"""Area ownership for the agent team.

Hook mode (no arguments): PreToolUse input on stdin. A subagent that writes outside its area is blocked (exit 2).
CLI mode: ownership.py diff <agent> [base]  ->  lists changed files outside the agent's area (exit 1 if any).
Limit: Bash can still write files. The lead runs the diff check before every merge.
"""
import fnmatch
import json
import os
import subprocess
import sys

MAP_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "ownership.json")


def load():
    with open(MAP_FILE) as f:
        return {k: v for k, v in json.load(f).items() if not k.startswith("_")}


def allowed(agent, rel, owners):
    for p in owners.get(agent, []):
        if p.endswith("/") and rel.startswith(p):
            return True
        if not p.endswith("/") and fnmatch.fnmatch(rel, p):
            return True
    return False


def repo_root(path):
    d = os.path.dirname(os.path.abspath(path))
    while d and not os.path.isdir(d):
        d = os.path.dirname(d)
    try:
        return subprocess.check_output(
            ["git", "-C", d, "rev-parse", "--show-toplevel"], text=True, stderr=subprocess.DEVNULL
        ).strip()
    except Exception:
        return None


def hook():
    data = json.load(sys.stdin)
    agent = data.get("agent_type")
    if not agent:
        return 0  # main session: the lead or Ruslan
    tool_input = data.get("tool_input") or {}
    path = tool_input.get("file_path") or tool_input.get("notebook_path")
    if not path:
        return 0
    root = repo_root(path)
    if root is None:
        return 0  # outside any repo: scratch files
    rel = os.path.relpath(os.path.abspath(path), root)
    if rel.startswith(".."):
        return 0
    owners = load()
    if agent not in owners:
        print(f"BLOCKED: agent '{agent}' has no write area in this repo. Use a team agent (.claude/agents).", file=sys.stderr)
        return 2
    if allowed(agent, rel, owners):
        return 0
    print(
        f"BLOCKED: {rel} is outside the area of {agent}. Do not edit it. "
        f"Write the change you need in your report as a request for the owner.",
        file=sys.stderr,
    )
    return 2


def diff(agent, base="HEAD"):
    owners = load()
    changed = subprocess.check_output(["git", "diff", "--name-only", base], text=True).split()
    untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard"], text=True).split()
    bad = sorted({f for f in changed + untracked if not allowed(agent, f, owners)})
    for f in bad:
        print(f"outside {agent}: {f}")
    return 1 if bad else 0


if __name__ == "__main__":
    if len(sys.argv) >= 3 and sys.argv[1] == "diff":
        sys.exit(diff(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else "HEAD"))
    sys.exit(hook())
