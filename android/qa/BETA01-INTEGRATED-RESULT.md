# Beta 1 integrated verification

Version 9.0.0-beta1, Android version code 80148; original installation signer retained. Candidate production source commit `9bed6ad899ef98d120f491b1720c70f6eeae9f31`; subsequent release changes are QA and documentation only.

## Changes
- Add retains the original 250 ms hold. Contextual radial menu uses a faster 180 ms default and 90 ms entrance plus stagger, retaining explicitly extended Android radial hold accessibility timings.
- Token-size stop dots are evenly spaced within the rounded track ends; value and gesture input are unchanged.
- Homebrew script loading sheets are synchronously replaced by the reference. All three Discover view modes are available in Homebrew. Saved has persistent 48/84/112dp compact, standard and large rows; compact has no logo. Glossary preserves the visible heading/role and padding-relative scroll position through view changes.
- Private character reveals retain the Characters picker and its state behind the reveal; both close and Back restore it. The picker footer is Close. The Info parent is restored only when the picker is closed.
- Minions use three simplified historical skull views; Picart's right thumb is restored. The supplied grasping hand and spiral question mark with four outer marks replace their previous assets. Artist/license for supplied references are not independently identified; see `android/assets/historical-ink/SOURCES.txt`.

## Verification
- Signed APK: `Nocturne-9.0.0-Beta01.apk`, 29,828,556 bytes. SHA-256 `3b20a4521d34401b49d3cc561fde8a4a8d7302fe88dc94b293b85148c8df7b63`. Certificate SHA-256 `ec53113257be0cdfaea89f3ef10d172776bf6021274d4e0c103b9bf63930dd94`. Signature v2/v3 verified; ZIP CRC passed.
- Android source 3,007,045 bytes Kotlin including 66,132 generated logo-profile bytes; Java 0. 100% Kotlin.
- Final matching Windows renderer: 66 tests passed, including radial gesture, two closed-loop character reveal cycles in three layouts, Homebrew/Saved/Glossary, original artwork retention, More panel, appearance, and all 14 README renderer visuals (two changed).
- Independent GitHub run [53216256534](https://github.com/Asat-103/Nocturne/actions/runs/53216256534): first group 112/112, second 180/181; only failure was the legacy assertion expecting Alpha on the correct Beta badge. Corrected the assertion without changing production. Official rules, Town persistence, compilation, logo parity passed. A new run verifies the updated test.

## Installed Android emulator exercise
Read-only Medium Tablet AVD, Android 16/API 36. Installed Alpha30 over Alpha15 and then both beta candidates in place; the eight-seat game retained. Actual Android touch inputs and repeated navigation, not merely renderer snapshots. Six window sizes at 320dpi: 411×820, 960×600, 800×1200, 1280×720 (16:9), 740×600 (unfolded-size simulation), and 820×411 (compact landscape). Initial candidate 396.8 seconds and 80 recorded inputs; final candidate 609.3 seconds and 115 recorded inputs, minimum **16 min 46 s active testing and 195 interactions**. Steve explicitly requested ending the test early and releasing the app; the original 20-minute target was not fully completed. No app crash entries in Android's crash buffer during the beta exercises. Emulator startup System UI ANR on the baseline recovered; not an app crash.

Confirmed multiple Show Character reveals and Back/close returns across six sizes; More/slider paths at phone, small and large landscape and portrait tablet; cover, night and notes; installed player panel and hold inputs; real Homebrew directory 216 entries, 3 layout modes and live script reference with direct return; three Saved densities; Glossary header retained across view changes; settings Back and Town. Inspected screenshots for each tested scenario; personal emulator game screenshots remain local and are not public.

22 workflow checks passed. Five driver review outcomes: initial phone More tap was not verified, then final phone More passed; initial small tablet Info title differed from the expected label but screenshot confirmed restored Info; initial Glossary popup remains open until dismissed, then final Glossary passed; narrow 740×600 More slider was not verified by automation; compact 820×411 opened More but the slider was below the scrollable viewport. These last two need hands-on rechecks. The native More tests passed. This is not certification of every interaction, physical hinge, keyboard, high-refresh frame pacing, QR camera, RF, iPhone or multi-party Town play. The real-device stable-readiness checklist remains open.

