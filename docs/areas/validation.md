# validation area notes

## Decisions
- 2026-12-08 (V0): Android stats go to logcat in chunks `stats[<id>:<k>/<n>] <part>` (1000 chars each,
  `DebugTools.statsLogLines`); `dt.sh stats a` sends its own id and joins them (`report.py stats-join`). Chosen over
  an app file because the Android wiring of DebugTools lives in `app/` (not our area) and chunks need no wiring.
  iOS still writes `diagnostics.txt` in one piece.
- 2026-12-08 (V0): phases come from `report.py phases <stats>` (one phone's clock). Discovery = LinkDown ->
  the recovery link's AdvertisementSeen, 0 when that sighting is earlier than the LinkDown.

## Pitfalls
- Android cuts one log entry at about 4 KB (tag + message). Never put a growing list (Timeline) on one log line;
  a cut drops the newest entries, which are the recovery the runs measure.
- The Timeline is in time order, not record order: a link's AdvertisementSeen can sit before the LinkDown or
  even before the Mark. Find a link's steps by its `L<id>`, not by position after the drop.
- `logcat -d` still holds older stats requests: always join by the request id, never `tail -1`.
- A reinstall keeps runtime grants. A "no -g" run needs `dt.sh install a --no-grant` (revoke + clear user flags).
- Wait with `scripts/device-test/wait-for.sh` / `dt.sh await`, not fixed sleeps. `scripts/device-test/selfcheck.py`
  checks the scripts without phones; run it after every script change.

## Open items
- 2026-12-04: Open from M2: final matrix (D, K, B x3, both senders) on one build; real range-loss run; one Pixel install without -g. M2 is not done until these pass.
