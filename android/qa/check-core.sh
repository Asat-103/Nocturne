#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/checks
: "${KOTLINC:=kotlinc}"
: "${JAVAC:=javac}"
KOTLIN_DIR="$(dirname "$(command -v "$KOTLINC" || realpath "$KOTLINC")")"
KOTLIN_BIN="$KOTLIN_DIR/kotlin"
"$KOTLINC" -jvm-target 17 -api-version 1.8 kotlin/com/nocturne/core/TableLayout.kt kotlin/com/pocketgrimoire/v2/nativeapp/CornerMath.kt kotlin/com/pocketgrimoire/v2/nativeapp/SetupBagPlanner.kt -d out/checks/core.jar
"$JAVAC" -cp "out/checks/core.jar:$KOTLIN_DIR/../lib/kotlin-stdlib.jar" -d out/checks qa/CoreMigrationSpec.java qa/TableSpec.java qa/BoardGeometrySpec.java qa/ArrangementAlpha10Spec.java qa/ArrangementPermutation22Spec.java
"$KOTLIN_BIN" -classpath out/checks/core.jar:out/checks com.pocketgrimoire.v2.nativeapp.CoreMigrationSpec
"$KOTLIN_BIN" -classpath out/checks/core.jar:out/checks TableSpec
"$KOTLIN_BIN" -classpath out/checks/core.jar:out/checks BoardGeometrySpec
"$KOTLIN_BIN" -classpath out/checks/core.jar:out/checks ArrangementAlpha10Spec
"$KOTLIN_BIN" -classpath out/checks/core.jar:out/checks ArrangementPermutation22Spec
