#!/usr/bin/env bash
# Waits for a condition instead of a fixed sleep (device tests): runs <command> until it exits 0.
#
#   scripts/device-test/wait-for.sh [-t timeout_s] [-i interval_s] [-q] -- <command> [args]
#
# Defaults: timeout 120 s, interval 2 s. Prints the waited time to stderr. Exit 0 when the condition held,
# 1 on timeout (the last output of the command is shown). -q hides the command's output while waiting.
# Example (wait until a burst of the Pixel is DELIVERED):
#   scripts/device-test/wait-for.sh -t 300 -i 5 -- scripts/device-test/dt.sh delivered a D11 100
set -uo pipefail

TIMEOUT=120 INTERVAL=2 QUIET=0
while [ $# -gt 0 ]; do
  case "$1" in
    -t) TIMEOUT="$2"; shift 2 ;;
    -i) INTERVAL="$2"; shift 2 ;;
    -q) QUIET=1; shift ;;
    --) shift; break ;;
    *) break ;;
  esac
done
[ $# -gt 0 ] || { sed -n '2,10p' "$0"; exit 2; }

start=$(date +%s)
while :; do
  if out="$("$@" 2>&1)"; then
    [ "$QUIET" = 1 ] || [ -z "$out" ] || printf '%s\n' "$out"
    echo "wait-for: held after $(( $(date +%s) - start )) s" >&2
    exit 0
  fi
  if [ $(( $(date +%s) - start )) -ge "$TIMEOUT" ]; then
    [ -z "$out" ] || printf '%s\n' "$out" >&2
    echo "wait-for: timeout after $TIMEOUT s: $*" >&2
    exit 1
  fi
  sleep "$INTERVAL"
done
