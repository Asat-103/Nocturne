#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root="$(pwd)"
: "${CI_WORK:?CI_WORK must point to a fresh temporary work directory}"
mkdir -p "$CI_WORK"
test ! -e "$CI_WORK/profiles" && test ! -e "$CI_WORK/evidence"
owner="$(id -un)"
# Fail closed if the runner cannot create a network namespace with only loopback.
# Downloads were completed in the separate preparation step. Native workers also
# independently use the syscall loopback-only LD_PRELOAD guard.
sudo -n unshare --net --fork /bin/bash -eu -c '
  /usr/sbin/ip link set lo up
  test "$( /usr/sbin/ip -o link show | wc -l )" -eq 1
  /usr/sbin/ip -o link show lo >/dev/null
  exec /usr/sbin/runuser -u "$1" -- env QA_GAME_FIXTURES="$2/profiles" QA_GAME_LOGS="$2/evidence" QA_CLASSES="$3/adapter-qa/benchmark/classes" timeout --signal=TERM --kill-after=20s 35m python3 "$3/adapter-qa/benchmark/run-three-games.py"
' sh "$owner" "$CI_WORK" "$root" 2>&1 | tee "$CI_WORK/transient-run.log" | awk '
  /^PASS actual native core profile [0-9]+ initialized$/ {print;fflush();next}
  /^PASS game [1-3] (actual full public TB roster pinned|five actual players joined|all five routes ready|actual simultaneous|timed role)/ {print;fflush();next}
  /^COMPLETED [1-3] \/ 3/ {print $1,$2,$3,$4,"complete";fflush();next}
  /^HARD BENCHMARK PASS [0-9]+ checks/ {print;fflush();next}
  /^FAIL actual benchmark/ {print "Benchmark did not complete; see sanitized aggregate result.";fflush();next}
'
