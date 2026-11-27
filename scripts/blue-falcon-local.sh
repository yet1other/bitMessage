#!/usr/bin/env bash
# Publishes the Blue Falcon fork (../blue-falcon, unchanged) to mavenLocal for this app (ADR-026).
# A composite build is not possible while the fork uses AGP 8 and this app AGP 9: Gradle refuses two
# AGP versions in one build. The version is "<fork version>-<commit>", so it never collides with a
# release on Maven Central. Only the Android and iOS publications are built.
#
# Usage: scripts/blue-falcon-local.sh [path-to-blue-falcon]   (then put the printed version in libs.versions.toml)
set -euo pipefail

FORK="${1:-$(cd "$(dirname "$0")/../.." && pwd)/blue-falcon}"
cd "$FORK/library"

if [ -n "$(git status --porcelain)" ]; then
  echo "The fork has local changes; commit or stash them first." >&2
  exit 1
fi

BASE="$(grep '^versionCore=' gradle.properties | cut -d= -f2)"
VERSION="$BASE-$(git rev-parse --short HEAD)"

TASKS=()
for module in core peripheral; do
  TASKS+=(":$module:publishKotlinMultiplatformPublicationToMavenLocal"
          ":$module:publishAndroidReleasePublicationToMavenLocal"
          ":$module:publishIosArm64PublicationToMavenLocal"
          ":$module:publishIosSimulatorArm64PublicationToMavenLocal")
done
TASKS+=(":engines:android:publishKotlinMultiplatformPublicationToMavenLocal"
        ":engines:android:publishAndroidReleasePublicationToMavenLocal"
        ":engines:ios:publishKotlinMultiplatformPublicationToMavenLocal"
        ":engines:ios:publishIosArm64PublicationToMavenLocal"
        ":engines:ios:publishIosSimulatorArm64PublicationToMavenLocal")

./gradlew "${TASKS[@]}" \
  -PversionCore="$VERSION" -PversionPeripheral="$VERSION" -PversionEngines="$VERSION" \
  --console=plain

echo "Published dev.bluefalcon:*:$VERSION"
