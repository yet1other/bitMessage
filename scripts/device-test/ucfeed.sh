#!/usr/bin/env bash
# Feeds texts to the iPhone through the Mac clipboard (Universal Clipboard), one per Enter.
#   ucfeed.sh test          puts one short text on the clipboard (the Universal Clipboard check)
#   ucfeed.sh TPi [from]    TPi1-1 .. TPi3-5 in order (from = e.g. 2-3 to resume); 30 s pause between bursts
# Each load is logged with the Mac time to build/device-test/runs/T/ucfeed.log.
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DIR="$ROOT/build/device-test/throughput"; LOG="$ROOT/build/device-test/runs/T/ucfeed.log"
mkdir -p "$(dirname "$LOG")"
log() { echo "$(date +%H:%M:%S) $*" | tee -a "$LOG"; }

if [ "${1:-}" = test ]; then
  printf 'UC test %s' "$(date +%H%M%S)" | pbcopy
  log "loaded test text: $(pbpaste)  -> paste it in the iPhone chat composer"
  exit 0
fi
P="${1:-TPi}"; FROM="${2:-1-1}"; started=0
for b in 1 2 3; do
  for k in 1 2 3 4 5; do
    t="$P$b-$k"; [ "$started" = 1 ] || [ "$b-$k" = "$FROM" ] || continue; started=1
    f="$DIR/$t.txt"; n=$(wc -c < "$f" | tr -d ' ')
    pbcopy < "$f"
    [ "$(pbpaste | wc -c | tr -d ' ')" = "$n" ] || { log "!!! clipboard check failed for $t"; exit 1; }
    log "loaded $t ($n bytes): paste on the iPhone, tap Send, then press Enter here"
    read -r _ || exit 1
    log "sent $t (operator)"
  done
  if [ "$b" -lt 3 ]; then log "burst $b done: wait 30 s"; for s in 30 20 10; do echo "  $s s"; read -r -t 10 _ ; done; fi
done
log "all $P texts done"
