# Nocturne for Android

**8.5.17 beta** · version code 80117 · Android 8.0 or later · `com.pocketgrimoire.nativegrimoire`

## Build locally

Use Linux with JDK 21, Android SDK platform 35, Build Tools 35.0.0, Bash, zip, unzip and sha256sum. The compiler targets Java 17. From this directory, run the commands below with a development key kept outside the checkout. The build creates the key if it does not exist.

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export GRIMOIRE_SIGNING_KEY="$HOME/.nocturne-dev.jks"
read -rsp 'Development keystore password ' GRIMOIRE_KS_PASS
echo
export GRIMOIRE_KS_PASS GRIMOIRE_KEY_PASS="$GRIMOIRE_KS_PASS"
bash build.sh "$PWD/out/Nocturne.apk"
unset GRIMOIRE_KS_PASS GRIMOIRE_KEY_PASS
```

A development key cannot update an existing installation signed with the original key. Use a separate Android device or emulator for development. Keep the original installation and its data intact.

## Project map

| Location | Purpose |
| --- | --- |
| [Native UI](src/com/pocketgrimoire/v2/nativeapp/) | Android Views, Canvas rendering, game state, script tools and character panels |
| [Towns](src/com/nocturne/towns/) | Local sessions, player connections and transport code |
| [Player client](assets/towns-player/) | Browser interface served to players on the local network |
| [Data](assets/data/) | Role definitions, jinxes and night order |
| [Packs](packs/) | Compressed Android resources, dependencies, artwork, fonts and corresponding source |

The build verifies [pack checksums](packs.sha256) and extracts the archives before compilation. Edit packed files in a separate working copy, then update the archive and checksum together. The build overwrites extracted copies.

## Verification

[Visual.java](qa/Visual.java) is a Robolectric 4.14.1 test fixture using Android 14 native graphics. It needs the compiled app, Android resource APK, AndroidX test dependencies and a writable `probe.output` directory. It is separate from the production build. The four configurations exercise portrait, landscape, tablet, dark and light layouts at 100–140% app scale. The checks cover the share sheet, increasing token size, board bounds, gesture previews and a simulated unsaved homebrew image. [Regression16.java](qa/Regression16.java) exercises the previous screens and four consecutive rotation taps. The [README screenshots](screens/) are test renders with synthetic seats.

Live catalogue requests, physical-device installation, real hotspot behaviour and the entire range of foldable postures require separate checks. Official almanacs still use the in-app download and cache.

[Back to Nocturne](../README.md) · [Towns benchmark](../TOWNS-BENCHMARK.md)
