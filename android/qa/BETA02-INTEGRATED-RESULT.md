# Beta 2 integrated verification

Version 9.0.0-beta2, code 80149, signed with original installation identity.

## Changes and evidence

- Independent persistent Add and radial hold delays in Settings > Grimoire > Interaction Defaults (default, System, and explicit 100–1500 ms options). Radial defaults to 100 ms, Add to 250 ms. Extended Android accessibility timing remains respected by the radial default. Short stationary releases under 180 ms remain ordinary taps; movement and directional choices retain radial behavior.
- Setup Game visually remains beneath the travelling Grimoire cover and is not hidden until the cover settles. Click and accessibility access are suppressed during privacy cover closure. The cover clips to the exact same inset board outline, which follows all four corner shapes.
- Setup script grid independently caps itself to three complete rows plus half the fourth, subject to available viewport. Larger libraries scroll. Selection is automatically visible when entering from Home and manual scrolling remains possible. Tested with 30 saved scripts on compact 411×820, landscape 960×600, and portrait 800×1200.
- Spiral question mark reduced by 20% and rotated nine degrees clockwise. Original supplied outer marks retained; transparent margins checked. Source rights caveats documented in `android/assets/historical-ink/SOURCES.txt`.

## Results

- Isolated gesture 17/17, cover 6/6, and setup 9/9 tests passed. Gesture test includes actual Settings -> saved delay -> fresh Activity -> Add opens at configured 150 ms. Cover test captures the partially occluded button during motion.
- **Final matching Windows native renderer: 80/80 tests passed**. Includes actual phone and tablet setup paths, cover and gesture regressions, 320×640 and 640×360 setup flows, adaptive Settings, corner geometry and offline Info artwork, QR/share and all 14 current README renderer visuals. Evidence: local native renderer result log `20270102-055630-34560`.
- Android production bytes: Kotlin 3,013,737 (66,132 generated logo profile); Java 0, 100% Kotlin.
- APK `Nocturne-9.0.0-Beta02.apk`, 29,832,652 bytes, SHA-256 `8a9e042920c407f7f85724a21ebdeaf11725f230e3b1f49f869cdb6766066a88`. Original installation signer SHA-256 `ec53113257be0cdfaea89f3ef10d172776bf6021274d4e0c103b9bf63930dd94`, v2/v3 signature verified, ZIP CRC passed, package and version metadata verified. APK grew by 4,096 bytes over Beta 1.
- This update is validated through native renderer regressions, not another installed emulator run. Physical device timing, foldable hinge, radio/browser and multiplayer checks remain on the stable-readiness checklist.
