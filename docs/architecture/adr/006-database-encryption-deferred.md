# ADR-006: Database encryption, deferred

Status: Accepted (deferral is a fixed decision) · timing **Decided** by the developer: M11, before the beta · 2026-11-27

## Context
Fixed: plain SQLDelight now (template driver); encryption after the BLE mesh is stable; the driver is created
behind one interface in `:core:database` so that a switch to `io.github.yet300:sqlcipher-driver` changes one
place. **Rule: the app is not released to real users before encryption is on.**

## Decision (fixed part)
- `DatabaseDriverFactory.create(key: DatabaseKey?)` (§2.7) replaces the template's `SqlDriverFactory`.
  Android and native implementations are the only code that names a driver class.
- Secrets never go into the database in this phase (keys stay in KeyVault), so the later migration does not
  move secrets.

## Migration plan (plaintext → SQLCipher)
| Step | Action | Rollback |
|---|---|---|
| 1 | Key source: 32 random bytes from `SecureRandom`, stored in KeyVault (`AfterFirstUnlockThisDeviceOnly`), used as a raw key `x'…'` (no PBKDF2 on every open) | key unused until step 5 |
| 2 | Write `migrate.marker`; open plaintext DB with the SQLCipher driver and no key | delete marker |
| 3 | `ATTACH 'app.enc.db' AS enc KEY "x'…'"; SELECT sqlcipher_export('enc'); PRAGMA enc.user_version = <v>; DETACH` | delete `app.enc.db` |
| 4 | Verify: open `app.enc.db` with key; `PRAGMA cipher_version` non-empty; `PRAGMA integrity_check` = ok; row counts per table equal | delete `app.enc.db`, keep plaintext |
| 5 | Atomic rename: `app.db` → `app.plain.bak`, `app.enc.db` → `app.db` | rename back |
| 6 | Next successful open: delete `app.plain.bak` (and its -wal/-shm), remove marker | — |

The migration runs at launch, before the runtime starts, and resumes from the marker after a kill. Order of
work: M11, after wipe (M9), before the first beta.

## Known trap (record only, no change in this phase)
The template links the system SQLite: `linkerOpts("-lsqlite3")` in
`build-logic/convention/.../SqlDelightConventionPlugin.kt` and `OTHER_LDFLAGS = $(inherited) -lsqlite3` in
`app/iosApp/Configuration/Config.xcconfig`. With SQLCipher also linked, the `sqlite3_*` symbols can resolve to
the system library; `PRAGMA key` is then a silent no-op and the database stays **unencrypted on iOS**.
At M11: remove both flags, link SQLCipher only, and refuse to open the database when `PRAGMA cipher_version`
returns nothing (runtime check + test that the file header is not `SQLite format 3`).

## Timing options (decided: A)
| Option | Pros | Cons |
|---|---|---|
| A. M11, after the mesh is stable, before beta (recommended) | mesh work is not slowed by cipher issues; one migration path tested on real data | test phones hold plaintext until M11 |
| B. Now (M1) | no plaintext phase; no migration needed | fixed decision says deferred; driver issues mix with mesh bring-up |
| C. After beta | — | violates the release rule; not allowed |

## Consequences
Plaintext test databases on development phones; the risk is listed in [11-risks.md](../11-risks.md) #7.
Flash storage cannot be securely overwritten: deleting `app.plain.bak` is best effort.
