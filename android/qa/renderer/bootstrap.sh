#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$HERE/android-runtime"
for v in 14-robolectric-10818077-i7 15-robolectric-12650502-i7; do
  dest="$HERE/android-runtime/android-all-instrumented-$v.jar"
  expected="$(awk -v file="android-runtime/android-all-instrumented-$v.jar" '$2==file {print $1}' "$HERE/runtime.sha256")"
  [[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "Missing pinned hash for $v"; exit 2; }
  if [[ ! -f "$dest" ]] || [[ "$(sha256sum "$dest" | cut -d' ' -f1)" != "$expected" ]]; then
    downloaded=false
    for mirror in https://repo.maven.apache.org/maven2 https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2; do
      echo "Downloading pinned renderer $v from $mirror"
      if curl -fsSL --connect-timeout 12 --max-time 110 --speed-time 20 --speed-limit 10240 "$mirror/org/robolectric/android-all-instrumented/$v/android-all-instrumented-$v.jar" -o "$dest.part" && [[ "$(sha256sum "$dest.part" | cut -d' ' -f1)" == "$expected" ]]; then
        mv "$dest.part" "$dest"
        downloaded=true
        break
      fi
    done
    [[ "$downloaded" == true ]] || { echo "Could not download pinned Android renderer $v"; exit 2; }
  fi
done
python3 "$HERE/resolve.py"
(cd "$HERE" && sha256sum -c runtime.sha256)
