# Alpha05 Towns authority/codec migration

Overlay only against Alpha04. Remove the two Java files listed in DELETE-JAVA.txt.
Do not retain duplicate Java implementations. TownProtocol.java is intentionally kept
unchanged: Java sealed interfaces and records form the exact strongly typed ABI, including
nullable invalid-command construction and defensive immutable DTO copies.

The replacement Kotlin TownAuthority retains synchronized access and separate public
projections/targeted ephemeral reveal. The claim receipt (never the role) is cached;
private actual and shown role are issued once, before durable wrapper returns the response.
Preserve Java trim semantics, membership epoch/cursor rules, request fingerprint namespace,
all failure codes, old schema reads (1,2,3) and current private schema 3 writes. No new
transport endpoints or encryption changes. TownCodec preserves all original discriminator
values and IO limits, null markers, enums-by-name, big-endian bytes and digest framing.

Reproducible test:
check-towns-authority-parity.sh ALPHA04_ANDROID_DIR ALPHA05_OVERLAY_ANDROID_DIR [OUT]
Set JAVAC/JAVA/KOTLINC to the JDK21 and Kotlin 1.9 toolchains if not on PATH.
The fixture compiles Alpha04 Java authority/codec and Alpha05 Kotlin replacements separately,
both with identical Java DTO protocol and Kotlin persistence, then compiles/runs the same
Java fixtures against both. It compares exact deterministic command/public byte digest,
exercises concurrent claims and error codes, then writes/restores alternating authority
versions during synthetic games. This is local JVM validation, not physical RF/browser testing.

## Verified gate

Final exact Kotlin source compiled against the unchanged Java protocol; Java fixture binaries
were compiled against initial equivalent Kotlin implementation and reused with JVM descriptor
identical final code. Final exact rerun uses final compiled classes before previous persistence
classes on classpath. In both Java→Kotlin and Kotlin→Java directions, simulated games resume
from the same persisted authority files. Results: 15,936 persistence assertions; baseline
and exact final deterministic codec 80 assertions each (identical digest); baseline and
final adversarial authority 69 assertions each. Total 16,234 assertions. No synthetic getter
for either private authority map in final javap. No Android radio/browser claims.

Codec digest:
897f3718593c02b09998b0cd8faae43394a447075e900788e6b5d973ceabf9fb

## Alpha19 protocol completion

The current production contracts are now Kotlin (`TownProtocol.kt`, `TownClient.kt` and
`TownNetworkPort.kt`); the historical Alpha04/05 Java descriptions above remain historical.
Record-style JVM accessor signatures, constructors, sealed command/event families,
nullable invalid-command inputs, defensive copies and redacted private string forms
remain available. Current protocol compilation uses the Kotlin toolchain; historical
baseline compilation still uses javac. `TownContract19Spec` checks collection immutability,
value equality, redaction and one-shot reveal closure independently of Android rendering.
Current codec fixture: 80 checks, identical digest above. Current authority fixture: 69
checks. Gardener fixture: 111 checks. These are local JVM checks, not RF validation.
