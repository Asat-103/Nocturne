# Alpha06 incremental Towns game/draw migration (verified isolated overlay)

Base: first independently verified Alpha06 controller overlay (TownsUi.java
109,753 B; NearbyTownController.kt 41,747 B; LinkedTownController.kt 21,167 B).
This second slice replaces 49,805 additional Java bytes with two coherent Kotlin
controllers (TownDrawController.kt and TownGameController.kt; combined 54,160 B).
Remaining TownsUi.java 59,948 B; original Alpha05 TownsUi.java 167,621 B.
Cumulative actual Java removed 107,673 B (64.24% of original controller).
No duplicate Java implementation, no feature cuts, no transport/wire changes.

TownDrawController owns the real numbered slot tray, prepared private delivery,
claim receipt, expiry and lifecycle-safe native flip/token display. A targeted
one-shot payload is always closed/character arrays wiped even if public refresh
throws; role never enters public sync/chat/saved-state. Existing time limit,
generation/epoch fence, background cancellation, manual early dismissal, overlay
accessibility protection and disposed raster behavior are retained. Secure overlay
holds only the shown role returned by the targeted authority response.

TownGameController owns native public script roster/identity, validated homebrew
catalogue preparation, artwork and generation fence, public circular seating,
guest/Traveller admission, local round start, lock, bag transition, reconnect
state, private-by-default end-game and explicit publication only. Storyteller
private restoration and phase sync remain in first separately verified linked
controller. Disabled legacy social routes stay in unchanged Java shell with
minimal direct selection and rendering hooks; release flag remains true.

Verified tests: exact Java/Kotlin compilation against first
verified overlay, native NearbyTownControllerSpec/TownAppearanceSpec regression;
TownGameDrawControllerSpec exercises a controlled local player client with public
snapshot and targeted EphemeralReveal: successful one-shot, manual dismiss, late
background response, maximum seven seconds, all opened/closed overlays role-free
except one targeted reveal, and public-only square. No RF/real browser claims.

### Actual gate
Kotlin JDK17 target compilation passed against signed Alpha05 plus verified first overlay (friend path for internal RoleArtwork to model unified source module); reduced Java shell compiled. Native Robolectric/Skia 820 MiB single JVM 12/12 PASS in 30.219s: three actual native draw-controller tests with controlled client/targeted ephemeral reveal; four first-slice controller regressions; five existing native TownAppearance layout regressions. Successful reveal then immediate manual close never repeats; response after background closes payload without showing; UI deadline closes by 7 seconds, public square contains only public name and never the private synthetic role. This is controlled-client UI verification, not physical RF/browser or whole APK verification.
