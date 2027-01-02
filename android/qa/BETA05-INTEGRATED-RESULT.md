# Nocturne 9.0.0 Beta 5 verification

## Final build

- Production source: `a8398e87e94a0416a04dfe5d3db3235f50af6802`.
- Signed APK `Nocturne-9.0.0-Beta05.apk`: 29,894,092 bytes, SHA-256 `79be61ba6d2e4daf92fcfa3ae04fa04c90c4010269ed969020a7469e1d4fb880`, package `com.pocketgrimoire.nativegrimoire`, 9.0.0-beta5 / versionCode 80152, original signer SHA-256 `ec53113257be0cdfaea89f3ef10d172776bf6021274d4e0c103b9bf63930dd94`, APK v2/v3 verification and ZIP CRC passed. 100% handwritten production Kotlin.
- Final matching native renderer: **52/52 passed**, including SetupShare07, SharePanelVisual, PdfReferences20Spec, Beta3HomeDragSpec, CatalogueMomentumSpec, TownAppearanceSpec, TownsAdaptiveAlpha15Spec, TownGameDrawControllerSpec, Visual, ReadmeScreenshotsSpec and LogoShowcaseSpec. Local run `20270102-211307-32920`. Initial candidate caught intrinsic glyph bounds overriding the intended JSON icon size, old Town layout assertions and an unavailable host PdfDocument encoder; corrected glyph sizing/accessibility, adapted test assertions to intended divided layout, and tested real PDFs on-device instead of pretending the host encoder rendered them.
- Independent [GitHub Actions run 53319189035](https://github.com/Asat-103/Nocturne/actions/runs/53319189035) on exact production source. First candidate compile and setup checks succeeded; two older Town layout assertions needed the new divider structure. Final run pending at local report preparation.

## Exported files and installed Android test

- Installed first signed candidate over Alpha 15 on disposable read-only Medium Tablet AVD (Android 36), then updated to final signed candidate; compact phone viewport 411 x 820 dp (822 x 1640 px @ 320 dpi). Actual app data restored; no duplicate package.
- Entered Scripts > Saved > Share Trouble Brewing. The actual Android PDF chooser exported a default digital **2-page A4** file, 2,042,352 bytes. Expanded Export Options, selected Print and both detailed Night Order toggles; actual chooser exported a **4-page A4** file, 2,078,309 bytes. Both final PDFs opened via Poppler. All 2+4 rendered pages were pixel-identical to visually inspected first-candidate pages. First Night is upright on the left; Other Nights upright on the right digitally, inverted bottom-right on print. Nocturne footer present.
- Switched to PNG retaining Print and both Night Order toggles. Actual chooser produced four 1488 x 2105 PNG files, all byte-identical between candidate and final build. Reviewed the generated pages and PDF/PNG interface. No crash for Nocturne observed in emulator crash log; initial System UI ANR on emulator boot recovered before test. Emulator terminated without saving its read-only test changes.
- Actual setup sheet selection Trouble Brewing to Bad Moon Rising preserved handle, footer and title baseline; dragging to expand moved the title and Select Characters zero pixels at the bottom. Large synthetic script libraries tested by native fixtures on phone, 960 x 600 dp and 800 x 1200 dp tablets. Grimoire/character tabs retain expanded height.

## Visual and regression review

- Player roster contains core four types; compact support icons in its header. Storyteller reference includes base split table, support rules and jinxes with chronological icon rails. Detailed night pages individually optional. A custom jinx/support fixture verifies that complete rules appear on the Storyteller reference, not the Player roster. Standard TB, BMR and S&V default to two pages in all three themes; longer custom scripts can paginate instead of shrinking unreadably.
- PDF/PNG segmented selector, responsive export options, grouped JSON actions and QR/Preview/Share action validated on phone, 320dp compact at 125%, 640 x 360 dp landscape at 140% and portrait tablet. Native renderer previews share the export paint pipeline; actual PDF serialization was exercised on the installed app.
- Stable tile-drag haptic targeting, exact Glossary initial viewport and Town feature grid with horizontal/vertical dividers. Preserved licensed artwork provenance and removed detached upper fragment only.
- 14 current native README captures regenerated; 11 updated, three identical. Reviewed actual Home, Appearance, Grimoire, tablet board, Town and Glossary renders.

Physical handset haptics, frame pacing, foldable hinges, camera and real multi-device Town networking remain separate from native/emulator checks.
