# ADR-007: iOS file protection and backup exclusion

Status: Accepted (fixed decision) · 2026-11-27

## Context
The app writes to the database in the background, also while the screen is locked (relaying, receiving,
acks). Fixed: use `CompleteUntilFirstUserAuthentication` (or `CompleteUnlessOpen`), not `Complete`. Exclude the
database and media from cloud and device backups.

## Options
| Class | Locked-screen writes | Before first unlock | Verdict |
|---|---|---|---|
| `Complete` | **fail** (key evicted ~10 s after lock) | fail | rejected: background receive would fail |
| `CompleteUnlessOpen` | only for files opened before lock | fail | possible, but SQLite opens -wal/-shm/journal files later → fragile |
| `CompleteUntilFirstUserAuthentication` (chosen) | work | fail (handled by runtime `Locked`) | chosen |
| `None` | work | work | rejected: no protection at rest |

Source: <https://developer.apple.com/documentation/foundation/nsfileprotectioncompleteuntilfirstuserauthentication>.

## Decision
- Directories `db/`, `media/`, `partial/`, `avatar/` are created with
  `NSFileProtectionCompleteUntilFirstUserAuthentication`; new files inherit it, including SQLite `-wal`/`-shm`.
- Each directory has `URLResourceValues.isExcludedFromBackup = true` (set again at every launch).
- Android: all four under `noBackupFilesDir`; `android:allowBackup="false"`; data extraction rules exclude
  everything.

## Consequences
- Before the first unlock, opening the DB fails; `DatabaseDriverFactory` returns `ProtectedDataUnavailable`.
- KSafe's DataStore file is outside our control and is in backups (KSafe docs); its keys are ThisDeviceOnly.
