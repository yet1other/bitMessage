# Chat scroll lag with many messages: findings

Date: 2026-12-08, PR #2 (`feat/chat-telegram-ux`). Nothing here was measured on a device: no device or
emulator was available. "Code" means read in the source; "inferred" means expected from how Compose works.

## Likely causes, biggest first

1. **No R8 in any build (code).** `app/androidApp/build.gradle.kts` has `isMinifyEnabled = false` for release,
   and debug builds are never optimised. Compose relies on R8 for a large share of its speed, so even a
   release APK from this repo runs unoptimised Compose. Inferred: this is the largest single factor. A debug
   build (what CI's `assembleDebug` produces) is slower still.
2. **No app baseline profile (code).** There is no `baselineprofile` module or `baseline-prof.txt`, so the
   first scrolls run in the interpreter or JIT until ART compiles the hot code. Library profiles (Compose,
   activity) may still apply through profileinstaller (inferred).
3. **Per-row work in the message list (code), changed in this PR:**
   - every row was wrapped in `AnimatedVisibility` (a Transition and an extra layout) to animate the few
     rows that arrive while the chat is open; now only those rows get it;
   - every bubble had `onGloballyPositioned`, which runs for each visible bubble on every scroll frame;
     now `onPlaced`.
4. **Still per row, not changed:** the screen-reader label builds 5 to 8 `stringResource` strings for every
   row as it composes, own messages wrap the status icon in a `Crossfade`, and the bubble is clipped twice.
5. **Blur cost (inferred).** The frosted bars render the list into an extra layer and blur two bands every
   frame on Android 12+. Expected to be small on a Pixel 6a; worth checking with the blur turned off.

## How to measure

- Build release with R8 (`isMinifyEnabled = true`, needs keep rules checked for kotlinx-serialization,
  Decompose and Metro) and compare with the debug build on the Pixel 6a.
- `adb shell dumpsys gfxinfo <package> reset`, scroll a 500-message chat for 10 s, then
  `dumpsys gfxinfo <package>`: janky frames and the 90th/99th percentile frame times.
- Android Studio Layout Inspector with recomposition counts on: rows already on screen should show 0
  recompositions while scrolling.
- A `:baselineprofile` module (Macrobenchmark, `BaselineProfileRule`) that opens a long chat and flings it,
  run on the Pixel 6a; the same module gives `FrameTimingMetric` numbers before and after.
