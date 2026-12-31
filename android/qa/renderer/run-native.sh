#!/usr/bin/env bash
set -euo pipefail
R="$(cd "$(dirname "$0")" && pwd)"
TOP="$(dirname "$(dirname "$R")")"
APP="${NOCTURNE_APP:-$TOP}"
SDK="${ANDROID_SDK_ROOT:-$APP/../android-native-sdk}"
CLASSES="${NOCTURNE_CLASSES:-$APP/out/work/classes}"
APK="${NOCTURNE_RESOURCE_APK:-$APP/out/work/aligned.apk}"
ANDROID="$SDK/platforms/android-35/android.jar"
A14="$R/android-runtime/android-all-instrumented-14-robolectric-10818077-i7.jar"
[[ -f "$R/classpath.txt" && -f "$ANDROID" && -f "$A14" && -f "$APK" && -d "$CLASSES" ]] || { echo "Renderer/dependencies/compiled app/resource APK missing"; exit 2; }
[[ "$#" -gt 0 ]] || { echo "Usage: $(basename "$0") TestSourceName [OtherTestSourceName ...]"; exit 2; }
RUN="${NATIVE_RUN_ID:-manual-$(date +%s)-$$}"
[[ "$RUN" =~ ^[a-zA-Z0-9._-]+$ && "$RUN" != "." && "$RUN" != ".." ]] || exit 2
OUT="$R/runs/$RUN"
mkdir -p "$OUT"/{classes,tmp,screens}
DEPS="$(cat "$R/classpath.txt")"
LIBS="$(find "$APP/libs" -name '*.jar' -print | sort | paste -sd:)"
COMPILER="$ANDROID:$CLASSES:$DEPS:$LIBS"
SOURCES=();TESTS=()
for inpath in "$@";do
 if [[ -f "$inpath" ]];then source="$(realpath "$inpath")"
 elif [[ -f "$APP/qa/${inpath%.java}.java" ]];then source="$APP/qa/${inpath%.java}.java"
 else echo "Missing test source: $inpath";exit 2;fi
 SOURCES+=("$source")
 name="$(basename "$source" .java)"
 package="$(sed -n 's/^package \([a-zA-Z0-9_.]*\);/\1/p' "$source" | head -n1)"
 TESTS+=("${package:+$package.}$name")
done
javac -source 17 -target 17 -classpath "$COMPILER" -d "$OUT/classes" "${SOURCES[@]}"
mkdir -p "$OUT/classes/com/android/tools"
cat > "$OUT/classes/com/android/tools/test_config.properties" <<CFG
android_merged_manifest=$APP/AndroidManifest.xml
android_merged_resources=$APP/res
android_merged_assets=$APP/assets
android_resource_apk=$APK
android_custom_package=com.pocketgrimoire.nativegrimoire
CFG
cd "$APP"
java -Xmx${NATIVE_XMX:-1400m} -Xms128m \
 -Djava.io.tmpdir="$OUT/tmp" -Drobolectric.offline=true \
 -Drobolectric.dependency.dir="$R/android-runtime" -Drobolectric.resourcesMode=binary \
 -Dprobe.output="$OUT/screens" \
 -cp "$OUT/classes:$CLASSES:$DEPS:$LIBS:$A14" org.junit.runner.JUnitCore "${TESTS[@]}" | tee "$OUT/result.log"
