#!/usr/bin/env bash
set -euo pipefail
# Usage: check-towns-authority-parity.sh ALPHA04_ANDROID_DIR CURRENT_ANDROID_DIR [OUT]
BASE=$(realpath "$1")
NEW=$(realpath "$2")
OUT=$(realpath -m "${3:-/tmp/nocturne-towns-authority-parity}")
JAVAC="${JAVAC:-javac}"; JAVA="${JAVA:-java}"; KOTLINC="${KOTLINC:-kotlinc}"
STDLIB="$(dirname "$(command -v "$KOTLINC" || realpath "$KOTLINC")")/../lib/kotlin-stdlib.jar"
S="$BASE/src/com/nocturne/towns"; K="$BASE/kotlin/com/nocturne/towns"; N="$NEW/kotlin/com/nocturne/towns"; NS="$NEW/src/com/nocturne/towns"
mkdir -p "$OUT"; OUT="$(mktemp -d "$OUT/run.XXXXXXXX")"; mkdir -p "$OUT"/{protocol,new-protocol,java-authority,old,new,old-to-new,new-to-old}
# The old runtime must retain its historical Java ABI; the current runtime
# must compile against its own protocol (including Alpha08 gardener commands).
"$JAVAC" --release 17 -d "$OUT/protocol" "$S/TownProtocol.java"
"$KOTLINC" -jvm-target 17 -api-version 1.8 -classpath "$STDLIB" -d "$OUT/new-protocol" "$N/TownProtocol.kt"
"$JAVAC" --release 17 -cp "$OUT/protocol" -d "$OUT/java-authority" "$S/"{TownAuthority,TownCodec}.java
PERSISTENCE=("$K/"{AtomicTownFile,DurableTownService,CompletedGameStore,SocialArchiveStore,TownSeatOrder}.kt)
NEW_PERSISTENCE=("$N/"{AtomicTownFile,DurableTownService,CompletedGameStore,SocialArchiveStore,TownSeatOrder}.kt)
"$KOTLINC" -jvm-target 17 -api-version 1.8 -classpath "$OUT/protocol:$OUT/java-authority" -d "$OUT/old" "${PERSISTENCE[@]}"
"$KOTLINC" -jvm-target 17 -api-version 1.8 -classpath "$OUT/new-protocol" -Xfriend-paths="$OUT/new-protocol" -d "$OUT/new" "${NEW_PERSISTENCE[@]}" "$N/"{TownAuthority,TownCodec}.kt
OLD="$OUT/protocol:$OUT/java-authority:$OUT/old:$STDLIB"; NEW_CP="$OUT/new-protocol:$OUT/new:$STDLIB"
for mode in old new;do
  if [[ "$mode" == old ]];then CP="$OLD";else CP="$NEW_CP";fi
  "$JAVAC" --release 17 -cp "$CP" -d "$OUT/$mode" "$BASE/qa/TownsPersistenceParity.java" "$NEW/qa/TownsCodecParity.java" "$NEW/qa/TownsAuthorityParity.java"
  "$JAVA" -cp "$CP" com.nocturne.towns.TownsCodecParity | tee "$OUT/$mode.codec"
  "$JAVA" -cp "$CP" com.nocturne.towns.TownsAuthorityParity
done
cmp "$OUT/old.codec" "$OUT/new.codec"
"$JAVA" -cp "$OLD" com.nocturne.towns.TownsPersistenceParity write "$OUT/old-to-new"
"$JAVA" -cp "$NEW_CP" com.nocturne.towns.TownsPersistenceParity resume "$OUT/old-to-new"
"$JAVA" -cp "$NEW_CP" com.nocturne.towns.TownsPersistenceParity write "$OUT/new-to-old"
"$JAVA" -cp "$OLD" com.nocturne.towns.TownsPersistenceParity resume "$OUT/new-to-old"

"$JAVAC" --release 17 -cp "$NEW_CP" -d "$OUT/new" "$NEW/qa/GardenedAuthority08.java"
"$JAVA" -cp "$NEW_CP" com.nocturne.towns.GardenedAuthority08
