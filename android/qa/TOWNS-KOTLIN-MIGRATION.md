# Towns Kotlin persistence and authority boundary migration

Replace (do not wrap) the five Java implementations listed in the migration deletion manifest:

- AtomicTownFile: unchanged version-one magic, version, length, SHA-256 checksum, atomic replacement and file lease. No encryption claim.
- DurableTownService: unchanged stamped authority, fail-closed commit ordering and one-shot role disclosure. TownAuthority and TownCodec remain the existing Java rule engine and binary schema. No newly introduced public secret route.
- CompletedGameStore and SocialArchiveStore: exact existing container and record field order; validated completed public archives only. Java consumers retain record accessors with JVM records, synchronized methods, checked IOException signatures, and immutable history lists.
- TownSeatOrder: exact quantized clockwise order and deterministic tie-breaks; host-local positions never enter public event or wire state.

Run against an untouched Java baseline before deleting files:

`bash qa/check-towns-persistence.sh /path/to/alpha03/android /path/to/kotlin/overlay/android /tmp/towns-test`

The fixture compiles independently against the old Java and replacement Kotlin source, cross-opens both versions of durable files, validates one-shot claim consumption across restart, stale authority stamp rejection, simulated failed commit, archive publication and checksum/lock faults. Each direction completes three synthetic five-player games across two towns and compares the exact seeded public seat geometry digest.

The validator never uses actual player data or a real network. Physical Wi-Fi/hotspot, browser/devices, camera and live radio behaviour remain outside this fixture. Source changes are isolated to the migration; no signing materials, APK or deployment.
