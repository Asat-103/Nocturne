#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; SDK="${ANDROID_SDK_ROOT:-$HERE/../android-native-sdk}"
TOOLS="$SDK/build-tools/35.0.0"; ANDROID="$SDK/platforms/android-35/android.jar"
[[ -f "$ANDROID" && -x "$TOOLS/aapt2" ]] || { echo 'SDK 35 required'; exit 2; }
if [[ -x "$SDK/jdk/bin/javac" ]]; then export PATH="$SDK/jdk/bin:$PATH"; fi
(cd "$HERE" && sha256sum -c packs.sha256 && for pack in packs/*.zip; do unzip -oq "$pack"; done)
APK="$(realpath -m "${1:-$HERE/out/PocketGrimoire-Native.apk}")"
WORK="$HERE/out/work"; rm -rf "$WORK"; mkdir -p "$WORK"/{classes,dex,gen,assets}
cp -a "$HERE/assets/." "$WORK/assets/"
if find "$WORK/assets" -type l | grep -q .; then echo 'Symlinks not allowed'; exit 3; fi
if find "$WORK/assets" -type f ! -path "$WORK/assets/towns-player/index.html" ! -path "$WORK/assets/towns-player/app.js" ! -path "$WORK/assets/towns-player/style.css" ! -path "$WORK/assets/towns-player/night-audio.js" \( -iname '*.html' -o -iname '*.js' -o -iname '*.wasm' -o -iname '*.css' \) | grep -q .; then echo 'Native build cannot contain web app assets'; exit 4; fi
"$TOOLS/aapt2" compile --dir "$HERE/res" -o "$WORK/res.zip"
"$TOOLS/aapt2" link -I "$ANDROID" --manifest "$HERE/AndroidManifest.xml" --extra-packages androidx.core:androidx.window:androidx.lifecycle.runtime -A "$WORK/assets" --java "$WORK/gen" -o "$WORK/unsigned.apk" "$WORK/res.zip"
EXTRA_CP=""; LIB_ARGS=()
if [[ -d "$HERE/libs" ]]; then
  for f in "$HERE"/libs/*.jar; do
    [[ -f "$f" ]] || continue
    EXTRA_CP="$EXTRA_CP:$f"; LIB_ARGS+=("$f")
  done
fi
KOTLINC="${KOTLINC:-$HERE/../kotlinc/bin/kotlinc}"
[[ -x "$KOTLINC" ]] || KOTLINC=kotlinc
# Mixed native sources exceed kotlinc's 256 MiB default heap.
export JAVA_OPTS="${JAVA_OPTS:--Xmx2300m -Xms128m}"
# The generated Android resource class still requires javac. The authored
# source tree is Kotlin-only; allow historical mixed-source checkouts too.
SOURCE_ROOTS=("$HERE/kotlin" "$WORK/gen"); JAVA_ROOTS=("$WORK/gen")
if [[ -d "$HERE/src" ]]; then SOURCE_ROOTS+=("$HERE/src"); JAVA_ROOTS+=("$HERE/src"); fi
mapfile -t SOURCES < <(find "${SOURCE_ROOTS[@]}" \( -name '*.kt' -o -name '*.java' \) -print)
mapfile -t JAVA_SOURCES < <(find "${JAVA_ROOTS[@]}" -name '*.java' -print)
"$KOTLINC" -jvm-target 17 -Xjvm-default=all-compatibility -api-version 1.8 -no-stdlib -no-reflect -classpath "$ANDROID$EXTRA_CP" -d "$WORK/classes" "${SOURCES[@]}"
javac -source 17 -target 17 -classpath "$ANDROID$EXTRA_CP:$WORK/classes" -d "$WORK/classes" "${JAVA_SOURCES[@]}"
python3 "$HERE/qa/check-simplex-jni.py" "$WORK/classes"
jar cf "$WORK/classes.jar" -C "$WORK/classes" .
"$TOOLS/d8" --min-api 26 --lib "$ANDROID" --output "$WORK/dex" "$WORK/classes.jar" "${LIB_ARGS[@]}"
(cd "$WORK/dex" && zip -q -0 "$WORK/unsigned.apk" classes*.dex)
if [[ -d "$HERE/runtime-resources/META-INF/services" ]]; then (cd "$HERE/runtime-resources" && find META-INF/services -type f -print0 | xargs -0 -r zip -q -0 "$WORK/unsigned.apk"); fi
if [[ "${NOCTURNE_INCLUDE_SOCIAL_NATIVE:-0}" == "1" && -d "$HERE/lib" ]]; then (cd "$HERE" && find lib -type f -name "*.so" -print0 | xargs -0 -r zip -q -6 "$WORK/unsigned.apk"); fi
"$TOOLS/zipalign" -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
KEY="${GRIMOIRE_SIGNING_KEY:-$HERE/../pg-native-signing.jks}"
: "${GRIMOIRE_KS_PASS:?Set GRIMOIRE_KS_PASS to the signing keystore password}"
: "${GRIMOIRE_KEY_PASS:?Set GRIMOIRE_KEY_PASS to the signing key password}"
export GRIMOIRE_KS_PASS GRIMOIRE_KEY_PASS
if [[ ! -f "$KEY" ]]; then
  umask 077
  keytool -genkeypair -keystore "$KEY" -storepass:env GRIMOIRE_KS_PASS -keypass:env GRIMOIRE_KEY_PASS -alias grimoire -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Pocket Grimoire Native Private Build"
fi
mkdir -p "$(dirname "$APK")"
"$TOOLS/apksigner" sign --ks "$KEY" --ks-key-alias grimoire --ks-pass env:GRIMOIRE_KS_PASS --key-pass env:GRIMOIRE_KEY_PASS --out "$APK" "$WORK/aligned.apk"
"$TOOLS/apksigner" verify --verbose --print-certs "$APK"
sha256sum "$APK"
