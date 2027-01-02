# Nocturne 9.0.0 Beta 4 verification

## Build

- Verified source: `10c975a5c811903c03b8fb25f906c0d08da2d3c1`.
- [GitHub Actions run 53302117182](https://github.com/Asat-103/Nocturne/actions/runs/53302117182): full Kotlin compile, 124 Storyteller and 203 control/catalogue/UI native cases passed (327 total). All 1,396 assertions for the 181 official setup rules passed, as did cross-version Town persistence and logo parity checks.
- The first candidate exposed construction before Activity context attachment; fixed by lazily creating the shared tab host. A second run passed 323 of 327 cases; four motion tests had stale reflection after the lazy-init change. Updated the test harness, then reran the full suite successfully. No production change in that final retest.
- Exact CI unsigned artifact ZIP SHA-256 `8e2ecdc7f23bd5db9214025f0778486fef886fabfce65c45247b3d26a25d020f`, verified before extracting the aligned APK. Signed locally using original installation key (never uploaded). APK verification: `com.pocketgrimoire.nativegrimoire`, version 9.0.0-beta4, code 80151, SDK 35/min 26, v2/v3, single original signer SHA-256 `ec53113257be0cdfaea89f3ef10d172776bf6021274d4e0c103b9bf63930dd94`, valid ZIP CRC.
- Signed APK: 29,890,068 bytes; SHA-256 `e583263a43a565cec86a3c61a3fe909f7d12a7f4a54b07310b281402622d5a97`. 100% handwritten Android production Kotlin.

## Changes verified

- Single retained navigation surface across Home/Grimoire. Existing controls morph with continuous position, scale and ink transitions; rapid reversal starts at the rendered pose. Settings covers the workspace and retains the underlying tab bar for predictive Back. Phone, landscape rail and portrait tablet tests exercise mounted controls and intermediate animator poses.
- Settings hierarchy: Customize, Storytelling, System & Support. Grimoire-specific editing controls are consolidated; archives remain easy to find, all routes and preference keys unchanged. Custom Theme has top padding and interruptible height reflow; reduced motion snaps. Phone and landscape tablet tests verify hierarchy and reveal effects.
- Common centered, scroll-safe offline UI for Discover and Homebrew. Equal-width fully readable actions, cached content retained, offline Scripts defaults to Saved. Distinct icons and contrast-adjusted script name colors for compact saved density, Share/Save spacing. Phone/tablet and dark/light/AMOLED contrast tests passed.

## Limitations

CI uses native Robolectric renderer, not physical hardware. Physical phone/tablet/foldable frame pacing, keyboard, live Town networking and upgrade checks remain separate. No heavy compilation/emulator run on the user's PC this release, to avoid interfering with their game.

The exact successful CI renderer artifact supplied all 14 README captures. ZIP member CRCs verified while extracting the selected images; 11 updated, three matched previous exports. Reviewed the actual phone and tablet renders; Settings has no bottom tab bar.
