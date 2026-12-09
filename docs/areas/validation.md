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

- An iPhone kill through `devicectl` lands 4-9 s after the command starts: with 100 texts at 100 ms the burst can
  be over before the kill (V1 K2). Kill the iPhone with 250 ms between texts (`INTERVAL=250 run.sh ...`).
- The iPhone often does not notice a Pixel drop (no LinkDown on its peripheral side), so `phases --from linkdown`
  on the iPhone measures nothing useful in D runs. Use the disrupted Pixel's Timeline from its Mark.
- For an iPhone-sender run, set `mark i` before the burst, or `phases` takes an older run's LinkDown.
- Ruslan may touch a phone during scripted runs (V1 B6: a back gesture crashed the Pixel app). Check logcat for
  `FATAL EXCEPTION` and a Timeline that restarts (small t0) before counting a run.
- zsh does not split `$r` in `for r in "A B C"`; run batches under `bash -c`.
- Manual steps go through `scripts/device-test/manual.sh`: it waits for trigger texts ("go1".."go5") typed in the
  iPhone's chat, so one relay to Ruslan covers all steps. Start it with nohup so it outlives the agent's turn.

- The iPhone's Timeline holds 300 entries; a long recovery fills it with Resend entries and drops the Mark (V2 D6).
  Read such a run from the Pixel's Timeline and logcat.
- `devicectl` got slower during V2 (kill 7-19 s after the command, relaunch 12-20 s, pull 1-2 min): iPhone-kill
  times from the Mark measure the harness. Report the relaunched app's own start → LinkReady as well.
- An iPhone-sender K run can kill the Pixel after the burst is done when the 20-text poll is slow (V2 K5): check
  the max latency and repeat the run.
- `run.sh` streams the Pixel logcat (BleRadio, LinkManager, BluetoothGattServer, AndroidRuntime) into
  `logcat-a.txt` for every run; the reviewers need it.

## Open items
- 2026-12-08 (V1, superseded): matrix at `6c6fee7`; K3 failed (36 s).
- 2026-12-08 (V2): matrix at `9fc76c1`; D6 failed (105 s, Pixel peripheral, cancelConnection had no effect).
  A1 check and R1-R5 wait for Ruslan via `manual.sh` (go0..go5).
