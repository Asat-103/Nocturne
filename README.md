<div align="center">
<img src="android/screens/nocturne-wordmark.png" alt="Nocturne — An Unofficial Grimoire App" width="520">
<p><strong>An Android grimoire for running Blood on the Clocktower in person</strong></p>
<p>Android 8+ · V9 Alpha 11 · Kotlin + Java 17</p>
<p><a href="https://github.com/Asat-103/Nocturne/releases"><img src="https://img.shields.io/badge/DOWNLOAD-LATEST%20RELEASE-5c456c?style=for-the-badge&amp;logo=android&amp;logoColor=white" width="320" alt="Download Nocturne"></a>a></p>p>
  <p><a href="#your-table-in-one-place">Overview</a> · <a href="#take-a-closer-look">Screenshots</a> · <a href="#made-for-the-table">Features</a> · <a href="#build--explore">Build</a> · <a href="#credits">Credits</a></p>
</div>

## Your table, in one place

Nocturne brings the Storyteller's private board, player reveals and public script reference together on one Android device. Choose an edition or import a script, deal roles, and move through the night with reminders and character information close at hand.

## Take a closer look

<p align="center">
<img src="android/screens/phone-home.png" alt="Home" width="150">
<img src="android/screens/phone-grimoire-dark.png" alt="Midnight grimoire" width="150">
<img src="android/screens/phone-glossary.png" alt="Glossary" width="150">
<img src="android/screens/phone-grimoire-parchment.png" alt="Parchment grimoire" width="150">
<img src="android/screens/phone-appearance.png" alt="Appearance settings" width="150">
</p>
<p align="center"><sub>HOME · MIDNIGHT · GLOSSARY · PARCHMENT · APPEARANCE</sub></p>

## Made for the table

### 1. Set up the game

Choose the script and characters for your table, then distribute roles.

- **Scripts:** Pick an edition or import a custom script. Custom scripts get dynamically generated skull logos.
- **Homebrew:** Discovery is optional, so you can choose whether to include it.

### 2. Run the grimoire

Arrange seats on the Storyteller's private board, track deaths and ghost votes, and attach reminders as the game unfolds.

### 3. Explore the reference

Read character abilities, open physical-style tokens, and consult the official almanacs alongside the public script reference.

### 4. Make it yours

Customize the app's appearance, including themes such as Midnight and Parchment.

## Towns

Towns connects the table through a local session. Players can open a browser-based player view served by Nocturne over shared Wi-Fi or a hotspot while the Storyteller runs the grimoire. Internet sync and physical-device/radio reliability remain unverified.

## Before you begin

> **V9 Alpha 11 is in development.** Export a backup before installing the alpha. It shares an Android application ID with the 8.5.17 beta; a build signed with the original key replaces the beta, and Android usually blocks a downgrade.

## Build & explore

The [Android project](android/) contains the mobile app. Follow the [Android guide](android/README.md) to build it, or explore the [development and release guide](DEVELOPMENT.md).

<details>
<summary>Development history</summary>

## V9 · Alpha 11

Refines tactile token interaction, variable board geometry, connected game-status chip, script-logo shimmer and selectable historical-ink artwork for custom info cards.

## V9 · Alpha 10

Focused UI polish: grimoire arrangement customization, named appearance presets, compact character reference and token reminders, setup interaction, catalogue navigation, and historical ink artwork. Windows UI regression testing uses the pinned native renderer.

## V9 · Alpha 09

A focused visual/reference refinement: analogous script-logo shimmer, single-card almanac identity and ability, Summary first and Information last, collapsible glossary groups, draft-aware creation actions, equal-width heading-font choices, and a single corner preview. A native Windows build workflow is documented in [BUILD-WINDOWS.md](android/BUILD-WINDOWS.md).

## V9 · Alpha 08

Alpha 08 improves the tablet Storyteller workspace and gameplay, with ongoing Kotlin migration. [Main](https://github.com/Asat-103/Nocturne/tree/main) holds the 8.5.17 beta. The two versions share an Android application ID. **Export a backup before installing the alpha.** A build signed with the original key replaces the beta, and Android usually blocks a downgrade.

| Area | What to try |
| --- | --- |
| Home | Start a game, leave during a draw and return. The desk adapts to the session and keeps hidden roles off the home screen. |
| Navigation | Rotate a phone or open the app on a tablet. Wider layouts give scripts their own scroll area alongside the game controls. |
| Grimoire | Align seats and compare 100%, 120% and 140%. Floating controls leave the full board available for placement. |
| Homebrew | Open an unsaved character on a script and in its panel. Both views can share one pending image request. |

The new Kotlin UI uses Android Views. The native grimoire uses Canvas and Kotlin geometry. The shared bag solver, adaptive window policy, corner geometry, duration lifecycle and Home desk are now Kotlin. Remaining legacy Java view and transport code still runs beside the new Kotlin game models, persistence, Town authority, character panels and PDF rendering. This is not yet an all-Kotlin rewrite. See the [architecture and verification guide](android/README.md) for the migration boundary and tests.

## Alpha 08 changes

- Portrait tablets use a full-width adjustable inspector; landscape uses a supporting pane. The two-tap Grimoire/Home round trip remains consistent. The Grimoire cover covers the board only.
- Gardener-style Towns role assignments preserve the concealed shared draw and the one-time private role reveal. Traveller tokens reveal neither alignment.
- Visible night ranks are contiguous and limited to in-play roles. Support and Traveller reminders are included, with a recent-use carousel, compact custom creation, and double-tap Add.
- Setup uses a data-driven rule interpreter and a constrained, variety-aware bag picker. Ambiguous setup rules are flagged for manual review. Supplemental characters no longer shrink the script's fit-to-screen roster.
- Additive official publisher catalogue updates make supported new roles and edition data available without a new APK, while keeping historical definitions and offline saves intact. Community scripts default to All; the Glossary defaults to Curata.
- Three-step onboarding, settings close/back semantics, three-column phone Home, context-specific panel editing, keyboard Done actions, and warning-coloured archive.
- Shared native icon, reorder, resize, selection, density and Info layout controls migrated to Kotlin. The app remains mixed Kotlin/Java; Android is the only native target.

[Development and release guide](DEVELOPMENT.md) · [Alpha 08 test report](android/qa/ALPHA08-INTEGRATED-RESULT.txt)

## Alpha 07 changes

- Home artwork loads through the shared bounded native raster queue, with an immediate readable title and a nonblocking launch transition. Script-logo shimmer is continuously animated and independently timed.
- All character references share the native character sheet; Overview, Almanac and Token preserve their own scroll state as the sheet adjusts its height. Native full pages no longer display a misleading drag handle.
- Adjustable Home columns and persistent tile sizes, movable navigation tabs between Home and Grimoire, and a joined game indicator. The portable layout format retains legacy backups.
- Stable physical token scale, optional automatic fit reflected in the slider, resizable horizontal/vertical player-layout spacers, left/right reminder placement, and a drag-to-remove pull-tab target.
- Share PDF, PNG and public QR from the shared script sheet; exact author-scoped discovery and retained Setup edition selection.
- Native logo geometry, Wiki semantic parsing, local TLS and radio orchestration, Home navigation and more native layout controls have been migrated to Kotlin. Browser client assets remain independent.

## Alpha 06 changes

- Kotlin now holds the majority of Android source bytes, including after excluding the generated logo profile payload. It is still a mixed Android application until the remaining Java activity and transport/controller code is migrated.
- Shared native player, night order, board, information-token, catalogue, settings, window/lifecycle, browser host and local TLS logic.
- Uniform standalone surface corners, deliberately concentric nested surfaces and explicitly joined edges; clip-only Grimoire layers no longer cast unintended Android elevation shadows.
- Sticky character tabs, compact collapsed almanac with non-repeating facts, readable flavour text and rounded native tables. All 181 official references remain available offline.
- Original subtle Pocket Grimoire leaf-patterned cover restored as the only cover. Retired experimental cover choices migrate without invalidating old saves; their artwork and picker have been removed.

## Alpha 05 changes

Native game and role models, setup and catalogue data, character panels, private token reveals, PDF rendering, layout backups and Town authority/codec now use Kotlin. Scrollbars are removed, catalogue gesture reversals are corrected, reminder controls condensed, and nested corners follow measured insets. The cover uses attributed archival art and artist-authored smoke simulation. See the Android provenance document.

## Alpha 04 changes

This architecture checkpoint replaces substantial Java components with Kotlin: state and preference codecs, transactional storage, script export, Homebrew directory controllers, character views and native almanac composition, token rendering primitives, design controls and Towns durable persistence. The UI and offline assets remain intentionally unchanged, apart from the small verified scroll/cover corrections. Local native parity fixtures compare exact old/new save data, JSON, QR and PDF Pictures. CI now also builds the complete Android app with an ephemeral development signing key.

## Alpha 03 changes

- Compact catalogue scope/sorting, shared momentum and improved header transitions.
- Reworked grimoire geometry and display controls; four accent-aware animated cover looks; staggered script-logo shimmer.
- Rich native character almanacs, compact sharing, themed panel scrollbars, integrated Towns feature cards and four-stop corner slider.
- Kotlin migration continues in independent vertical slices with save and wire-format compatibility.

## Alpha 02 changes

- Restored V8-style Home with animated collapsing title and responsive game actions.
- Persistent floating Setup actions; equal-width Randomize and Bag controls.
- Corrected unintended transparency during transitions; retained translucent pull handles and opaque opened panels.
- 181 verified official almanacs available on first launch; update them from Settings > Data & backups. Bundled snapshot is for private personal use only.
- Shared, durable Homebrew artwork retention for loaded and saved scripts, with bounded prefetch and cache deduplication.

## Included from 8.5.17

The script editor has more room between fields. **Share script** opens with both option groups visible and the same draggable sheet as the other tools. The glossary and settings pages support a live preview during Back. Status messages appear near the top, away from the bottom action bar.

Floating tabs no longer reserve a strip of the board. Player names use the interface font and an outlined background. Zoom applies directly to the token face, so 120% and 140% stay distinct even in a crowded town. At high zoom, tokens can overlap on small boards.

Homebrew art loads from supported wiki image references without requiring a separate character import. Views waiting for the same image share the request. Unsupported hosts keep the fallback icon.

### Earlier changes in 8.5.16

Seat rotation now advances by 90°. The glossary starts as one alphabetical list, with **Make Script** beside the display controls. Saved script names and actions are usable while logos load. The character panel adds a token view, and small-screen setup keeps the three core editions and Import in one row.

The [Android project](android/) contains the mobile app. The [Towns benchmark](TOWNS-BENCHMARK.md) at the repository root is a separate manual test environment with its own pinned source snapshot. Running it does not build or publish an APK.

</details>

## Credits

Nocturne is an unofficial community project based on [Pocket Grimoire](https://github.com/Skateside/pocket-grimoire). Blood on the Clocktower belongs to The Pandemonium Institute. See [artwork and font provenance](android/ASSET-PROVENANCE.md), the [Android license](android/LICENSE) and [transport notices](android/assets/towns-transport/). Keep private builds and signing keys out of Git.
