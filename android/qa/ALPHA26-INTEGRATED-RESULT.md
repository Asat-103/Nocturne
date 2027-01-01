# Alpha26 native audit and verification

The release combines a direct rotary arrangement gesture, independent unseated game tokens, and a cross-app visual/workflow polish pass.

## Storyteller behavior

- Seat One follows the actual arrangement path and finger direction continuously, including attached reminders. The two-column path travels around the ends instead of jumping between columns. Rotation settles to the nearest seat anchor and persists on gesture completion.
- A character or Traveller may be placed as an independent, full-size unseated token. It has its own stable identity, alignment and drag position, undo/redo and backup support. Unseated tokens do not change seat counts, player split or Town public state. Waking unseated roles appear in the correct Night Order on both nights, with independent checkmarks for duplicates.
- With no existing seats, the chooser offers two direct actions instead of an empty oversized seat preview.

## Visual polish

- Compact Night Order role names keep a dedicated title row rather than sharing a tight line with both action buttons, with a separate smaller unseated-token identity. FIT columns are decided by actual inspector width, not the main board. Player action labels and Night Order phase controls have consistent Title Case.
- In 16:9 tablet Setup, player count and duplicates are tucked into a single explicit control with the expanded table inside it, while the role list and primary footer remain available. Saved-script rows show a readable title immediately while logo rendering completes.
- Onboarding uses a more compact palette grid in narrow windows and a taller available sheet, without shrinking its primary touch targets. The original theme controls remain available in Settings.
- Every official native token face was rendered on contact sheets: 181/181 nontransparent bundled artworks, including the two-colour Travellers and Loric name colours. Long setup-role names have more clearance from the gold setup leaf.
- Native captures reviewed for Home, the Grimoire, portrait and landscape tablet focus, catalogue, Wiki, character/Almanac/Token panels, Setup, QR/Share, Information tokens, Settings, onboarding, and Town. Both book-style and tabletop separating hinges and compact/large font configurations are included in the adaptive checks.

## Verification scope

The first audit covered 68 Storyteller, 64 catalogue, 112 broad visual/interaction, and 78 content/adaptive native tests. It caught three outdated fixture expectations: the valid token-size upper bound is 160 rather than 140; the current Wiki action is Title Case; portrait tablet Setup is now an inspector rather than a modal. The Wiki fixture was rerun successfully alongside the full 181-token audit. A subsequent 93-case Storyteller pass confirmed the older tablet fixture correction and identified the remaining compact Night Order truncation; its row layout was redesigned. The corresponding 77-case catalogue/appearance run passed. All production code is Kotlin; browser participant HTML/CSS/JS remains separate.

Pure geometry: 8,640 table/core cases, 5,120 seeded bags, 30 fixed cases, 174,777 invariant checks, 25,920 board configurations, 120 elliptical cases, 3,840 customised configurations, 3,072 compressed-overlap cases and 6,624 rotation permutations. Legacy core parity SHA-256: `8d3b75e0b4c51306c56535fd7b47b477d5ef5fb7eee418cde73172b300db1423`.

Offline references: all 181 bundled almanacs parsed and checked for summary, How to Run and examples; revision identity, offline durability and failed update rollback verified. Themed QR: 504 theme/palette/size combinations decoded. Native catalogue recycling checked all 181 glossary binds. The adaptive window matrix checks safe areas and fold geometry.

Physical Android frame pacing, keyboard behavior, camera, Lenovo and foldable hardware, and actual multiplayer RF remain separate beta gates. See [beta readiness](../docs/BETA-READINESS.md). Renderer captures are not physical-device certification.

## Final signed source verification

- APK `Nocturne-9.0.0-Alpha26.apk`, 29,697,073 bytes; SHA-256 `afe5f8abb174f2b96bf23185e286482c0c572bb324af5285a5630001bc250557`. Android package `com.pocketgrimoire.nativegrimoire`, versionCode 80143, versionName 9.0.0-alpha26, min SDK 26. ZIP CRC passed and the original signing certificate SHA-256 is unchanged. Production Kotlin 2,970,512 bytes, Java 0 bytes.
- Release-candidate broad recheck: 60/60 Storyteller and 53/53 catalogue/appearance/adaptive tests. The final touch-target-width change was built and revalidated using 47/47 Storyteller/Setup/arrangement and 17/17 token/catalogue/README/adaptive tests (64/64 on the exact final build). The final 1280×720 Setup capture confirms the full view-mode control is visible and the actual role grid is selectable; its nested count/split panel retains the selection on return. Night Order long titles and independent duplicate checkmarks passed.
- Final window matrix: 2,304 safe-region/geometry cases; native screenshots at 320×640, 411×820, 640×360, 960×600, 1280×720, 1366×768, 720×1280, 800×1200, 840×1200, and fold/hinge configurations, including light/dark/AMOLED and 125% text scale. All 181 actual token faces were rendered again, and the immediate saved-script title fallback is tested. Fourteen README captures were regenerated on the final build.
- Alpha25 independent GitHub Actions completed successfully (213 native tests plus official setup and Town compatibility suites). Alpha26 CI will independently check the submitted source. No physical device was attached to ADB during this audit.
