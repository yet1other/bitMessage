<!-- Draft for https://github.com/Reedyuk/blue-falcon/issues. Not posted. -->

# [android] A notification in flight when a central disconnects blocks every later connection from that address

## Summary

On the Android peripheral, if a central disconnects while a notification is accepted but not yet reported sent
(`onNotificationSent`), every later `PeripheralSession.notify` to a central with the **same address** returns
`NotificationResult.Failed(AndroidNotificationCompletionAmbiguousException)`. This includes every new connection
from that address. Only `BlueFalconPeripheral.stop()` clears it (or a late `onNotificationSent` for the old
connection, if it comes within the 10 s deadline). A phone that reconnects keeps its address, so the peripheral
cannot notify it again until the server restarts or the central's private address rotates.

## Cause (3.8.1, `AndroidPeripheralBackend.kt`)

- `pendingNotifications` is keyed by `PeripheralSessionId`, and on Android the session id is the device address
  (`device.toSessionId()`).
- `removeSessionStateLocked` (on `AndroidGattEvent.Disconnected`) deliberately keeps the pending entry: "Retain an
  accepted notification until its ambiguous address-only completion is consumed".
- For a dead connection no `onNotificationSent` arrives, or it arrives after the 10 s `operationTimeout`. When the
  deadline has passed, the `NotificationSent` branch sets `expired = true` and returns without removing the entry.
- The new connection from the same address gets a new `BackendSessionToken`. `notifyPlatformSerialized` then finds
  `pending.token !== sessionTokens[sessionId]` and returns `Failed(AndroidNotificationCompletionAmbiguousException())`
  at once, whether or not the deadline has passed. It does this on every call. Before the deadline, a late
  `onNotificationSent` for the old connection would still remove the entry; after it, nothing does except
  `clearSessionStateLocked` (stop / close).

The exception message already says "stop and start the peripheral to retire the ambiguous native callback lane".
So this may be the intended behavior. If it is, it is not documented on `notify`, and an app cannot see it in
advance.

## Versions

- Blue Falcon 3.8.1 (`blue-falcon-peripheral`, Android backend)
- Peripheral: Pixel 6a, Android 17 (SDK 37). Central: iPhone 16 Pro, iOS 27.2.1 (Blue Falcon engine). Not paired.

## Steps to reproduce

1. Start the peripheral with one notify characteristic `C`.
2. A central connects and subscribes to `C`. Notify in a loop.
3. Kill the central's app (or turn its Bluetooth off) in the middle of the loop, so that one notification is
   accepted and the link drops before `onNotificationSent`.
4. Restart the central's app and connect again from the same device (same address) within a few minutes.
5. When the new session subscribes, call `session.notify(C, value)`.

## Expected

`NotificationResult.Sent` (or `Busy` for a short time). The old connection is gone and its completion cannot
belong to the new one.

## Actual

`NotificationResult.Failed(AndroidNotificationCompletionAmbiguousException)`, on every call and on every new
connection from that address, until `stop()` (or a late callback within 10 s). In our device run the central
reconnected twice from its old address and timed out twice. A third connection, 25 s after the relaunch, worked
because it came from a new address: the iPhone's address changed about 30 s after the relaunch. We observed that
rotation once; we do not know what triggers it or when.

## Proposed fix

One of these:
- When the deadline of a pending notification has passed, remove it (do not only mark it `expired`). Then a late
  `onNotificationSent` for the old connection finds no entry and is dropped. The next `notify` on the new token
  goes ahead.
- Or, on `Connected` for an address whose pending entry belongs to a retired token, wait at most until that
  entry's deadline, then retire the entry. Accept the small risk that a late callback is credited to the new
  connection, or document it.
- At least, document on `PeripheralSession.notify` / `NotificationResult.Failed` that this failure is permanent
  for the address until `stop()`, and give it a public type so an app can recognize it without matching a class
  name.

## Our workaround

When `notify` fails, we hang up that session (`session.disconnect()`). When the failure is this exception, we
also restart the GATT server (`stop()` + `start()`), at most once per 10 s. Because `stop()` does not cancel the
connections of other centrals, we disconnect every Active session first, so they reconnect to the new server.
The central reconnects after its backoff (about 1 s) and gets a clean lane. We recognize the failure by the
simple name of the internal class, or by its message ("retire the ambiguous native callback lane").
