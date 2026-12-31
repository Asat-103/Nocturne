#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${KOTLINC:=kotlinc}"
KOTLIN_DIR="$(dirname "$(command -v "$KOTLINC" || realpath "$KOTLINC")")"
mkdir -p out/checks
python3 - <<'PY'
import json,base64
def enc(s): return base64.b64encode(s.encode()).decode()
with open('out/checks/roles-setup08.tsv','w') as f:
 for r in json.load(open('assets/data/roles.json')):
  f.write('\t'.join([r['id'],enc(r['name']),r['team'],'1' if r.get('setup') else '0',enc(r.get('ability','')),r['edition']])+'\n')
PY
"$KOTLINC" -jvm-target 17 -api-version 1.8 kotlin/com/pocketgrimoire/v2/nativeapp/SetupBagPlanner.kt kotlin/com/pocketgrimoire/v2/nativeapp/SetupPolicy.kt qa/SetupPolicy08.kt -d out/checks/setup08.jar
"$KOTLIN_DIR/kotlin" -classpath out/checks/setup08.jar com.pocketgrimoire.v2.nativeapp.SetupPolicy08 out/checks/roles-setup08.tsv
