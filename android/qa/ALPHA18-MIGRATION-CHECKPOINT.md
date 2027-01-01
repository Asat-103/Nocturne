# Kotlin migration checkpoint 18A

Development only, not a new public APK. Alpha17 tag and download remain unchanged.
- 84.35% Kotlin by production bytes (2,267,985 Kotlin / 420,832 Java), 83.95% excluding generated logo data. Source total decreased relative to Alpha17; no duplicate production Java. Signed compilation succeeds; checkpoint APK 28,397,435 bytes (+57,344 from Alpha17).
- Replaced public replica, one-shot role sealing, encrypted SimpleX DB key, Android P-256 TLS identity, Wi-Fi Direct lifecycle, SimplexCore command bridge, SimplexTransport and adapter with Kotlin. JNI CoreKt declaration and actual native library unchanged. Removed unused NightSky class (no production callers).
- Java baseline and Kotlin replica fixture bytes match exactly: c8fc18d0d319ec92eb5b9e8dacb7f5455a5fc7e887b91441b429d148fe6c66f1. Wire fixture still 46b02ad1a1d907c85ee547b5fe5582f081947c3d7a47fd6bfef07c062b0e1746. One-shot expiry/consumption, wrong context, malformed key, relay exact readback, invite parser, authenticated inbound envelope and queue ordering tested against both baseline and candidate.
- Integrated signed checkpoint: 32 native regressions passed including More, Town game draw, nearby controller, local persistence, QR scanner, wire and migrated crypto/transport. Original certificate preserved. These are host/runtime protocol tests, not real ARM64 SimpleX JNI startup or physical Wi-Fi Direct/radio validation. Do not claim those without a real device.
- Next: complete TownsUi conversion, then remote client and MainActivity controllers. Continue to at least 95% of production bytes (also report excluding generated data), keep Java/native shims only where necessary. No release before integrated checks and same signing identity.

## 18B: Towns UI
- Entire TownsUi translated to Kotlin, including currently dormant social navigation and chat/archives. Removed only four unreferenced private helpers. 86.55% production Kotlin, 86.21% excluding generated profile data at this checkpoint.
- Kotlin overlay: 22 native UI and game tests passed. All ten matching README native screenshots including Towns are byte-identical to Alpha17.

## 18C: Remote Town client
- Translated full remote authority/client state machine with the same index extension, membership gates, timer/backoff, one-shot key generation, authenticated routes and role-free public overlays. Approximately 88.97% Kotlin raw, 88.69% excluding generated profile data.
- RemoteClient18Spec passed against Java baseline and Kotlin overlay: real loopback TLS host plus five independent guests, admission, public sync, player joins, locked bag, volatile encrypted draw (five distinct roles), phase advance and unpublished final archive. No role replay or public role exposure. Test uses an ephemeral test-only TLS key, no external relay and no radio.

## 18D: shared sheet lifecycle
- Exact integrated C build: 32 tests passed; signed APK 28,458,875 bytes, SHA256 42736cb4d13425416926d54efe644bc3129914167ba8a945c02e2361432c90c8.
- Moved panel stack, retention and close/restore, fit, adaptive inspector and gesture wiring from Activity into SheetController.kt. Full signed D APK builds with original certificate; 28,471,163 bytes, SHA256 b908d1d07dd21178be085089966e96fcc334f780e4c114cf32c16517e161eefb.
- Integrated renderer gate: 37 tests passed (GrimMore15, GrimFocus13, AdaptiveBoard12, AdaptiveTransientNative12, CharacterPanelUnified, ReadmeScreenshots, HomeNavigationAlpha07, SettingsAdaptive12). 90.02% Kotlin raw, 89.77% excluding generated profile data.

## 18E: setup and script files
- SetupFlowController and ScriptFileController replace retained setup, bag, role disguise, manual assignment, reset options, validation, script imports and SAF backup/export UI. Signed build 28,487,547 bytes SHA256 f43bbfedb6c6c96c230d88ee5e22145cc1ba9d9a3e142e3912eafefe64ea4664; 91.06% raw, 90.84% excluding generated data.
- 26/29 tests pass; 2 catalogue tests had no configured golden fixture directory, and one obsolete roomy-inspector expectation fails identically with the exact pre-migration Java MainActivity overlay. Four setup viewport flow assertions passed (411x820, 800x1200, 320x640 light, 640x360 landscape). All ten reference screenshots byte-identical to Alpha17. No release.

## 18F: board and draw
- Replaced MainActivity board assembly, adaptive workspace/roster/route state and shared concealed draw surface with Kotlin. 92.43% production Kotlin raw, 92.24% excluding generated profile. Signed APK 28,503,931 bytes SHA256 1829a682e0b2e6a0f201af78e8632b24efa48b3846173f5dfd05f912dd32546b.
- 35/36 native tests passed (More, focus, adaptive board and transient, local draw, Town draw, home navigation and screenshots). One legacy tablet cover test references the removed full-workspace cover wordmark; the original Java host already uses board-only cover-wordmark. All ten README captures byte-identical. No public build.

## 18G: navigation, private windows, Town controls and Add palette
- Replaced Java scene retention, private overlay lifecycle, local public Town prompts/phase controls and anchored Add hold/double-tap palette with Kotlin. Signed APK 28,516,219 bytes, SHA256 d99f5fa48f1d8edf91c8cfd97bd125451fbeb651015d6579bb64ab672660131f. 93.42% raw Kotlin, 93.25% excluding generated profile data. All integrated G tests pass; screenshots compared in native renderer.

## 18H: lifecycle, all-edge pull tabs, cover, notes and script reference
- Moved launch, lifecycle and adaptive resizing, pull handle and cover surfaces, private notes, script reference and control customization to Kotlin. Verified full signed development APK 28,536,699 bytes SHA256 4beb88cfaf5506dda0fc9ae1a7bd83c8ba6cc6b8ca78377ac806325a7896f851. Normalized Git source ratio 95.056% raw / 94.931% excluding generated profile. All native H regression tests passed, including all four pull edges in portrait and landscape and 1,344 adaptive geometry cases.
