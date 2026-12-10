# Review: V-RUN1 device-test scripts for the M2 rerun

- Date: 2026-12-10
- Reviewer: reviewer
- Base: 4989366
- Change: uncommitted, in `.claude/worktrees/agent-acfa9d4bfe50f1859` (validation-engineer). It covers:
  - dt.sh, run.sh, manual.sh, report.py, selfcheck.py and validation.md;
  - two new files: `scrub-check.py` and `throughput-texts.py`.
- Plan: `docs/drafts/m2-rerun-plan.md`.

## Evidence
- `selfcheck.py`: 56 of 56 pass. The old forced-D6 COUNTS and priority checks are still there and unchanged; the
  only removed line in selfcheck.py is a docstring line.
- `ownership.py diff validation-engineer 4989366`: no file outside the area.
- I ran `scrub-check.py` on a probe file in the scratchpad (finding 1).
- Worktree unchanged: the checksums match, and I removed the `__pycache__` that the selfcheck run created.

## Answers

### 1. Secrets: OK
- `dt.sh install --release` reads KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD only through
  `${!v:-}`, under `set -euo pipefail`.
  - It names only the missing variables, never their values.
  - It checks them before any build, and checks that KEYSTORE_PATH is a file.
  - The values reach Gradle only through the environment (`System.getenv` in app/androidApp/build.gradle.kts:47-52),
    and the Gradle run is quiet.
- `install -r` sends its output to /dev/null.
- An unsigned APK is named `*-release-unsigned.apk`, which does not match `*-release.apk`, so it is never installed
  by mistake.
- TEAM_ID goes to `xcodebuild` as an argument with `-quiet`, as the Debug path already did. It is not echoed.
- Everything the script creates is under `build/`, which `.gitignore` covers (`**/build/`). `throughput-texts.py`
  writes there by default.
- The iOS Release configuration builds without debug tools: the Xcode build phase passes
  `-Pbitmessage.debugTools=true` only for Debug, and Gradle refuses that flag for Release.

### 2. Privacy: one gap in scrub-check (finding 1); the outputs are clean
- **The GATT allow-list is safe.** It holds only the three fixed `9c3e1a70-...-000{1,2,3}` profile UUIDs, read from
  GattProfile.kt. A peer identifier is a random UUID and cannot equal them. If the file is missing, the allow-list is
  empty, so the check gets stricter, not looser.
- **Hits are masked** to their first 2 characters.
- **The new report.py outputs carry no identifiers.** phases, logs, throughput and dstats print only:
  - numbers;
  - step names;
  - fixed needles;
  - burst tags.
- **`peer=` from older builds:** report.py matches it but never stores or prints it.
- **run.sh's summary line** in events.txt prints only the recovery flag and the dstats fields.

### 3. Correctness against the plan: correct, with two minors
- **Throughput:**
  - kB/s = bytes / (last delivered_at − first sent_at), on the sender's database. Bytes per ms equals decimal kB/s.
  - It is n/a unless all 5 texts of the burst are delivered.
  - p95 is nearest rank, per prefix, so per direction.
  - Finding 3 is a small gap in the p95.
- **Recovery flags:**
  - `phases --flag` measures from the last Mark to the first SessionUp after it, on the Pixel's clock. That is the
    recovery the F, D, R and I bars use (plan :112).
  - `OVER30s` is ≥ 30 s, which matches "under 30 s". `SLOW>15s` is > 15 s.
  - K3/B measures from the Pixel LinkDown (plan :127) and needs `--from linkdown` (finding 4).
- **Reopen gaps:** see finding 2.
- **Link-end counts:** `close link:` and `disconnect (link state machine)` match DefaultLinkManager's Log.d lines
  exactly. Release keeps them in logcat: Kermit has no minimum severity set and release is not minified.
- **Delivery stats:** `dstats` prints the P3 fields in the order the stats file prints them. A missing file gives a
  readable placeholder. run.sh and manual.sh add a line per phone.

## Findings

### 1. Major: scrub-check misses a MAC or UUID that follows a `:` or `-`
- **File and line:** scrub-check.py:28-29. The look-behind `(?<![0-9A-Fa-f:-])` rejects any match that comes right
  after `:` or `-`, not only a match inside a longer hex run.
- **Evidence:** I ran a probe file through the script.
  - Caught: `device=42:2c:...`, a bare UUID, and the 8-16 UDID.
  - Missed: `device:42:2C:2E:34:23:6A`, `id=uuid-8F1C2A3B-1234-4ABC-9DEF-0123456789AB`, and `ruslan's iPhone`
    (lowercase).
- **Why it matters:** this is the last gate before a tracked file (plan §7). `key:value` with no space is a common
  log form.
- **Fix:**
  - Use the look-behind only to stop a longer hex run, for example `(?<![0-9A-Fa-f])(?<![0-9A-Fa-f][:-])`, and do the
    same in the look-ahead.
  - Make the name pattern case-insensitive on the first letter.
- **Test:** selfcheck cases for the three probe lines, which must each give one hit.
- **Minor, same file:** Android's partly masked form `XX:XX:XX:XX:23:6A` still shows 2 octets, and the check does
  not catch it. Consider adding it.

### 2. Minor: REOPEN<2s mixes in the peripheral's fresh sessions
- **File and line:** report.py `link_outcomes`. `no_connect` covers every GattReady without a ConnectStarted, in both
  roles, and the gaps are measured across all of them.
- **What is wrong:** on the Pixel as peripheral, a central reconnecting with its 1 s backoff shows up as a gap of
  under 2 s. The script then marks REOPEN<2s, though no reopen happened.
- **Also:** the damping window runs from a link's end to the next reopen on the same ref, not from one GattReady to
  the next.
- **Fix:** compute the gaps on central-role links only, or print them per role.
- **Test:** a timeline with two peripheral fresh sessions 1.5 s apart must not give REOPEN<2s.

### 3. Minor: p95 leaves out undelivered messages
- **File and line:** report.py `throughput`. `all_acks` holds only delivered messages.
- **What is wrong:** if one of the 15 messages is never delivered, the p95 is taken over 14 values and looks better
  than it should.
- **Fix:** report the p95 as n/a (or with "k of 15") when any message of the direction is undelivered.
- **Related:** `--receiver dup` can only show duplicates that reached the database. The receiver deduplicates by
  message id, so expect 0. Say so in the output.

### 4. Minor: the run.sh summary flag always uses the Mark
- **File and line:** run.sh:138. `phases --flag` uses `auto`, which means the Mark whenever one exists.
- **What is wrong:** K3 and B measure from the Pixel LinkDown (plan :127). The flag in events.txt for those runs is
  measured from a different start than their pass rule.
- **Fix:** pass `--from linkdown` for those scenarios, or label the flag "from Mark".

### 5. Note: the plan says the SLOW>15s flag is in `report.py logs`
Plan line 29 says so; the script puts the flag in `phases`, where the stats are. That is the right place. Update the
plan's wording.

## Verdict
**Fix first: finding 1 only, then merge.** scrub-check is the privacy gate for every tracked edit in this rerun, so
it must catch the `:`- and `-`-prefixed forms before any results are written.
- Findings 2-4 can land with that fix, or be noted in the results doc.
- Secrets handling, the release path, throughput, the recovery flag, the link-end counts, the delivery stats and the
  existing verdicts are correct.

## Re-review 1 (2026-12-10)

Scope: the fixes for findings 1-4, in the same worktree (uncommitted, base 4989366). I ran selfcheck and my own
probe lines. The worktree is unchanged: the checksums match, and I removed `__pycache__`.

### Evidence
- `selfcheck.py`: 62 of 62 pass.
- **My scrub-check probe.** I ran 13 lines with SCRUB_EXTRA, IOS_UDID and ANDROID_SERIAL unset. The script exits 1
  with 7 hits, each masked.
  - **Caught (hits):**
    - `device:42:2C:2E:34:23:6A`;
    - `id=uuid-<UUID>`;
    - `ruslan's iPhone`;
    - `XX:XX:XX:XX:23:6A` (as `maskedmac`);
    - `addr=aa-bb-cc-dd-ee-ff;`;
    - `[<UUID>]`;
    - `Ruslan’s MacBook` (curly apostrophe).
  - **Not flagged, as intended:**
    - `XX:XX:XX:XX:XX:XX`;
    - a logcat timestamp `12:34:56.789`;
    - commit hashes;
    - our GATT service UUID;
    - "Pixel 6a and iPhone 16 Pro";
    - an ISO date and time.

### Findings
- **1. Fixed.** The look-arounds now block only a longer hex run.
  - The `maskedmac` kind catches Android's partly masked form, but not a fully masked one.
  - The name pattern now accepts a lowercase first letter.
- **2. Fixed, and the kept gap definition is acceptable.**
  - **What changed:** gaps are computed per role. Only the central's gaps are checked against REOPEN<2s; the
    peripheral's are printed but not checked.
  - **The definition:** a gap is still GattReady to GattReady, not link end to the next reopen. The earlier link
    ends after its own GattReady, so this gap is always at least the end-to-reopen gap.
  - **What that means:**
    - REOPEN<2s gives no false alarm: a hit is surely inside the damping window.
    - It can miss one: a long-lived link that ends and is reopened within 2 s gives a long gap.
  - **Why that is fine:**
    - The flag is a pointer to the radio engineer, not a pass rule.
    - The damping itself is covered by the R5 host tests (R5-6/R5-7).
  - **For the results doc:** "no REOPEN<2s" is not proof that the damping held. The code comment already says this.
    The results doc should not claim more.
- **3. Fixed.** p95 and max are n/a, with "k of n delivered", unless every expected message of the direction was
  delivered.
- **4. Fixed.** run.sh sets `FROM=linkdown` for K and B and `mark` otherwise. Both the Pixel phases block and the
  events.txt flag use it.
- **5. Fixed** in the plan on main (by the lead).

### Verdict
**Merge.** No findings remain open.
