#!/usr/bin/env bash
# Keeps the Pixel's screen on during device runs WITHOUT changing any setting (no `svc power stayon`, no timeout or
# lock change). It never unlocks the phone and sends nothing while the keyguard shows.
#
#   scripts/device-test/keepawake.sh [interval_s, default 10]      stop: touch build/device-test/runs/wake.stop
#
# Each tick:
#   1. KEYCODE_WAKEUP turns a dark screen back on. It does NOT count as user activity (measured 2026-12-10:
#      lastUserActivityTime stayed put across 8 wake keys), so on its own it does not hold the screen timeout off.
#   The screen timeout itself is the phone's setting (30 min on 2026-12-10). KEYCODE_SHIFT_LEFT would count as user
#   activity (measured), but it is an input event into the app under test, so it is off by default (lead's decision,
#   2026-12-10). POKE=1 turns it on; never in a matrix run.
# Log: build/device-test/runs/wake.log, one line per tick:
#   HH:MM:SS tick wake=<adb exit> screen=<Awake|Asleep|Dozing|?> keyguard=<0|1|?> poke=<adb exit|skip|off>
#            lastActivity=<the phone's uptime ms of its last user activity|?>
# A failed tick (adb not reachable, the screen not awake, the keyguard showing) also writes a line starting with
# "!!!" and goes to stderr. A dead inner loop is restarted ("!!! loop died, restarting").
# Why 10 s: the shortest screen timeout seen on this Pixel is 60 s; 10 s leaves room for several failed ticks.
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
INTERVAL="${1:-10}"
POKE="${POKE:-0}"
RUNS="$ROOT/build/device-test/runs"
LOG="$RUNS/wake.log"
STOP="$RUNS/wake.stop"
mkdir -p "$RUNS"
rm -f "$STOP"

loud() { echo "$(date +%H:%M:%S) !!! $*" | tee -a "$LOG" >&2; }

tick() {
  local t rc pw win screen kg act poke
  t="$(date +%H:%M:%S)"
  "$ADB" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1; rc=$?
  # Only the lines we need; the output of dumpsys is never written whole (it can hold device names).
  pw="$("$ADB" shell dumpsys power 2>/dev/null | grep -E 'mWakefulness=|lastUserActivityTime=' | tr -d '\r')"
  win="$("$ADB" shell dumpsys window 2>/dev/null | grep -oE 'isKeyguardShowing=(true|false)' | head -1)"
  screen="$(printf '%s\n' "$pw" | grep -oE 'mWakefulness=[A-Za-z]+' | head -1 | cut -d= -f2)"
  case "$win" in *true) kg=1 ;; *false) kg=0 ;; *) kg='?' ;; esac
  poke=off
  [ "$POKE" = 1 ] && poke=skip
  if [ "$POKE" = 1 ] && [ "$screen" = Awake ] && [ "$kg" = 0 ]; then
    "$ADB" shell input keyevent KEYCODE_SHIFT_LEFT >/dev/null 2>&1; poke=$?
  fi
  act="$(printf '%s\n' "$pw" | grep -oE '(^|[^a-zA-Z])lastUserActivityTime=[0-9]+' | head -1 | cut -d= -f2)"
  echo "$t tick wake=$rc screen=${screen:-?} keyguard=$kg poke=$poke lastActivity=${act:-?}" >> "$LOG"
  if [ "$rc" != 0 ] || [ -z "$screen" ]; then loud "TICK FAILED at $t: adb exit $rc (Pixel not reachable?)"
  elif [ "$screen" != Awake ]; then loud "SCREEN $screen at $t after the wake key"
  elif [ "$POKE" = 1 ] && [ "$poke" != 0 ] && [ "$kg" = 0 ]; then loud "ACTIVITY KEY FAILED at $t: adb exit $poke"
  fi
  [ "$kg" = 1 ] && loud "KEYGUARD SHOWING at $t (stop the run; the phone needs Ruslan)"
  return 0
}

inner() { while [ ! -f "$STOP" ]; do tick; sleep "$INTERVAL"; done; }

echo "$(date +%H:%M:%S) keepawake start, interval $INTERVAL s, activity key $([ "$POKE" = 1 ] && echo ON || echo off)" >> "$LOG"
while [ ! -f "$STOP" ]; do
  ( inner )
  [ -f "$STOP" ] || { loud "loop died, restarting"; sleep 1; }
done
echo "$(date +%H:%M:%S) keepawake stopped (wake.stop)" >> "$LOG"
