# Beta readiness

Feature scope is essentially complete for a first Android beta. Prioritize reliability, consistency and tactile interaction over additional features. The candidate remains an alpha until the following real-device checks are complete.

## Device checks

- Install the signed update over the previous release, verifying current game recovery, Settings, offline saves and no duplicate installation.
- On a compact Android phone and a portrait/landscape tablet, open every top-level tab, Settings, and return in visit order; test predictive Back, gestures, keyboard and larger text. Check 60/90/120Hz where hardware supports it and Reduced Motion.
- Play through three games across at least two distinct Towns. Use the actual Storyteller device and multiple real browser players, including iPhone Safari where available. Test shared WiFi and hotspot separately, role draw, gardener assignment, seat changes, late Traveller, shroud, ghost vote, public script, night/day, disconnect/rejoin and ending. Confirm no private role, bag or alignment leaks. Test with airplane mode after a saved script is prepared.
- Cover/uncover Grimoire during rotation and panel changes; exercise radial shortcuts, reminder attachment/gutter, edit info tokens, custom text styling, script share and QR scanning. Verify private panels and token reveals cannot appear in unintended places.

## Release gate

Record actual device models, OS versions, window sizes, observed failures and steps to reproduce. Fix blockers and rerun failed paths. Keep versioned signed APKs and immutable source tags, a green independent CI, fresh README captures and exact source provenance. Native renderer and emulated browser results alone do not establish physical frame timing, RF, camera or actual keyboard behavior. Public release licensing and F-Droid compliance need separate review; do not assume upstream art is licensed simply because a source is public.

The source checkout is the single source of truth. Do not fork a second local working copy; commit each verified change and leave clear regression evidence. Android remains the target; do not port until user asks.
