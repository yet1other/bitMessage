#!/usr/bin/env bash
# Device tests of M1 (docs/architecture/14-device-results.md): one Android phone over adb, one iPhone over
# devicectl, both running the debug build (its debug deep links: :core:debugtools). Unpaired phones (architecture §10.3).
# Record the distance between the phones for every run (14-device-results.md).
#
#   ANDROID_SERIAL=<adb serial> IOS_UDID=<udid> TEAM_ID=<team> scripts/device-test/dt.sh <command> [args]
#
# Commands:
#   install [a|i] [--no-grant] [--release]  build and install the app (default: debug, both phones). Android
#                           permissions are pre-granted; --no-grant revokes them and clears their user flags instead
#                           (app data kept), so the app asks again as after a fresh install without -g.
#                           --release: the release build, installed OVER the debug one (same id, same key: the data
#                           and the identity stay). Android signs it with the keystore named only by the environment
#                           (KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD; the local debug keystore, so
#                           it updates the debug app); refused when one is missing. Never put these in a file.
#                           A release build has no debug deep links (burst, mark, drop, stuck, stats)
#   launch  <a|i>           start the app (no-op if it runs)
#   pid     i               print the app's process id on the iPhone (listing processes takes seconds)
#   kill    <a|i>           kill the app process (iPhone: PID=<pid> skips the listing)
#   burst   <a|i> <n> <tag> [ms]  send n numbered texts to the nearby peer, ms apart (debug deep link)
#   mark    <a|i>           mark the start of a disruption in that phone's recovery timeline
#   drop    <a|i>           that phone hangs up all its links (a link drop for the other phone)
#   stuck   <a|i> <on|off>  forced D6 (ADR-031 item 1): that phone ignores the neighbor's reopening LINK_HELLO
#                           when the neighbor's mesh frame came first. Not persisted: a relaunch turns it off
#   stats   <a|i>           write the counters. Android: prints `stats <text>`, joined from the chunked logcat
#                           lines of this request (waits up to STATS_TIMEOUT s, default 15). iOS: written to
#                           Application Support/diagnostics.txt (copied by pull)
#   pull    <dir> [a|i]     copy the databases (+ WAL) and the iOS counters into <dir> (default both phones)
#   delivered <a|i> <tag> <n>  exit 0 when all n burst texts sent from that phone are DELIVERED (pulls its DB)
#   await   <timeout_s> <dt.sh command...>  repeat a dt.sh command until it succeeds (wait-for.sh, 5 s apart)
#   bt      <on|off>        Bluetooth on the Android phone
#   uninstall               remove the app from both phones
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
PKG="$(grep '^app.basePackage=' "$ROOT/gradle.properties" | cut -d= -f2)"
DERIVED="$ROOT/build/device-test/derived"
PERMS="BLUETOOTH_SCAN BLUETOOTH_CONNECT BLUETOOTH_ADVERTISE"

# devicectl takes everything after the bundle id as app arguments, so --device goes right after the subcommand.
ios() { : "${IOS_UDID:?set IOS_UDID}"; xcrun devicectl device "$1" "$2" --device "$IOS_UDID" --quiet "${@:3}"; }

pull_a() {
  mkdir -p "$1"
  for f in app.db app.db-wal app.db-shm; do
    rm -f "$1/$f"
    # Copy only files that exist: a failed cat would leave its error text as a fake WAL.
    if "$ADB" shell run-as "$PKG" test -f "databases/$f"; then
      "$ADB" exec-out run-as "$PKG" cat "databases/$f" > "$1/$f"
    fi
  done
}

pull_i() {
  mkdir -p "$1"
  for f in app.db app.db-wal app.db-shm; do
    rm -f "$1/$f"
    ios copy from --domain-type appDataContainer --domain-identifier "$PKG" \
      --source "Library/Application Support/databases/$f" --destination "$1/$f" 2>/dev/null || true
  done
  ios copy from --domain-type appDataContainer --domain-identifier "$PKG" \
    --source "Library/Application Support/diagnostics.txt" --destination "$1/diagnostics.txt" 2>/dev/null || true
}

case "${1:-}" in
  install)
    WHICH=both GRANT=1 CONF=Debug
    for arg in "${@:2}"; do
      case "$arg" in
        a|i) WHICH="$arg" ;;
        --no-grant) GRANT=0 ;;
        --release) CONF=Release ;;
        *) echo "install: unknown argument $arg" >&2; exit 2 ;;
      esac
    done
    if [ "$CONF" = Release ] && [ "$WHICH" != i ]; then
      # Checked before any build. The values are only read from the environment (Gradle reads them too); they
      # are never printed, passed as arguments or written anywhere.
      missing=""
      for v in KEYSTORE_PATH KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do [ -n "${!v:-}" ] || missing="$missing $v"; done
      if [ -n "$missing" ]; then
        echo "install --release: set$missing in the environment (the local debug keystore, so the release build updates the debug app)" >&2
        exit 2
      fi
      [ -f "$KEYSTORE_PATH" ] || { echo "install --release: KEYSTORE_PATH is not a file" >&2; exit 2; }
    fi
    if [ "$WHICH" != i ]; then
      if [ "$CONF" = Release ]; then
        (cd "$ROOT" && ./gradlew :androidApp:assembleRelease --console=plain -q)
        APK="$(find "$ROOT/app/androidApp/build/outputs/apk/release" -maxdepth 1 -name '*-release.apk' | head -1)"
        [ -n "$APK" ] || { echo "install --release: no signed release APK (check the keystore variables)" >&2; exit 1; }
        # -r: an update over the debug app (same id, same key), so the database and the identity stay.
        "$ADB" install -r "$APK" >/dev/null
      else
        (cd "$ROOT" && ./gradlew :androidApp:installDebug --console=plain -q)
      fi
      for p in $PERMS; do
        if [ "$GRANT" = 1 ]; then
          "$ADB" shell pm grant "$PKG" "android.permission.$p"
        else
          # A reinstall keeps earlier grants: revoke them and forget any "don't ask again" of the user.
          "$ADB" shell pm revoke "$PKG" "android.permission.$p" 2>/dev/null || true
          "$ADB" shell pm clear-permission-flags "$PKG" "android.permission.$p" user-set user-fixed 2>/dev/null || true
        fi
      done
      [ "$GRANT" = 1 ] || "$ADB" shell dumpsys package "$PKG" | grep -E 'BLUETOOTH_(SCAN|CONNECT|ADVERTISE): granted=' || true
    fi
    [ "$WHICH" != a ] || exit 0
    : "${TEAM_ID:?set TEAM_ID}"
    : "${IOS_UDID:?set IOS_UDID}"
    # Release: the same team and bundle id as Debug, so the install is an update (data and keychain kept).
    xcodebuild -project "$ROOT/app/iosApp/iosApp.xcodeproj" -scheme iosApp -configuration "$CONF" \
      -destination "id=$IOS_UDID" -derivedDataPath "$DERIVED" -allowProvisioningUpdates \
      TEAM_ID="$TEAM_ID" DEVELOPMENT_TEAM="$TEAM_ID" -quiet build
    APP="$(find "$DERIVED/Build/Products/$CONF-iphoneos" -maxdepth 1 -name '*.app' | head -1)"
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
  stuck)
    case "${3:-}" in on) ON=1 ;; off) ON=0 ;; *) echo "stuck: on or off" >&2; exit 2 ;; esac
    case "$2" in
      a) "$ADB" shell am start -a android.intent.action.VIEW -d "'bitmessage://debug/stuck?on=$ON'" "$PKG" >/dev/null ;;
      i) ios process launch --payload-url "bitmessage://debug/stuck?on=$ON" "$PKG" ;;
    esac
    ;;
  stats)
    case "$2" in
      a) # One id per request: the chunks of this request only, never an older one still in the log buffer.
         ID="dt$(date +%s)$$"
         "$ADB" shell am start -a android.intent.action.VIEW -d "'bitmessage://debug/stats?id=$ID'" "$PKG" >/dev/null
         "$HERE/wait-for.sh" -t "${STATS_TIMEOUT:-15}" -i 1 -- \
           sh -c '"$1" logcat -d -s DebugTools | python3 "$2" stats-join "$3"' _ "$ADB" "$HERE/report.py" "$ID" ;;
      i) ios process launch --payload-url "bitmessage://debug/stats" "$PKG" ;;
    esac
    ;;
  pull)
    OUT="$2"
    case "${3:-both}" in
      a) pull_a "$OUT/a" ;;
      i) pull_i "$OUT/i" ;;
      *) pull_a "$OUT/a"; pull_i "$OUT/i" ;;
    esac
    ;;
  delivered)
    POLL="$ROOT/build/device-test/poll/$2"
    case "$2" in
      a) pull_a "$POLL" ;;
      i) pull_i "$POLL" ;;
    esac
    python3 "$HERE/report.py" delivered "$POLL/app.db" "$3" "$4"
    ;;
  await)
    T="$2"; shift 2
    "$HERE/wait-for.sh" -t "$T" -i 5 -- "$0" "$@"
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
  *) sed -n '2,32p' "$0"; exit 1 ;;
esac
