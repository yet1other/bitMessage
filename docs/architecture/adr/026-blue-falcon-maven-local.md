# ADR-026: Blue Falcon from mavenLocal while the fork is on AGP 8

Status: **Superseded** (2026-11-27): Blue Falcon 3.8.0 is on Maven Central and contains the fork commit `f3d4d64`
(plus #339). The catalog pins `blueFalcon = "3.8.0"`; the mavenLocal repository, `scripts/blue-falcon-local.sh` and
the CI fork steps are removed. Was: **Decided** by the developer (M1, 2026-11-27), changing the development setup
of [ADR-003](003-blue-falcon.md).

## Context
ADR-003 fixes a composite build (`includeBuild("../blue-falcon/library")`) during development. In M1 the
composite build fails for Android: the fork (`master`, `f3d4d64`) builds with AGP 8.2.2 and this app with
AGP 9.5.2, and Gradle refuses the build ("Using multiple versions of the Android Gradle plugin(8.2.2, 9.5.2)
in the same build is not allowed"; no switch turns the check off). The iOS half of the composite build works.
A Blue Falcon change was not allowed without asking.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Publish the unchanged fork to mavenLocal, consume it from there (chosen) | no Blue Falcon change; the exact fork commit; one command | not a live composite build: a fork change needs a re-publish; CI must publish too |
| B. Move the fork to AGP 9 | composite build works on both platforms | a Blue Falcon change (build, maybe the KMP Android plugin); upstream PR |
| C. Published 3.7.17 from Maven Central | nothing local | lacks #330, #338, #340 (L2CAP); not the fork |

## Decision
A. `scripts/blue-falcon-local.sh` publishes the Android and iOS publications of `core`, `peripheral`,
`engines:android` and `engines:ios` with the version `<fork version>-<short commit>` (set with `-P`, no file of
the fork changes), so it never collides with a Central release. `settings.gradle.kts` takes the
`dev.bluefalcon` group only from mavenLocal (`exclusiveContent`); `libs.versions.toml` pins
`blueFalcon = "3.7.17-f3d4d64"`.

## Consequences
- After a fork update: run the script, put the printed version in the catalog.
- CI checks out the fork at the pinned commit and runs the script before the build.
- Back to the composite build (ADR-003) once the fork builds with AGP 9; before beta a published release, as ADR-003 says.
