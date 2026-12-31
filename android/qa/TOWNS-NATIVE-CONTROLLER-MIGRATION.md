# Alpha06 native Towns controllers (verified isolated overlay)

Scope: replace actual Java local Towns network flow and linked Storyteller Grimoire
bridge with Kotlin. Java shell remains for native chat, guest/game page and private
one-shot-token display paths; social service release switch stays LOCAL_ONLY=true.
No wire/codec/transport implementation changes or new browser endpoints.

Two cohesive controllers:
- NearbyTownController handles the actual adaptive native Town landing, network
  cards, host/guest lifecycle, LAN→hotspot fallback, watchdog/generation fencing,
  local QR admission panels, scanner/permission handling, and closed BrowserGameHost
  public asset allowlist. No private Grimoire role data enters this controller.
- LinkedTownController owns durable link metadata, authority-first phase/prompt,
  normal Storyteller bag/start flow, private authority-authenticated Grimoire restore,
  role-free seat synchronization, explicit private sync only at finish, Traveller
  control, pending synchronization and lifecycle cleanup.

Original Java TownsUi = 167,621 bytes. Final Java subclass = 109,753 bytes
(57,868 bytes actual Java removed); Kotlin controllers = 62,914 bytes.
No duplicate old implementation. Existing MainActivity calls remain through
inherited JVM methods, stable Java protected hooks and fields. Existing disabled
social routes remain unchanged. The two classes remain local UI/controller layers;
they don't broaden authority or public browser route access.

Verification completed: isolated Kotlin compiler against exact Alpha05 classes then
javac of TownsUi subclass; native TownAppearanceSpec (all layouts/shape settings),
NearbyTownControllerSpec (QR IP validation, allowlisted browser assets and cloned
public logo, permission one-shot behavior, link persistence excludes private data).
Production two-town/three-game synthetic benchmarks are required independently;
physical RF/browser testing remains outstanding.

### Actual gate
Bounded Kotlin 1.9/JDK17 target compile and Java subclass recompile PASS against signed Alpha05 classes. Native Robolectric/Skia 900 MiB single JVM: 9/9 PASS in 46.489s; includes 4 controller checks and 5 original TownAppearance checks across phone, narrow 320dp/130%, short landscape and tablet. Reviewed narrow light screenshot. Local controller tests cover exact QR address boundary, role-free asset allowlist and cloned logo, denied/duplicate permission callbacks, session fence, restoration of metadata-only link without role payload. Existing authority and browser routes are unchanged; physical radio and full integrated APK remain unverified by this isolated gate.
