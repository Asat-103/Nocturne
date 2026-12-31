#!/usr/bin/env bash
set -euo pipefail
# Exact pure-JVM comparison against the frozen Alpha05 derived profiles/layouts.
# Usage: check-logo-profile-parity.sh ALPHA05_ANDROID_DIR [CANDIDATE_ANDROID_DIR] [OUT]
BASE=$(realpath "$1")
NEW=$(realpath "${2:-$(dirname "$0")/..}")
OUT=$(realpath -m "${3:-/tmp/nocturne-logo-parity}")
KOTLINC="${KOTLINC:-kotlinc}"; JAVAC="${JAVAC:-javac}"; JAVA="${JAVA:-java}"
STDLIB="$(dirname "$(command -v "$KOTLINC" || realpath "$KOTLINC")")/../lib/kotlin-stdlib.jar"
mkdir -p "$OUT"; OUT=$(mktemp -d "$OUT/run.XXXXXXXX"); mkdir -p "$OUT"/{old,new}
S="$BASE/src/com/pocketgrimoire/v2/nativeapp"
NS="$NEW/src/com/pocketgrimoire/v2/nativeapp"
K="$NEW/kotlin/com/pocketgrimoire/v2/nativeapp"
"$JAVAC" --release 17 -d "$OUT/old" "$S"/{SkullLayout,SkullLayoutData,SkullHorizontalGlyphs,SkullArtProfiles,SkullGlyphProfiles,OpticalWordKerning,OpticalLogoComposer}.java "$NEW/qa/LogoProfileParity06.java"
KOTLIN=("$K/LogoProfileData.kt" "$K/LogoProfilePayload.kt"); JAVA_SOURCES=()
for f in SkullLayout OpticalWordKerning OpticalLogoComposer; do
  if [[ -f "$K/$f.kt" ]]; then KOTLIN+=("$K/$f.kt"); else JAVA_SOURCES+=("$NS/$f.java"); fi
done
JAVA_OPTS="${JAVA_OPTS:--Xmx700m -Xms64m}" "$KOTLINC" -jvm-target 17 -api-version 1.8 -d "$OUT/new" "${KOTLIN[@]}" "${JAVA_SOURCES[@]}"
"$JAVAC" --release 17 -cp "$OUT/new:$STDLIB" -d "$OUT/new" "${JAVA_SOURCES[@]}" "$NEW/qa/LogoProfileParity06.java"
"$JAVA" -Xmx600m -cp "$OUT/old" com.pocketgrimoire.v2.nativeapp.LogoProfileParity06 > "$OUT/old.log"
"$JAVA" -Xmx600m -cp "$OUT/new:$STDLIB" com.pocketgrimoire.v2.nativeapp.LogoProfileParity06 > "$OUT/new.log"
cmp "$OUT/old.log" "$OUT/new.log"
cat "$OUT/new.log"
