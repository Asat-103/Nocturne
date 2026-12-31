# Alpha16 migration checkpoint

## Verified source (3d0b3ac)
- Production language mix on the Windows checkout: 167 Kotlin files, 24 Java files, 76.13% Kotlin by source bytes. Starting point Alpha15: 146 Kotlin files, 40 Java files, 69.17% Kotlin.
- This is a development checkpoint, not a released APK or completion of the 90% migration goal. The public Alpha15 download remains unchanged.
- Moved complete implementations for draft model, favourite roles, QR artwork, role sampling, fold tracking, official Wiki reader, Homebrew semantic article/store, logo identity and native renderer, script catalogue/export facade, Home scripts, reminder tray, public comments, image cache and game notification.
- MainActivity public/package entry points remain compatible; actual home library, setup warnings, Scripts header and reminder tray logic live in Kotlin controllers.
- The script shimmer is less prominent but still continuous and colour-tinted. Smaller Home manage pencil; optional reverse info-token editor is collapsed by default.
- Tablet More closing shares a single close path and cancels stale height work. More now restores its correct route after configuration changes.
- Logo file-cache eviction sorts immutable timestamp snapshots. An actual emulator crash in the old mutable comparator is prevented; the reported More crash itself could not be reproduced on the host renderer before the close hardening.

## Evidence
- Checkpoint build: signed with the original install certificate; 28,249,979 bytes. This is not release-versioned.
- 42 native script-logo raster hashes matched exactly before and after translation across 7 titles, three sizes, and two themes.
- 181 official semantic almanac hashes matched exactly; 6,912 blocks, 1,412 table cells and 5,439 rich runs.
- Current fitted-roster parity: 12 exact pixel hashes matched the immediate native Java-facade baseline. The historical Alpha06 copied-fixture test expects height 483 and reports 784 on both the pre-migration and migrated code. This is a pre-existing fixture mismatch, not a new migration regression.
- Final checkpoint test groups: 25 catalogue/PDF/current-roster/navigation/core tests and 13 reminder/Homebrew/cache/notification tests passed. 30 official native PDF Picture pages were bit-identical. Offline artwork exact-source fetch remained single, and saved artwork survived a cache-cold restart; all 181 bundled almanacs still worked.
- Earlier checkpoint tests cover 1,344 adaptive geometry cases, repeated More X/tab close on three tablet sizes and interrupted token-scale interaction, the concurrent file-timestamp cache fixture, info editor front/reverse persistence and title shimmer/opacity checks.
- Actual physical camera, foldable hinge, radio and handset frame pacing remain separate checks.

## Continue
- Migrate remaining large native UI/controller blocks in MainActivity and TownsUi, then public catalogue and storage/wire adapters, preserving existing privacy and persistence.
- Keep the SimpleX JNI ABI boundary until real descriptors and native library startup are verified. Do not remove functioning transports or browser JavaScript just to improve the language metric.
- Use byte counts of production source (android/src Java and android/kotlin Kotlin) rather than GitHub language badge or line ratios.
- Do not publish Alpha16 until it has an explicit release version, full regression pass, and signed APK with the existing certificate.
