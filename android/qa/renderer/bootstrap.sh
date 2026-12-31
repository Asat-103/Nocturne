#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$HERE/android-runtime"
for v in 14-robolectric-10818077-i7 15-robolectric-12650502-i7; do
  dest="$HERE/android-runtime/android-all-instrumented-$v.jar"
  if [[ ! -f "$dest" ]]; then
    curl -fsSL --retry 2 --max-time 300 "https://repo.maven.apache.org/maven2/org/robolectric/android-all-instrumented/$v/android-all-instrumented-$v.jar" -o "$dest.part"
    mv "$dest.part" "$dest"
  fi
done
python3 "$HERE/resolve.py"
(cd "$HERE" && sha256sum -c runtime.sha256)
