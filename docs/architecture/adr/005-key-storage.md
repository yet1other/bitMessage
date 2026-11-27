# ADR-005: Identity keys in KSafe + own KeyVault

Status: Accepted (fixed decision) · 2026-11-27

## Context
Fixed: KSafe with a separate store for secrets, plus our own `KeyVault.wipeAll()`. iOS can start the app in the
background before the first unlock; `AfterFirstUnlock` items are unavailable then. The app must handle
"key not available" without data loss.

Facts checked (KSafe README and `docs/SECURITY_MODEL.md`, <https://github.com/ioannisa/KSafe>):
| Fact | Where |
|---|---|
| Separate stores by `KSafe(fileName = "secrets")`; `clearAll()` deletes values and their encryption keys | README "Deleting data" |
| iOS: Keychain items `…ThisDeviceOnly`, default accessible after first unlock; `requireUnlockedDevice = true` binds to the unlocked device | SECURITY_MODEL "iOS", "Locked device" |
| With a locked key, `get()` throws `IllegalStateException`; `getDirect()` and delegates return the **default** | SECURITY_MODEL "Locked device" |
| Android: Keystore (TEE), optional StrongBox via `HARDWARE_ISOLATED` | SECURITY_MODEL "Android" |
| iOS DataStore file is in backups (KSafe does not set the exclusion) | SECURITY_MODEL "iOS" |

Not verified: that `get()` also throws (rather than returning a default) for default-accessibility items
before the first unlock. The device test in M8 checks it.

## Decision
- `KeyVault` wraps one KSafe instance `fileName = "secrets"` with default accessibility (after first unlock,
  this device only). Not `requireUnlockedDevice`: the app must decrypt while the screen is locked.
- Keys are read only with `get()`. Any exception → `KeyVaultResult.Unavailable`. `Absent` only when the read
  succeeded and the entry does not exist. `getDirect()` is banned for secrets (lint rule).
- `createIdentity()` runs only from onboarding after `identity() == Absent` **and** the database has no
  `identity` row.
- `wipeAll()` = `clearAll()` on the secrets store, then on the settings store.

## Consequences
- A background launch before first unlock goes to runtime `Locked` (§3.8); nothing is created or deleted.
- Identity keys do not come back on a different device (ThisDeviceOnly); on the same device after a
  restore they may: recorded as a risk, matches "Your identity is only on this phone. There is no recovery."
