# Alpha29 integrated release verification

## Changes

- Page-owned headers, wordmarks and content animate their common parent rather than independent header fragments. Settings gear and Home navigation remain stationary. Nested Town pages without their own Settings action do not retain the landing control.
- Logical seats follow deliberate player-token swaps and visual reordering. Arrangement retains roster order and attachment identities. Explicit seat editing and a dense, width-fitting insertion picker remain available. Name sizes are capped; new loose tokens use the nearest unobstructed board-centre position. Linked Town projections use stable player IDs.
- Radial hold defaults to 250ms while respecting extended system accessibility settings. Radials draw above pull handles without elevating the private board; support characters without reminders omit unavailable shortcuts.
- Reversible info-card previews swipe perpendicular to catalogue scrolling; selected cards use a stronger gold border and separate check chip. Attached artwork is larger and lower; full reveals flip in 340ms. Compass and three-skull Minions assets derive from owner-supplied ink references, with provenance qualifications preserved.
- Setup alternatives use full team-coloured names. Clean is the final surface texture (saved key unchanged). Control-limit toast is Maximum Reached. Moving cover art clips to its mating silhouette, and tab-launched Night Order/Notes surfaces remain above the cover close rail.

## Verification

Final APK: 29,725,745 bytes; SHA-256 682bc365b1bf0512071ef96c30599f3aafce217b6db3195891c80e7ac5a7ae16; package com.pocketgrimoire.nativegrimoire, version code 80146, Android v2/v3 signature verified using the existing installation certificate; ZIP CRC passed. All production Android source remains Kotlin (2,987,217 bytes including generated profile).

Initial integrated candidate: all 74 focused native tests passed, covering navigation, cover, seat insertion and swap, radial actions, Info, setup, appearance and screenshots. The final rebuild adds a nested-Town gear visibility correction and associated regression. All 40 final native tests passed on that exact rebuild, covering affected navigation, Town, adaptive tablet controls, and 14 refreshed README captures. The two suites overlap.

Installed the final signed APK over Alpha15 on the read-only Android 16 Medium Tablet emulator, retaining its prior current game and home arrangement. App launched with version code 80146. In a 411x820dp emulated compact portrait window and a 1280x720dp 16:9 landscape window, visited Home, Scripts, Glossary, Town (compact), Settings and Back using actual controls. All 13 measured navigation states had identical Settings bounds within their respective orientation (compact [698,64][794,160], tablet [2436,66][2532,162]); the app stayed in the same process across resizing and routes. The read-only emulator was shut down; no user-game images were published.

Software-emulated rendering reported 4355 frames and 577 janky frames (13.25%, median 32ms, 90th percentile 46ms). This is not evidence of real-device frame timing or lag-free animation. The API37 phone emulator did not come online; the compact window was tested on the Android tablet emulator. Physical phone/tablet/foldable, keyboard, camera and multi-device Town checks remain beta gates.

