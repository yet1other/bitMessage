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

- A test that only checks that nothing happens (PR #3: `keepalivesAloneLeaveThePriorityAlone`) passes trivially
  when its feature is reverted. In a revert check it proves something only next to a positive test that fails.
- When a fix only shortens a wait, only the elapsed-time assertion catches its revert (PR #3: the result values
  and the hang-up existed before). Check that the time range has an upper bound, not only the result.
- In an isolated agent worktree the hook refuses combined commands (`git show ... | git apply -R`,
  `git diff && gradlew`, multi-line python heredocs that edit files). Run each git command alone; edit with the
  Edit tool.
- Forced D6 (`run.sh <tag> F i`, ADR-031 item 1): the Pixel's `stuck` toggle only acts while the iPhone sends
  mesh frames, is not persisted (a relaunch turns it off), and `run.sh` turns it off at the end. A run counts
  only when `report.py logs` says COUNTS: at least one "stuck reopen forced" and no "armed, but no mesh frame came
  first" BEFORE the first forced line of that arming. The idle line right after a forced loss is the neighbor's
  fresh connection (its normal HELLO comes before any mesh frame) and is part of a good run (review R6, finding 1;
  the first rule rejected every good run, and the fake test's own sequence showed it). The Pixel must be the
  peripheral; `run.sh` drops it up to 3 times to get that role, before arming.
- Connection priority: count BleRadio's own line `priority request <HIGH|BALANCED|LOW> [peer=…] call=<ok|threw>`.
  call=ok only means Blue Falcon's call returned (3.8.1 drops Android's answer), not that Android applied it; the
  interval change shows only in throughput. Never print or keep the `peer=` value (no device identifiers in our
  output); it is being removed from the line. Android's `BluetoothGatt` debug log is not captured any more.
- Match a log line with a number in it by pattern, not by today's number (the notify give-up went 8000 -> 10500 ms
  between two reviews of one PR).
- Long simulated-time tests on iosSimulatorArm64 can hit runTest's 1-minute real-time limit when the machine is
  loaded (3c4abe4: two LinkLivenessTest cases took 44-78 s and failed once at load average 12-19, passed on the
  rerun). An iOS failure that is `UncompletedCoroutinesError: After waiting for 1m` is a timing failure: rerun
  before reporting it as a regression, and report both runs.

## Open items
- 2026-12-08 (V1, superseded): matrix at `6c6fee7`; K3 failed (36 s).
- 2026-12-08 (V2): matrix at `9fc76c1`; D6 failed (105 s, Pixel peripheral, cancelConnection had no effect).
  A1 check and R1-R5 wait for Ruslan via `manual.sh` (go0..go5).
