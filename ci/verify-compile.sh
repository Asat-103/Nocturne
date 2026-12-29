#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sha256sum -c CI-CONTENTS-SHA256.txt
(cd nocturne-towns && sha256sum -c CI-PRODUCTION-SHA256.txt)
# For this fixture only, compile.py replaces the four endpoints with the locally generated relay identity.
# Do not enable QA_DIAG_SOURCE, since that is a debugging-only code mutation.
unset QA_DIAG_SOURCE QA_FALLBACK QA_FALLBACK_DISTINCT QA_SOURCE QA_CLASSES
python3 adapter-qa/benchmark/compile.py
test -s adapter-qa/benchmark/classes/source-hashes.txt
