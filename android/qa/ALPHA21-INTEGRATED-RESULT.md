# Alpha21 integrated verification

- Android package `com.pocketgrimoire.nativegrimoire`, version 9.0.0-alpha21 (80138), min SDK 26; signed APK 29,278,556 bytes. SHA-256 `fac0a6cc3066ba884e604219bfafd5018bcec603c9b84c90c78c03cb36377fc4`; signature matches Alpha20 and ZIP CRC verified.
- Windows JDK22 exact production Kotlin build. All handwritten Android production code is Kotlin.
- 55 passing native Grimoire renderer tests: radial shortcuts, traveller art and metadata, pull stacks, gutter, cover/clipping, reminder tray, arrangement, More, night and player controls.
- Appearance/catalogue/reference run: 67 of 75 passed initially, eight inherited Visual cases failed because they manually set token sizes while automatic sizing was enabled. The corrected test disables automatic sizing explicitly; all 12 rerun cases passed, including the eight original failures. This is a fixture-only correction; APK bytes did not change. Total 130 initial test invocations verified passing across the two suites and rerun.
- 2,430 Android-independent anchored radial cases across nine positions, three densities, six panes and varied token radius/options.
- 181 offline almanacs parser-verified; source revision/rollback/corruption checks passed. Fourteen renderer exports refreshed and visually reviewed.
- Tested renderer phone/tablet portrait/landscape, including 320dp compact, 411dp phone, 640dp landscape, 1000dp wide. Actual device frame timing, IME, foldable hinges and multi-phone radio behavior need physical verification. No new wiki illustration packs were bundled; existing rights question remains.
