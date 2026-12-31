# V9 migration checkpoint: shared Kotlin core

The existing Android-native Java UI remains the compatibility reference. The V9 branch does not introduce a WebView, change the package/signing identity, or alter the persisted V8 JSON fields. New Kotlin sources replace—not wrap—the five corresponding Java implementations. In addition, the existing Kotlin GameDesk now restores the exact V8.5.17 layout rather than Alpha01’s alternate hero design:

| Subsystem | Kotlin implementation | Compatibility/test |
| --- | --- | --- |
| Table placement | `com.nocturne.core.TableLayout` | Existing Java board calls and normalized pins; same coordinate outputs, repeated-measure caching with no stale pins |
| Nested card/panel geometry | `CornerMath` | Identical nominal radii and asymmetric inner corner calculation |
| Setup bag solver | `SetupBagPlanner` | Identical seeded outcomes; fixed outsider adjustments preserved, unsafe identity/variable/complex rules still manual |
| Adaptive workspace | `AdaptiveWindow` | Same window width classes, hinge span and bounds, defensive copies; existing Java and Kotlin callers preserved |
| Home workspace | `GameDesk` | V8 compact scroll/collapse/snap, original primary action, adaptive station/recent games |
| Duration lifecycle | `GameDuration` | Typed immutable state with unchanged version-1 `gameTiming` schema and boot-aware rules |

## Standalone parity evidence

The source comparison passed 8,640 exact board geometry configurations, 5,120 seeded randomized bag configurations, 30 modifier classification inputs plus the concentric-radius fixture matrix. Both implementations produced SHA256 `8d3b75e0b4c51306c56535fd7b57b477d5ef5fb7eee418cde73172b300db1423` and 174,776 invariant checks; legacy TableSpec additionally passed 8,640 cases. The new test asserts that golden digest.

## Native Home parity evidence

The same Android 14 Robolectric native-graphics fixture passed 4/4 on the V8 reference and migrated Kotlin candidate: 411dp phone, 320dp compact, 1000dp wide, and duration/hinge state contracts. Eight corresponding Home screenshots were captured; three pairs were identical and all nonidentical pixels in the other five were confined to the inherited Edit tiles button (V8 width 124dp versus Alpha01 width 156dp; restore the V8 value in the Java host during integration). The collapsing wordmark and wide Home station matched visually. Real touch cadence, snap gestures on hardware, camera/radio and real foldable hinge sensors were not verified by this native-graphics harness.

## What's still Java / mixed

The huge Java `MainActivity` remains the host for navigation transactions, setup panels, reveal state, predictive back and much of the UI. `GrimoireData` still owns mutable players, scripts, history, serialization and backup validation. Native Canvas drawing and actual token interaction still live in Java (the geometry used by those views now lives in Kotlin). The Towns authority and browser transport, script PDF/QR export, catalogue/homebrew storage, wiki and settings screens are not wholly migrated. These areas must be migrated in controlled increments, with V8 feature-parity fixtures and real-device tests before release. Kotlin migration alone is not evidence of complete feature parity or faster frames.

## Verification

Run `qa/check-core.sh` after merging this overlay. `CoreMigrationSpec` compares deterministic seed, composition and geometry results; during development it is executed against both the original V8/Alpha Java code and migrated Kotlin implementation and hashes exact outputs for comparison. `TableSpec` retains the prior seat layout and zoom bounds assertions. The production app build compiles Kotlin first with Java source symbols and compiles Java callers second. Native renderer and physical handset/Towns validation remain separate gates.

