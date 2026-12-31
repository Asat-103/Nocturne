# V9 migration checkpoint: shared Kotlin core

The existing Android-native Java UI remains the compatibility reference. The V9 branch does not introduce a WebView, change the package/signing identity, or alter the persisted V8 JSON fields. New Kotlin sources replace (rather than wrap) the five corresponding Java implementations. In addition, the existing Kotlin GameDesk now restores the exact V8.5.17 layout rather than Alpha01’s alternate hero design:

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


## Alpha 03 and the path to a complete Kotlin-native app

Alpha 03 adds Kotlin components for momentum and anchored catalogue controls, cover rendering, optical logo motion, share summaries and themed scrollbars, editorial almanac presentation and corner/geometry policy. It preserves Java-facing contracts while these vertical slices are validated against existing gameplay. Existing Java UI is not considered migrated simply because it calls a new Kotlin function.

The goal is full Kotlin for application code where it makes sense, with the native Android View/Canvas UI, browser guest client, and packaging/signing identity unchanged. The largest Java units remain the host activity, public Towns UI and authority, script tools, data model/persistence, character catalogue, token studio and wiki UI. Because much of the Java is densely formatted, source-line counts overstate the migrated share; compare both source bytes and replaced responsibilities.

| Sequence | Slice | Parity gate |
| --- | --- | --- |
| 1 | Game state, role and script models; versioned persistence codecs, archive/undo reducers and backup | Byte-wise legacy fixture round trips; state invariants and recovery, in-place update |
| 2 | Script, character and wiki catalogue controllers; share/PDF and artwork lifecycle | Offline almanacs and homebrew cache retention, complete navigation/reference flows, native visual parity |
| 3 | Grimoire board, token and reminder renderer; player/night/info panel controllers | Token hit tests, all four pull edges and keyboards, privacy and modal stack, native geometry and renders |
| 4 | Settings, native navigation, setup/draw and application shell | Preserve all user preferences and gestures; make Activity a small state/lifecycle coordinator |
| 5 | Towns authority/public/reveal state and browser server first; then transport and Towns UI | Concurrent claims, one-shot reveal, reconnect/late join, multiple games per town, three-game benchmark; physical LAN/hotspot later |

Keep the player browser JavaScript/CSS as an independent client, and do not mechanically convert generated assets or external JNI glue without binary compatibility tests. Retain the private signed checkpoint at each green slice. A new alpha is not promoted until regression checks are green; a physical-device check remains separate from native-renderer evidence.

## Alpha 04 migrated responsibilities

- Kotlin snapshots, validation, board history, immutable preference grouping and atomic save/recovery transactions, retaining the interim GrimoireData field/model bridge.
- Kotlin Homebrew indexes, query/page policy and native discovery/collection controllers.
- Kotlin CharacterViewer, common reference facts and native almanac article composition.
- Kotlin script export codec/controller and PDF choice model, retaining the current exact printed renderer.
- Kotlin physical token skin, engraving and Info card drawable; shared design palette/materials, typography/cache and native controls now Kotlin.
- Kotlin Towns persistent authority service, atomic envelope, completed/social archive and seat ordering; core authority protocol and radio transport remain pending.

Next vertical slices continue replacing the remaining Java implementations rather than changing UI style or save schemas.

## Alpha 05 migrated responsibilities

- The entire GrimoireData and nested Role/Player/Reminder model are now Kotlin, including setup/draw commands, catalogue and role artwork repository; old public JVM descriptors and persisted formats are preserved.
- Complete native PDF canvas renderer and character detail panel, private token reveal renderer/orchestration, appearance and portable UI-layout backup are Kotlin. Native picker now reuses one viewer session across each render.
- Towns core authority and codec are Kotlin, preserving the protocol records/envelope, single claim, private reveal, public projection and cross-version persistence.
- Catalogue back-and-forth scrolling: canonical native window-space gesture compensation, stable segmented control layout and actual fling completion.
- Shared zero-scrollbar policy, compact reminder tray, actual measured nested corner geometry, accurately placed stop labels and noninteractive preview.
- Cover art derives from attributed public-domain museum artwork and explicitly CC0 artist-authored fluid simulation, not procedurally drawn substitutes.

Remaining large native Java implementations include MainActivity, TownsUi, ScriptTools, CharactersUi, GrimoireBoard, TokenStudio, SettingsHub, WikiUi and the logo composition system. The target for the next major migration checkpoint is Kotlin majority by source bytes, as well as a substantial reduction in duplicated implementation. Browser player client remains its deliberately separate web runtime. No requirement to increase Kotlin byte count by padding; report actual code bytes and deleted responsibilities.

## Alpha 06 direction: byte-majority Kotlin and shared native controls

The implementation milestone counts actual production Kotlin and Java files, and reports generated profile data separately. The profile pack is a compact representation of existing data, not a claim that its bytes are newly implemented Kotlin behavior. The player browser is intentionally excluded from this Android-language comparison.

Verified vertical migrations currently integrated:
- Kotlin local Towns networking/admission, linked Grimoire state projection, one-shot Draw/game UI and reconnection lifecycle. Existing disabled social routes are not deleted or mechanically migrated for a metric.
- Native script card/viewport/roster/sheet renderers and detail/saved/Discover controllers; preserve page/author search, cached cards, offline routes and script export.
- Native GrimoireBoard, TokenView and Chip including typed reusable gesture sessions and exact native skin/role separation.
- Complete native CharactersUi, creator, filter/group/sort, adaptive route state and virtual row recycling, with safe delayed-artwork replacement.
- Official almanac store, Homebrew article renderer/store integration, Wiki native presentation and index controller.
- SettingsHub, AppearanceSettings, shared deferred slider commit, native chrome/theme/material/action roles; global CornerSurface now defaults to uniform corners with explicit concentric/intentional joined modes only.
- Packed optical profile dataset: 90,770 uncompressed derived bytes and 150 exact deterministic title plans; no alteration to the underlying font or artwork.

Additional verified vertical slices: actual player arrangement/status/reminders, night-order checklist and pane; native BrowserGameHost and NearbyTownPort. Localhost comparison completed three rounds in two towns per implementation with 996 HTTP and 22 TLS assertions each. Final user visual corrections: original subtle Pocket Grimoire leaf pattern restored as the sole cover, extra artwork and picker removed; wrong elevation shadows removed from clipping-only Grimoire surfaces; sticky compact Almanac lead and rounded deduplicated source tables.


## Alpha 07: shared navigation and independent Kotlin slices

- 150 exact logo layouts including raw optical score bits and 90,770 profile bytes unchanged.
- Exact standalone Wiki semantic hashes for 181 official references (6,912 blocks, 1,412 cells and 5,439 rich spans).
- 50,000 exact rail-packing cases and 43,200 absolute/automatic geometry measurements.
- Retained Setup/character sheet state, shared native panel routes, Home grid and navigation preferences.
- NearbyLink/TLS pinning and NearbyRadio migrated; 22 actual localhost assertions per baseline/candidate. Physical radio tests are separate.
- Native artwork queues and NocturneWordmark renderers now Kotlin. Persistent low-contrast logo sheen never changes exported artwork.
- Version 8 portable layout adds Home column count, reminder-side and automatic token-scale preferences, while the default schema remains backwards-compatible.

The source-byte share excluding generated logo data is approximately 64% rather than the desired 80%, even though Kotlin is over 80% of source lines. Do not conflate these. Further Activity, service and legacy catalogue responsibilities remain.
