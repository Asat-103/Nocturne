# Nocturne development

Nocturne is Android-first and Android-only for the foreseeable future. Other devices can use the local guest browser. The native Android app is maintained in the `v9/rebuild` branch. The
`main` branch is the last V8 line. Use ordinary version control: make small
reviewable commits, keep release tags immutable, and do not overwrite another
developer's edits. Source checkpoints and APKs belong in release archives, not committed binary build output. Signing keys, credentials and private game data never belong in the public repository.

## Build

- Java 21 JDK (JDK, not only JRE), Kotlin CLI 1.9.24, SDK Platform 35, Android
  Build Tools 35.0.0; Android minimum SDK 26. The application uses native
  Android Views and Canvas. Browser guest assets are intentional and local.
- In the Git checkout, `android/build.sh` verifies the committed
  `packs.sha256` manifest and unpacks the eleven dependency/asset archives,
  compiles Kotlin and Java, links resources, and signs the APK.
  From the repository root use `bash android/build.sh android/out/Nocturne.apk`.
  The complete private source-checkpoint ZIP includes the unpacked
  `libs/`, `assets/`, and the alternate `android/build-local.sh`; this is
  a recovery package, not another working checkout. In that extracted
  checkpoint only, `bash build-local.sh out/Nocturne.apk` from its Android
  directory skips unpacking and builds the same source.
- Set `ANDROID_SDK_ROOT`, `KOTLINC`, `JAVA_OPTS` (2.8 GiB heap if available),
  `GRIMOIRE_SIGNING_KEY`, `GRIMOIRE_KS_PASS` and `GRIMOIRE_KEY_PASS` in a
  private shell environment before invoking the chosen build script.
  Do not put credentials, signing keys, private backups, game state or
  personal information in Git. Use the existing private key to preserve the
  installed application's identity. Confirm the certificate after signing.
- The Windows developer can run the Bash recipe in WSL with a local SDK/JDK,
  or use an equivalent clean Linux build/CI. Keep unpacked toolchains outside
  the Git working tree. GitHub CI builds with an ephemeral test identity,
  not the private update certificate.

## Architecture

`android/kotlin/com/pocketgrimoire/v2/nativeapp` contains the active Kotlin
models, renderers, controllers and shared design primitives. The remaining
native Java files are under `android/src/com/pocketgrimoire/v2/nativeapp`.
`MainActivity` remains the Android framework host, with retained navigation,
lifecycle, sheet and Grimoire controllers now in Kotlin. Some native UI glue
and Town interfaces remain in Java, including the pinned SimpleX JNI declaration.
Changes to these boundaries need cross-screen regression coverage. Do not
create a second version of shared buttons, tokens, logos or character views.
Extract a real feature with equivalent behavior when migrating Java to Kotlin;
measure production source **bytes**, excluding generated logo profile data and
QA fixtures, not filename counts. Run `python android/qa/kotlin-source-share.py --require-95`
to check the Alpha 18 threshold with normalized line endings.

`GrimoireData` and its persistence helpers own saved games, roles and user
preferences. `RoleRepository` shares artwork. `OfficialReleaseCatalog` and
`OfficialContentUpdates` validate additive official publisher updates; saved
rules and custom scripts remain usable offline. `SetupPolicy` owns supported
setup modifiers and constrained bag generation. Unrecognized or ambiguous
new rules require Storyteller review, not invented automation.

`AdaptiveWindow`, `AdaptiveGrimLayout` and `GameDesk` handle compact,
landscape, portrait tablet and foldable layouts. Covering the physical board
is distinct from closing private inspect panels. `PlayerPanelController`,
`TokenStudio` and layout editors share the native controls. `ScriptCatalogue`,
`CharactersUi`, `NativeCatalogueExplorer` and the shared roster views own
discovery and reference screens. `ScriptIdentity` and the Kotlin optical
pipeline are the single source of generated script artwork.

`android/kotlin/com/nocturne/towns` contains the local authority, protocol
codec, durable service and HTTP guest host; browser JS/CSS/HTML are in
`android/assets/towns-player`. Guests never receive the private role bag.
Gardener mode reserves assignments on the host, preserves the same concealed
public slots, and issues each player's shown role exactly once, with the
same seven-second limit and no replay. Prior private archives remain private.

## Release gates

1. Build once from the final integrated source and verify package, version code,
   signing certificate, APK SHA-256 and resource integrity.
2. Run the native renderer regressions against matching classes/resources and
   real localhost Towns authority/HTTP fixtures. Cover phones, portrait and
   landscape tablets, compact landscape, and separating hinges. Native host
   rendering is not proof of physical-device frame rate or radio reliability.
3. Record test results, limits, APK size, source byte counts and changes in
   `android/qa` / release documentation. Preserve in-place update compatibility.
4. Commit source to the development branch and create an immutable version tag
   after verification, then retain the signed APK in the local versioned
   release folder and the matching GitHub prerelease. Maintain one local Git
   checkout, not duplicate working trees. If developing from a temporary
   computer, keep a complete private checkpoint before teardown.
5. Refresh every README app screenshot and native renderer showcase from the
   final build for each version. Run `python android/qa/renderer/run-windows.py
   ReadmeScreenshotsSpec LogoShowcaseSpec` on Windows (or the native renderer
   equivalent), inspect the actual captures, and replace the stable assets
   referenced under `android/screens/`. Preserve the README layout, user copy
   and custom download-button artwork. Use synthetic game fixtures, never a
   user's active game, private roles, or personal device data. Update the
   download link only after the matching APK is published.
6. Public distribution is separate: audit artwork, content provenance and
   licensing before changing visibility or distributing outside private testing.

Use `android/qa/check-setup08.sh` for the pure setup planner. For reproducible native renderer setup, run `bash android/qa/renderer/bootstrap.sh` once (downloads test-only dependencies), then `bash android/qa/renderer/run-native.sh TestClassName` with SDK configured and a matching compiled build. Do not commit the downloaded jars or test outputs. The QA
classes cover actual Android/native and local-authority regressions. Inspect
the previous `android/qa/ALPHA*-INTEGRATED-RESULT.txt` reports for scope;
do not mistake synthetic tests for a physical tablet, iPhone Safari or
multi-device RF playtest.
