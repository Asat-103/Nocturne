# Nocturne for Android

**9.0.0 Alpha 13** · version code 80130 · Android 8.0 or later · `com.pocketgrimoire.nativegrimoire`

## Build locally

Windows: see [the native Windows build workflow](BUILD-WINDOWS.md).

Use Linux with JDK 21, Kotlin CLI 1.9.24, Android SDK platform 35, Build Tools 35.0.0, Bash, zip, unzip and sha256sum. Add kotlinc to PATH or set KOTLINC to its executable path. Kotlin and Java target JVM 17 and share the bundled Kotlin 1.8 runtime. From this directory, run the commands below with a development key kept outside the checkout. The build creates the key if it does not exist.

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
| [Session](kotlin/com/nocturne/session/) | Pure Kotlin home actions and public game summary |
| [Workspace](kotlin/com/pocketgrimoire/v2/nativeapp/) | Tab mounting, responsive home desk and shared artwork subscriptions |
| [Table geometry](kotlin/com/nocturne/core/TableLayout.kt) | Placement, zoom and manual seats without Android dependencies |
| [Native UI](src/com/pocketgrimoire/v2/nativeapp/) | Android Views, Canvas rendering, game state, script tools and character panels |
| [Towns](src/com/nocturne/towns/) | Local sessions, player connections and transport code |
| [Player client](assets/towns-player/) | Browser interface served to players on the local network |
| [Data](assets/data/) | Role definitions, jinxes and night order |
| [Packs](packs/) | Compressed Android resources, dependencies, artwork, fonts and corresponding source |

The build verifies [pack checksums](packs.sha256) and extracts the archives before compilation. Edit packed files in a separate working copy, then update the archive and checksum together. The build overwrites extracted copies.

## Verification

Run these fast checks from the Android directory with the Kotlin and Java compilers on PATH.

```bash
mkdir -p out/checks
kotlinc -api-version 1.8 kotlin/com/nocturne/session/*.kt qa/SessionSpec.kt -d out/checks/session.jar
kotlin -classpath out/checks/session.jar SessionSpecKt
bash qa/check-core.sh
```

[Upgrade.java](qa/Upgrade.java) exercises a synthetic save on two versions. Run it under Robolectric against 8.5.17 with `-Dfixture.write=true -Dfixture.path=/tmp/nocturne-test.json`, then against V9 with only the same fixture path. It checks startup, a second save and reload, and backup restoration.

[Visual.java](qa/Visual.java) is a Robolectric 4.14.1 test fixture using Android 14 native graphics. It needs the compiled app, Android resource APK, AndroidX test dependencies and a writable `probe.output` directory. It is separate from the production build. The four configurations exercise portrait, landscape, tablet, dark and light layouts at 100–140% app scale. The checks cover the share sheet, increasing token size, board bounds, gesture previews and a simulated unsaved homebrew image. [Regression16.java](qa/Regression16.java) exercises the previous screens and four consecutive rotation taps. The [README screenshots](screens/) are test renders with synthetic seats.

Live catalogue requests, physical-device installation, real hotspot behaviour and the entire range of foldable postures require separate checks. All 181 official character almanacs ship as an offline, revision-attributed private-use snapshot; Settings > Data & backups > Update almanacs refreshes verified pages without deleting the working copy. See `docs/private-official-almanac-manifest.json`. This private snapshot is not a public-distribution licence. V9 remains a Kotlin/Java migration: [migration scope and remaining gates](V9-MIGRATION.md).

[Back to Nocturne](../README.md) · [Towns benchmark](../TOWNS-BENCHMARK.md)

### Private local checkpoint

The private Android source checkpoint includes unpacked runtime assets, verified Alpha 01 resources, and SDK-independent dependency jars. The repository uses checksum-verified packs. The local checkpoint can build without re-fetching those packs using build-local.sh, with the same SDK/Kotlin/JDK prerequisites above and signing key outside the checkout. It contains no signing material. Keep the official almanac snapshot private.

## Alpha 03

New native Kotlin components cover visual momentum, anchored catalogue sorting, grimoire cover artwork and choices, themed reserved panel scrollbars, the compact PDF share summary, corner style and script-logo shimmer. Official almanacs remain fully offline and present shared character reference sections. See V9-MIGRATION.md and KOTLIN-MIGRATION-PLAN.md for measured next slices.

## Alpha 04: native Kotlin migration

State codec/history and preferences/atomic persistence, Homebrew directory models and native controllers, CharacterViewer/reference facts/editorial compositor, script JSON/QR/native export flow and PDF options, token/Info primitive renderers, shared appearance/material/typography/cache/slider/segmented controls, and durable Towns file/service/archive/seat order now use Kotlin. The external Java-facing APIs and version-one saves/wire contracts remain compatible during migration.

CI checks the core models, bidirectional Towns persistence against the frozen Java Alpha03 fixture, and compiles the full native app with a disposable CI-only key. No production key or APK is uploaded by CI. Physical Android upgrade and network testing still require real devices.

## Alpha 05

Complete Kotlin GrimoireData, Role/Player/Reminder, setup/catalogue/repository, PDF renderer, character panel, token reveal, portable layout and appearance backup, native picker session, TownAuthority and TownCodec. CI now uses adequate compiler heap and compares the authority and codec against Alpha04. See V9-MIGRATION.md for current scope.

## Alpha 06 Kotlin-first implementation

99 Kotlin production files, 63 Java production files (before final integrated verification): 1,320,306 Kotlin bytes versus 1,125,010 Java bytes, 53.99% Kotlin, or 52.71% with the 66,132-byte generated logo data pack excluded. Kotlin source now includes native board/player/night/info, catalogue/creator/articles/Settings/window, scoped visual controls, and local Town browser/TLS adapters. All old experimental cover preferences migrate to the sole Original subtle Pocket Grimoire leaf pattern; the other art and picker are removed. Provenance in ASSET-PROVENANCE.md.


## Alpha 07

The production source now consists of 80.19% Kotlin by lines and 63.78% by bytes after excluding the compact generated logo profile payload (source counts before final build corrections). This is a real migration of optical title geometry, Wiki parsing, local authenticated TLS and Android Wi-Fi lifecycle, shared Home grid/navigation, and grimoire controls. The remaining Java Activity and catalogue/controller responsibilities are not counted as migrated. The new launch and UI flows preserve the package, offline assets, physical-game behavior and older backups.

See Alpha07 regression fixtures in qa. Actual Android physical startup and motion still require handset measurement.
