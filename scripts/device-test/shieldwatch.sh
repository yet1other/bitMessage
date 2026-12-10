#!/usr/bin/env bash
# Shield check before a range-loss run (R3), no burst: prints, from the Pixel's log, every GATT connection change
# and every link close, with the Pixel's time and the state only (no address, no peer id). Run it, have the iPhone
# shielded, and look for "GATT disconnected" / "link closed" within 10-20 s; then unshield and look for the
# reconnect. Stop with Ctrl-C (or kill).
#
#   scripts/device-test/shieldwatch.sh            output also goes to build/device-test/runs/shieldwatch.log
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
OUT="$ROOT/build/device-test/runs/shieldwatch.log"
mkdir -p "$(dirname "$OUT")"
echo "$(date +%H:%M:%S) shieldwatch start (Mac clock); lines below carry the Pixel's clock" | tee -a "$OUT"
"$ADB" logcat -T 1 -v time BluetoothGattServer:D LinkManager:V BleRadio:V '*:S' 2>&1 \
  | sed -nuE \
      -e 's/^[0-9-]+ ([0-9:.]+) .*onConnectionState\(\).*connected=(true|false).*/\1 GATT \2/p' \
      -e 's/^[0-9-]+ ([0-9:.]+) .*close link: ([A-Za-z]+).*/\1 link closed: \2/p' \
      -e 's/^[0-9-]+ ([0-9:.]+) .*(hang-up not confirmed|notification lane stuck|restarting the GATT server).*/\1 \2/p' \
  | awk '{ if ($0 != prev) print; prev = $0; fflush() }' \
  | sed -uE 's/GATT true/GATT connected/; s/GATT false/GATT disconnected/' \
  | tee -a "$OUT"
