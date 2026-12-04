# radio area notes

## Decisions
- 2026-12-04: `ScanLoop` (core:transport) is the only caller of `engine.scan` / `engine.stopScanning`: at most 4 starts in any 30 s, a start over the limit waits. The limit also runs on iOS, which has none (one code path).
- 2026-12-04: `LinkManager.linkUps` times the steps of a link coming up. `LinkUpRecorder` watches the reducer's transitions from outside; it must not change link behavior.

## Pitfalls
- Android refuses `startScan` on a running scan (`SCAN_FAILED_ALREADY_STARTED`) and keeps the old one; Blue Falcon 3.8.0 does not stop it first. A restart must stop, then start.
- Android (API 37 sources) registers a scan asynchronously. A `stopScan` before the registration callback is lost and the scan runs on, so `ScanLoop` waits 500 ms after a start before it handles the next request.
- Android counts scan starts per app, not per process. Our history is in memory, so it is empty after a process kill.
- `BlueFalconRadio.emit` sends a loss first and re-arms `Sightings` after it, so the next `RadioEvent.Advertised` normally follows the loss. Not guaranteed: an advertisement that races the loss can come after it with an older time (review R1, finding 8; measurement only).
- A loss clears the first sighting of that device only. A lost peripheral link has no advertising address, so `LinkUpRecorder` finds the neighbor's addresses in `knownPeer`.

## Open items
- 2026-12-04: the 2 s sighting throttle can delay a connect by up to 2 s when there is no backoff (the neighbor closed on purpose, or we were the peripheral). Not fixed: needs device numbers from `linkUps` first.
- 2026-12-04: after a failed write (`WriteResult.Failed`) the link manager drops the link but does not disconnect the radio. Read in code, not reproduced.
