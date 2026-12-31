# Alpha06 local browser and authenticated TLS transport migration (verified)

Exact base: current staged Alpha06 after verified Nearby/Linked/Game/Draw
controllers. Remove only:
- android/src/com/nocturne/towns/BrowserGameHost.java (31,799 bytes)
- android/src/com/nocturne/towns/transport/NearbyTownPort.java (17,784 bytes)

Replacements are real Kotlin implementations. No duplicate Java, no remote/social
transport changes, no wire format or durable schema changes. LocalTownClient is
not referenced by the current production flow and is intentionally not migrated
just for byte metrics. The only other source change is GuestRequest component
property syntax in TownGameController; Java JVM record getter names remain exact.
BrowserGameHost.Assets retains checked IOException; Java record ABI preserved.

BrowserGameHost: exact local address/prefix restrictions, bounded request line/
headers/body, duplicate header rejection, exact origin/Host/custom POST header,
strict HttpOnly/SameSite/no-store, closed asset allowlist and validated bounded
public WebP images. Cookie and random attempt retry semantics, approval/denial,
multi-round auto-seating, Traveller alignment privacy, authority-first phase
prompt and night audio state, targeted one-shot role response without replay,
and explicit archive publication unchanged. Wipe request bytes, response bytes,
and any copied role char arrays even on copy/IO failures.

NearbyTownPort: authenticated TLS Storyteller/peer routes, exact NOCTURNE1 frame
encoding and limits, direction validation, roster/session/identity uniqueness,
one-use invite, reconnect preserving peer identity, direct frames never forwarded
to other peers, game-group forwarding excludes sender, social chat unsupported.

Verified: isolated Kotlin compiler (768 MiB heap), targeting JVM 17, PASS; Java fixture compilation against both baseline and candidate PASS. BrowserHostParity completes 3 real localhost HTTP rounds
across 2 towns, 5+ separate cookie clients, simultaneous slot race, >7-second
replay denial, no private role in public state, late Traveller, Night/Day, vote,
public icon byte cloning and approval, explicit publication and durable reopen.
NearbyPortParity tests 3 local TLS peers, directed isolation, group forwarding,
one-use invitation, stable peer ID reconnect, no history/social chat.
Both exact baseline and Kotlin candidate passed 996 HTTP checks each (3 complete rounds / 2 towns including the >7-second replay test), and 22 TLS checks each, total 2,036 assertions. Temporary test-only PKCS12 generated with keytool and deleted after testing. No test key packaged.
No physical radio, actual browser engine, or integrated APK verification claimed.
