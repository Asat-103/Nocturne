#!/usr/bin/env bash
set -euo pipefail
# Usage: check-towns-persistence.sh ORIGINAL_ANDROID_DIR [KOTLIN_OVERLAY_ANDROID_DIR] [OUT]
BASE=$(realpath "$1")
NEW=$(realpath "${2:-$(dirname "$0")/..}")
OUT=$(realpath -m "${3:-/tmp/nocturne-towns-cross-version}")
JAVAC="${JAVAC:-javac}"
JAVA="${JAVA:-java}"
KOTLINC="${KOTLINC:-kotlinc}"
KOTLIN_DIR="$(dirname "$(command -v "$KOTLINC" || realpath "$KOTLINC")")"
STDLIB="$KOTLIN_DIR/../lib/kotlin-stdlib.jar"
S="$BASE/src/com/nocturne/towns"
K="$NEW/kotlin/com/nocturne/towns"
mkdir -p "$OUT"
OUT="$(mktemp -d "$OUT/run.XXXXXXXX")"
mkdir -p "$OUT"/{common,old,new,old-to-new,new-to-old}
"$JAVAC" --release 17 -d "$OUT/common" "$S"/{TownProtocol,TownCodec,TownAuthority}.java
"$JAVAC" --release 17 -cp "$OUT/common" -d "$OUT/old" "$S"/{AtomicTownFile,DurableTownService,CompletedGameStore,SocialArchiveStore,TownSeatOrder}.java "$NEW/qa/TownsPersistenceParity.java"
"$KOTLINC" -jvm-target 17 -api-version 1.8 -classpath "$OUT/common" -d "$OUT/new" "$K"/{AtomicTownFile,DurableTownService,CompletedGameStore,SocialArchiveStore,TownSeatOrder}.kt
"$JAVAC" --release 17 -cp "$OUT/common:$OUT/new:$STDLIB" -d "$OUT/new" "$NEW/qa/TownsPersistenceParity.java"
OLD="$OUT/common:$OUT/old"; NEW_CP="$OUT/common:$OUT/new:$STDLIB"
"$JAVA" -cp "$OLD" com.nocturne.towns.TownsPersistenceParity write "$OUT/old-to-new"
"$JAVA" -cp "$NEW_CP" com.nocturne.towns.TownsPersistenceParity resume "$OUT/old-to-new"
"$JAVA" -cp "$NEW_CP" com.nocturne.towns.TownsPersistenceParity write "$OUT/new-to-old"
"$JAVA" -cp "$OLD" com.nocturne.towns.TownsPersistenceParity resume "$OUT/new-to-old"
