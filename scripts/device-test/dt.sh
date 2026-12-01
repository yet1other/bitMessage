#!/usr/bin/env bash
# Device tests of M1 (docs/architecture/14-device-results.md): one Android phone over adb, one iPhone over
# devicectl, both running the debug build (its debug deep links: :core:debugtools). Unpaired phones (architecture §10.3).
# Record the distance between the phones for every run (14-device-results.md).
#
#   ANDROID_SERIAL=<adb serial> IOS_UDID=<udid> TEAM_ID=<team> scripts/device-test/dt.sh <command> [args]
#
# Commands:
#   install                 build and install the debug app on both phones (Android permissions pre-granted)
#   launch  <a|i>           start the app (no-op if it runs)
#   pid     i               print the app's process id on the iPhone (listing processes takes seconds)
#   kill    <a|i>           kill the app process (iPhone: PID=<pid> skips the listing)
#   burst   <a|i> <n> <tag> [ms]  send n numbered texts to the nearby peer, ms apart (debug deep link)
#   mark    <a|i>           mark the start of a disruption in that phone's recovery timeline
#   drop    <a|i>           that phone hangs up all its links (a link drop for the other phone)
#   stats   <a|i>           write the counters (Android: logcat line, iOS: Application Support/diagnostics.txt)
#   pull    <dir>           copy both databases (+ WAL) and the iOS counters into <dir>
#   bt      <on|off>        Bluetooth on the Android phone
#   uninstall               remove the app from both phones
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
PKG="$(grep '^app.basePackage=' "$ROOT/gradle.properties" | cut -d= -f2)"
: "${IOS_UDID:?set IOS_UDID}"
DERIVED="$ROOT/build/device-test/derived"

# devicectl takes everything after the bundle id as app arguments, so --device goes right after the subcommand.
ios() { xcrun devicectl device "$1" "$2" --device "$IOS_UDID" --quiet "${@:3}"; }

case "${1:-}" in
  install)
    : "${TEAM_ID:?set TEAM_ID}"
    (cd "$ROOT" && ./gradlew :androidApp:installDebug --console=plain -q)
    for p in BLUETOOTH_SCAN BLUETOOTH_CONNECT BLUETOOTH_ADVERTISE; do "$ADB" shell pm grant "$PKG" "android.permission.$p"; done
    xcodebuild -project "$ROOT/app/iosApp/iosApp.xcodeproj" -scheme iosApp -configuration Debug \
      -destination "id=$IOS_UDID" -derivedDataPath "$DERIVED" -allowProvisioningUpdates \
      TEAM_ID="$TEAM_ID" DEVELOPMENT_TEAM="$TEAM_ID" -quiet build
    APP="$(find "$DERIVED/Build/Products/Debug-iphoneos" -maxdepth 1 -name '*.app' | head -1)"
    xcrun devicectl device install app --device "$IOS_UDID" "$APP" --quiet
    ;;
  launch)
    case "$2" in
      a) "$ADB" shell am start -n "$PKG/.MainActivity" >/dev/null ;;
      i) ios process launch "$PKG" ;;
    esac
    ;;
  pid)
    xcrun devicectl device info processes --device "$IOS_UDID" --json-output - 2>/dev/null \
      | python3 -c "import json,sys; d=json.load(sys.stdin); print(next(p['processIdentifier'] for p in d['result']['runningProcesses'] if '/BitMessage.app/' in p.get('executable','')))"
    ;;
  kill)
    case "$2" in
      a) "$ADB" shell am force-stop "$PKG" ;;
      i) ios process terminate --pid "${PID:-$("$0" pid)}" --kill ;;
    esac
    ;;
  burst)
    URL="bitmessage://debug/burst?count=$3&tag=$4&intervalMs=${5:-0}"
    case "$2" in
      a) "$ADB" shell am start -a android.intent.action.VIEW -d "'$URL'" "$PKG" >/dev/null ;;
      i) ios process launch --payload-url "$URL" "$PKG" ;;
    esac
    ;;
  mark|drop)
    case "$2" in
      a) "$ADB" shell am start -a android.intent.action.VIEW -d "'bitmessage://debug/$1'" "$PKG" >/dev/null ;;
      i) ios process launch --payload-url "bitmessage://debug/$1" "$PKG" ;;
    esac
    ;;
  stats)
    case "$2" in
      a) "$ADB" shell am start -a android.intent.action.VIEW -d "'bitmessage://debug/stats'" "$PKG" >/dev/null
         sleep 1; "$ADB" logcat -d -s DebugTools | grep stats | tail -1 ;;
      i) ios process launch --payload-url "bitmessage://debug/stats" "$PKG" ;;
    esac
    ;;
  pull)
    OUT="$2"; mkdir -p "$OUT/a" "$OUT/i"
    for f in app.db app.db-wal app.db-shm; do
      # Copy only files that exist: a failed cat would leave its error text as a fake WAL.
      "$ADB" shell run-as "$PKG" test -f "databases/$f" && "$ADB" exec-out run-as "$PKG" cat "databases/$f" > "$OUT/a/$f"
    done
    for f in app.db app.db-wal app.db-shm; do
      ios copy from --domain-type appDataContainer --domain-identifier "$PKG" \
        --source "Library/Application Support/databases/$f" --destination "$OUT/i/$f" 2>/dev/null || true
    done
    ios copy from --domain-type appDataContainer --domain-identifier "$PKG" \
      --source "Library/Application Support/diagnostics.txt" --destination "$OUT/i/diagnostics.txt" 2>/dev/null || true
    ;;
  bt)
    case "$2" in
      on) "$ADB" shell cmd bluetooth_manager enable ;;
      off) "$ADB" shell cmd bluetooth_manager disable ;;
    esac
    ;;
  uninstall)
    "$ADB" uninstall "$PKG" >/dev/null || true
    xcrun devicectl device uninstall app --device "$IOS_UDID" "$PKG" --quiet || true
    ;;
  *) sed -n '2,20p' "$0"; exit 1 ;;
esac
