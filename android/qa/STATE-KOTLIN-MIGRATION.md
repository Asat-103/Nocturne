# V9 native Kotlin state migration — isolated next slice

Baseline: integrated Alpha03 GrimoireData source snapshot SHA256
b0e61a467171b79aec5955de1eaf232f52d8950698e6c31e59fbd883b87da12b.
This is a **compiled and regression-tested isolated overlay**, not an integrated or signed release. Current Alpha03 source and build are untouched.

## What is genuinely migrated

* `GameSnapshot.kt` owns the game payload, including immutable typed script, draw,
  session, board, player, reminder, position and bluff states. Opaque script and
  checklist JSON are copied losslessly. Wire keys and ordering are retained.
  This replaces old Java serialization, nested record JSON encode/decode and
  full game hydration, not a Kotlin call around the existing implementation.
* `GameBackupValidator.kt` owns both local persisted-shape checks (which preserve
  legacy missing fields and quarantine impossible shapes), and all imported
  backup semantic validation (strict role roster, private role data, draw slots,
  histories, groups, coordinates, archive counts, UI preference invariants).
* `BoardHistory.kt` stores bounded immutable snapshots and owns history
  transitions. `GameArchives` centralizes the no-eviction 12-game cap for normal
  archive and backup restore. Java facade retains storage transaction, clock,
  active role art prewarm and UI callback arbitration.
* The existing `GrimoireData` Java class still exposes the exact public fields,
  nested constructors, static methods, and public API used by Java/native views.
  All version-1 saves remain the authoritative format. No preference keys,
  app package, signer, library names, or backup format changes.

## Integration sequence

1. Apply the targeted GrimoireData patch onto the **latest** next-pass source;
   if another pass changed preference validation, merge those fields into
   GameBackupValidator before deleting the corresponding old Java validator.
2. Compile Kotlin+Java **together** with the existing CLI pipeline. Kotlin should
   resolve Java GrimoireData nested classes through source symbols, and Java
   should then compile against Kotlin bytecode. No duplicate nested class names.
3. Run existing `Upgrade.java` V8→V9 synthetic fixture and
   `OfflineReferencesSpec.java` integration (hydration/prewarm).
4. Run `GameStateParity.java` against the exact Alpha03 baseline first with
   `-Dstate.parity.write=true -Dstate.parity.dir=<private-fixtures>` and against
   candidate without write flag. The digest fixtures remove only volatile
   `gameTiming` (already independently checked). All content is synthetic;
   no real user game is read or transferred.
5. The suite verifies full/game/player/reminder wire parity, missing legacy draw
   slots and bluff groups, role-definitions hydration, never replaying a reveal,
   detached bounded undo/redo, 26+ exact rejection messages, no state mutation
   on rejection, no archive eviction, and byte-exact damaged-save quarantine.
6. Run visual and Towns regressions. This pass should not change rendered UI,
   physical radio behavior, or signing identity.

## Known boundary and next real migrations

- Once fixtures pass, move remaining UI preferences and their migration policy into
  typed Kotlin `PreferencesSnapshot` / `AppearanceState`; version-1 writer
  still uses the existing Java preference serializer for this first slice.
- Separate `SavedScriptsStore` (normalization, fingerprint, ordering, duplicates,
  archive UI) and `RoleCatalogue` (static metadata and Homebrew resolver) from
  GrimoireData. Do not move art bitmap caches into domain state.
- Move persistence transactions (SharedPreferences atomic save/quarantine/restore
  and listener ordering) to a Kotlin StateStore interface with injectable fake
  storage for failure-path tests. Preserve exact keys and atomic commit ordering.
- Convert the remaining facade and nested public mutable entities to Kotlin with
  explicit `@JvmField` compatibility and `@JvmStatic` entry points only after the
  model, codec, validators and storage no longer live in the same class.
- Move setup/draw commands into typed Kotlin domain actions. Keep current
  Storyteller privacy and transient reveal behavior; Towns uses an independent
  authority and should have its own validation/reconnect parity gate.
- Continue native screen migration by vertical feature slices, leaving stable
  Canvas artwork where Kotlin offers no correctness/performance benefit.
  A file extension alone is not a completed migration.

## Explicit limitations

After Alpha03 signing completed, this overlay compiled successfully using Kotlin/Java symbol interop against the exact integrated Alpha03 source/classes. Native host tests and ABI inspection passed as recorded below; full integrated visual and Towns regression/signing still remain for the release. Existing V1 tolerated odd legacy states are intentionally not tightened
without a separate migration decision. `GameSnapshot.toJson()` detaches
mutable script/checklist arrays returned by old Java gameJson; consumers audited
as reads/export and archive snapshots. No consumer should depend on mutating
that serialized result to mutate live fields.


## Isolated verification evidence

- Kotlin source + Java facade compile: PASS (warning only).
- `javap -public | sort` API comparison: exact match, all four classes `GrimoireData`, `Player`, `Reminder`, `Role`.
- `GameStateParity`: baseline 5/5 (23.389s), candidate 5/5 (28.753s); all eight exact canonical digest fixtures match. The test checks the 30-item history bound, 12-item archive cap, 26 exact invalid import rejections, byte-exact quarantine, legacy state defaults and no private reveal replay.
- `Upgrade`: write synthetic Alpha03 fixture 1/1 (24.134s), hydrate/reload candidate 1/1 (17.438s).
- `OfflineReferencesSpec`: exact baseline 2/2 (23.796s), candidate sequential repeat 2/2 (20.880s). All 181 offline almanacs, update rollback, durable art fetched exactly once, active-script prewarm, no Glossary import, cold role art and Town public art snapshot passed. A prior concurrent candidate run failed with a 3s preview Future timeout; the isolated repeat passes without source changes. Both logs preserved.
- Public ABI and V1 save schema unchanged; no original user save, signing material, shared source or production database accessed.
