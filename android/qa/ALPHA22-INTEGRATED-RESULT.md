# Alpha22 integrated verification

- Android package `com.pocketgrimoire.nativegrimoire`, version 9.0.0-alpha22 (80139), min SDK 26. Signed APK 29,524,882 bytes, SHA-256 `9ac918c37765bdb721fe24b8423eb6af02570ad1dd135ae62e056250bd94e148`, original signer retained; archive CRC and seven type assets verified.
- All production Android code Kotlin, 0 Java bytes.
- Final native Android renderer: 54 Grimoire/controls/seat insertion/radial/reminders/cover/pull tests passed; 46 catalogue/appearance/character art/reader/Town/tablet/presentation tests passed. Total 100 passed on the exact final build.
- Pure core: 8,640 exact board geometries (174,777 invariants), 5,120 seeded bag cases and 30 setup metadata cases; 25,920 board configurations; 3,840 customized layouts, 3,072 compressed-auto-fit overlap checks, 120 equal-arc checks; 6,624 rotation permutation configurations.
- Prior test run identified the actual clipped chooser gap and two renderer test fixture issues (drawable bounds and legacy decoder alpha); fixes are in the final source/test suites.
- Live HTTPS API returned HTTP 200, 50 rows, 1.43s total in development PC test. Strict certificate verification preserved. Stale exact-query cache and retry tested with injected failures.
- Fourteen exact-build README renderer exports refreshed and visually checked on phone, tablet portrait and landscape, light and dark themes. Physical phone/foldable hardware and touch frame timing, IME, radio/real-device network trust remain separate checks.
- Alpha21 cloud job was cancelled during dependency bootstrap after successful Kotlin build and setup validation; Alpha22 CI now caches pinned renderer dependencies and applies bounded per-mirror timeouts. Independent Alpha22 CI pending.
