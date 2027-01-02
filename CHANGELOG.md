# Changelog

Changes are grouped by installable release, newest first. V9 is the current native Android series; V8 is the historical beta series. [Download releases](https://github.com/Asat-103/Nocturne/releases).

Back up your games and preferences before updating. APKs signed with the same installation identity can update in place; Android may prevent downgrades. Individual source-linked releases begin with 8.5.16. The older APK archive is preserved for historical reference.

## 9.0.0 Beta 5: Script exports and setup

- Player and Storyteller script sheets are now separate by default, with an optional detailed First Night and Other Nights sheet. Printed night icons invert for turning the paper; digital exports remain upright.
- Unified PDF/PNG options, preview and sharing, combined JSON actions and a discreet Nocturne credit on each generated page.
- The setup script grid adapts to display size and expands while keeping the selected script and Select Characters action anchored.
- Stable tile drag haptics, accurate initial Glossary position, tidier Town artwork and aligned feature cards.

**Verification:** 52 native regression tests passed; real two- and four-page PDFs and four high-resolution PNGs generated on installed Android. [Integrated results](android/qa/BETA05-INTEGRATED-RESULT.md).

## 9.0.0 Beta 4: Continuous navigation

- A retained tab bar morphs between regular navigation and the Grimoire controls. Settings covers the entire workspace, then returns to the underlying view.
- Settings is grouped by customization, storytelling and system preferences. Custom Theme expands and collapses with smooth reflow and improved spacing.
- Discover and Homebrew use consistent centered offline states with equal-width actions, and saved content remains available offline.
- Compact saved scripts use readable identity colors, distinct view icons and better spacing between sharing and saving.

**Verification:** 327 native tests and 1,396 official setup assertions passed on [GitHub Actions](https://github.com/Asat-103/Nocturne/actions/runs/53302117182). [Integrated results](android/qa/BETA04-INTEGRATED-RESULT.md).

## 9.0.0 Beta 3: Tactile controls

- Editable delay fields and sliders replace numeric menus. Radial hold now defaults to 100 ms independently of Android's system delay.
- Character-linked reminder shortcuts reveal the source character. Shrouded players gain a ghost-vote shortcut and clearer state cues.
- Navigation indicators retarget smoothly from their current position, with restrained reactive touch feedback.
- Hold and drag a Home script tile in one continuous gesture to begin editing and reposition it.

**Verification:** 67 native cases verified after correcting two paused test-clock assertions. [Integrated results](android/qa/BETA03-INTEGRATED-RESULT.md).

## 9.0.0 Beta 2: Gesture and setup polish

- Independent hold delays for the Add and radial menus in Settings. Radial shortcuts default to 100 ms, while Add retains its 250 ms default.
- The Grimoire setup action stays beneath the moving cover. Board and cover corners follow the selected corner shape.
- The setup script picker fits up to three and a half rows, scrolls for larger libraries, and brings the selected Home script into view.
- Refined the spiral question artwork by reducing and rotating the central mark within the original ornaments.

**Verification:** 80 final native regression tests passed. [Integrated results](android/qa/BETA02-INTEGRATED-RESULT.md).

## 9.0.0 Beta 1: Refinement and wider testing

- Faster radial shortcuts with the original Add hold timing, and stepped token-size sliders with inset endpoint marks.
- Homebrew script references return straight to the catalogue. Homebrew shares the Discover layout options; saved scripts offer three persistent list densities, including a text-only compact list.
- Glossary view changes retain scroll position and the current header state.
- Show Character keeps the character picker open behind the private reveal. Closing the reveal restores the same selection interface without returning to Info.
- Refined Minion and open-hand artwork; updated grasping hand and spiral question motif from supplied references. Artwork credits and redistribution status are documented.

This is a beta prerelease for wider testing, not a stable release. [Integrated verification report](android/qa/BETA01-INTEGRATED-RESULT.md): 66 final native regressions passed and more than 16 minutes of installed-emulator testing across six sizes. Wider physical-device and artwork-rights checks remain open.

## 9.0.0 Alpha 30: Storyteller workflow and copy polish

- Faster, consistent hold gestures; animated seat changes with a Settings toggle; Traveller choices and dual-colour board tokens.
- Aligned Grimoire header controls, lighter navigation labels, smoother Settings background, and larger character type artwork.
- Improved homebrew artwork loading and offline retention across script, character, Night Order and Town views.
- Refined historical Info token artwork, four additional artwork choices and a reversible-token indicator. Cleaner Town artwork and centered features.
- Compact player distribution table and one-page official night order sheets in script PDFs. Setup-choice guidance no longer inflates the rule count.
- Reviewed app and browser interface wording for consistency, clarity and game terminology.

**Verification:** All 70 final focused native regressions passed; compact and 16:9 installed-emulator checks verified Grimoire layout and More-panel operation. [Detailed results](android/qa/ALPHA30-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 29: Seat order, navigation and Info tokens

- Page headers and content slide and fade together; Settings and the navigation controls hold their screen coordinates.
- Automatic visual seat reordering and explicit seat editing preserve player identities and attached reminders. Dense Traveller insertion, scalable labels, central loose tokens and faster radial actions improve board handling.
- Swipe reversible Info previews, with a separate selection check, faster reveals, larger attached artwork and updated compass and Minions art.
- Full team names in Setup alternatives, Clean texture, and clipped cover artwork with corrected Night Order and Notes layering.

**Verification:** 74 initial and 40 final native regressions passed; installed Android emulator navigation confirmed fixed Settings bounds in compact portrait and 16:9 landscape. [Detailed results](android/qa/ALPHA29-INTEGRATED-RESULT.md).


## 9.0.0 Alpha 28: Navigation and board refinements

- Tab headers and script source toggles move with the page; Settings enters over the outgoing page with a fading background.
- New loose reminders appear around the centre of the board. Existing positions and drag-to-gutter behavior remain intact.
- The cover wordmark and caption centre as a group; player reminder-influence halos are clipped to the rounded board.

**Verification:** 44 focused native cases passed. [Detailed results](android/qa/ALPHA28-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 27: Compact portrait Night Order

- Slim tablet Night Order cards keep the role, seat, artwork and completion action in a compact row, displaying more steps without reducing touch targets.
- Actual Android 16 tablet-emulator testing verified in-place upgrades, 16:9 and portrait layouts, covered-board rotation, repeated More-panel closure, and independent unseated-token completion.

**Verification:** Alpha26's independent CI passed 254 native tests. [Alpha27 integrated results](android/qa/ALPHA27-INTEGRATED-RESULT.md) distinguish the installed-emulator checks from real-device beta gates.

## 9.0.0 Alpha 26: Storyteller flow and adaptive polish

- Seat One now follows the actual arrangement as a rotary control. Two-column seating moves around the ends, and attached reminders follow their seats while the arrangement changes.
- Add a character or Traveller to a seat or place an independent, movable unseated token. Waking unseated roles get their own Night Order entry and completion state without changing the player count or public Town information.
- Compact Night Order uses the available inspector width, avoids breaking long role names, and separates unseated identities and instruction controls. Player controls and phase labels use consistent Title Case.
- On large landscape tablets, Setup prioritizes the selectable character list. Player count, split and duplicate options remain one tap away, with the expanded table preserved. View controls use their measured touch-target width.
- Narrow onboarding displays its palette choices more compactly. Saved script thumbnails show a readable title while illustrations load, and long setup-role labels have additional clearance from the gold token leaf.
- Added native 16:9 tablet workflow tests, adaptive geometry checks and an all-character token artwork audit. All 181 official almanacs remain bundled.

**Verification:** [Detailed results](android/qa/ALPHA26-INTEGRATED-RESULT.md). Original signing identity preserved.

## 9.0.0 Alpha 25: Stationary navigation and visual refinement

- One retained navigation bar and Settings control follow Home routes across phone, tablet and fold-aware layouts. Page content moves underneath the stationary header, whose titles and route-specific controls crossfade. Settings retains its top-origin motion.
- Quick predictive Back gestures finish the existing movement instead of jumping to the destination. Nested pages, panels and physical pull gestures use their actual transition paths; private reveal windows remain protected.
- Radial menus open after a 280 ms default hold while longer system touch-and-hold accessibility settings remain respected. The drag threshold and selection semantics are unchanged.
- The Home title gains a small Alpha stage chip, which sits beside the compact wordmark. Settings uses a single Theme heading; Monochrome is last. Parchment reuses quiet fine token-stock grain, with the maximum strength near the former 7% intensity.
- Town feature icons are inline with centered text, including when the phrase wraps. The touch-target regression now checks equal accessible hit areas and distinct visible circle sizes.
- Repository contributor guide and beta readiness checklist document the one-checkout workflow, physical-game checks and release verification.

**Verification:** 173 final native cases passed; fourteen README captures refreshed. Original signing identity preserved. [Detailed results](android/qa/ALPHA25-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 24: Interaction and physical detail

- Token scale controls have step buttons, shorter travel, fewer redraws, and defer persistence until a gesture ends. Script surfaces fade along with Arrange and Display during adjustment.
- Script Reference renders visible roster rows rather than the entire script at once. Share actions remain stable through the panel lifecycle, and search updates are coalesced.
- Information tokens animate reordering, use a larger 9:16 standalone presentation, and offer native floating text formatting. Demon and compass use owner-supplied ink references; Radiant Eye joins the artwork options.
- Draw controls are raised. Desaturation preserves pigment lightness, including the inactive Traveller alignment artwork. Contextual hints are spaced apart and interface labels use Title Case.
- Town feature details are centered. The browser Town Square uses white life markers, a gold Traveller border, purple dead markers and a separate available ghost-vote disc.

**Verification:** 109 native cases passed on the final signed build after a broader 195-case first pass; five browser screen sizes passed. Original signing identity preserved. [Detailed results](android/qa/ALPHA24-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 23: Physical navigation and token polish

- Back follows the visited tab history. Settings opens and closes toward the top, with in-place animated subpages and Saved Games & Archives in the same settings scene.
- Tablet Grimoire panels follow the latest opened tool or token. Portrait focus transitions fade content while moving the fixed canvas; landscape pull tabs default to the left. Cover animation preserves the board until the cover reaches it.
- Setup rules use a compact floating chip, and the Editions panel opens at a useful height. Town feature labels, Home controls and anchored dropdowns have cleaner alignment.
- Info tokens support inline bold, italic and underline, quick double-tap reveal, saved drag ordering, a compact artwork picker and anchored custom actions. Revised public-domain ink artwork improves Demon, Minion and compass readability.
- General reminders use Good Team and Evil Team with compatibility for old saved markers. Dragging preserves the exact touched point; radial labels have slightly more tracking.
- Eight theme-independent palettes, matching parchment material, readable Loric green, and original source-sampled official edition lettering and trim. Category icons remain in headers instead of competing with tile text.
- Android 15+ receives a high-refresh animation hint, allowing system power, display and accessibility policies to remain in control. All production Android source remains Kotlin.

**Verification:** 177 native regression cases passed after two intentional-change fixtures were updated and rerun on the unchanged signed APK. Fourteen fresh README renders reviewed. [Detailed results](android/qa/ALPHA23-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 22: Board interaction polish

- Live board and fine-tune preview share a continuous seat-rotation phase, with larger controls and stable handling of rapid taps.
- Faster hold-to-open radial shortcuts, curved full labels, contextual actions for reminders and support tokens, and standard character reference for support tokens.
- Visual seat insertion preview, including Travellers, with explicit confirmation and stable player identities.
- General Is good and Is evil reminders restored in both tray scopes. Private Traveller tokens keep assigned alignment in colour and the opposite half in grayscale; public reveals remain dual-coloured.
- Animated arrangement disclosures, proportional In game chip corners and a corrected Glossary view chooser. Landscape rail/header alignment and Town's two-column feature grid improve use of space.
- Script discovery uses bounded cancellable requests, transient retry, cached results and clear Saved fallback while preserving strict HTTPS validation.
- Seven illustrated character-type marks appear in grouping, filters, script references, support sections and faint tile accents.

**Verification:** 100 native renderer tests passed on the final signed build. Pure geometry included 6,624 rotation permutations and 25,920 board configurations. Fourteen fresh README images reviewed. Live catalogue API returned 50 scripts in 1.43s from the development PC; device-specific connectivity and frame timing remain physical checks. [Detailed results](android/qa/ALPHA22-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 21: Tactile interface polish

- Radial shortcuts fan out from the actual character token with staggered animation, directional selection and real reminder artwork.
- Open pull tabs retain their icons; cover alignment, keyboard-safe custom reminders and compact overlay gutter grips are refined.
- Fine-tune arrangement gets reachable rotate/reset controls and a first-seat handle. Token scale stays visible when arrangement details are collapsed.
- Night Order uses clearer touch zones and resolves verifiable reminder placeholders to their real tokens, with deliberate quick placement.
- Appearance and onboarding keep display mode separate from colour presets; a single material preview and slider, finer Leather texture and six distinct interface fonts simplify personalization.
- Catalogue tiles show nonzero likes alongside edition and version; Grimoire status chip meets the cell outline, and Traveller references retain both alignments.
- Almanac guidance, section collapsibility, source attribution and rounded Wiki callouts improve native reading. Saved games are now reachable directly from Settings.

**Verification:** 130 native renderer test invocations passed across the Grimoire and appearance/catalogue/reference suites, including a corrected automatic sizing fixture. The anchored radial geometry passed 2,430 cases. All 181 official almanacs verified offline. APK signature preserved; fourteen README renderer exports refreshed. Physical touch/IME and foldable hardware remain separate checks. [Detailed results](android/qa/ALPHA21-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 20: Storyteller polish

- Contextual first-use callouts replace the separate app tour. Hints point to actual controls and can be paused, reset or disabled.
- Setup understands alternative and conditional player splits, support characters and structural rules; Randomize favors legal, varied role combinations and flags Storyteller decisions.
- Hold a player token to reveal configurable shortcuts, while immediate dragging still moves tokens. Dense games adapt their arrangement, and players can be inserted at a chosen seat.
- Grimoire sheet hierarchy and cover clipping are refined. The pull-out reminder gutter overlays the board without resizing it, and reminders can move freely within the gutter.
- Fine-tuning uses dedicated handles; Night Order and More controls use clearer and consistent interaction patterns. Draw confirmations have more breathing room.
- Script export optionally includes first-night and other-night reference sheets and the base player split. The information-token demon icon is a clearer licensed mask.

**Verification:** 60 exact-build native regression tests passed in the prioritized Grimoire, token, adaptive settings and contextual-hint suites. All 181 stored character definitions audited, 1,396 setup assertions and independent CI passed. Ten current README screenshots regenerated. Remaining exact controls/setup/PDF renderer checks are queued for CI retry (Maven rate-limited renderer bootstrap); Android PDF byte export, physical devices and radio links remain separate checks. [Detailed results](android/qa/ALPHA20-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 19: Storyteller controls

- All handwritten Android production code is now Kotlin, including the main Activity and Town transport contracts.
- Pull tabs stack in opening order; notes have explicit save and cancel controls. The shown role appears on the token, with an identity reminder for the actual role.
- Night Order keeps its controls visible, supports compact views and visibility preferences, and excludes shrouded players from board numbering.
- Add gestures respect system double-tap timing with an optional override. The arrangement editor and token scale preview are smoother; an optional reminder gutter keeps loose tokens within reach.
- Draw layout adapts to the keyboard, bluffs can include in-play roles, and the Storyteller can arrange seats before a simultaneous Town draw. Town replaces Towns throughout the app.
- A skippable, replayable animated app tour explains interaction gestures.

**Verification:** All 149 integrated regression cases passed after targeted corrections and reruns; final signed build passed the 26-case controls/pull/screenshot suite and seven adaptive settings tests. All ten freshly rendered README screenshots match the integrated candidate. Six actual Android emulator More open/close cycles passed. APK: 28,774,267 bytes; SHA-256 `7f6d2ee88cacc55a4302073e45e1df53d0c51f39eca840363199899df7302fea`. Physical radio, foldable and ARM64 checks remain separate. [Detailed results](android/qa/ALPHA19-INTEGRATED-RESULT.md).

## 9.0.0 Alpha 18: Kotlin migration

- Native production source passes 95% Kotlin by bytes, including after generated logo data is excluded. No duplicate Java implementations are retained.
- Shared panel and navigation lifecycle, tablet Grimoire and pull tabs, setup and distribution, archive and backup flows, and Town networking and private role delivery now use Kotlin controllers.
- Existing games, settings, themes, artwork and interaction patterns are preserved. This is primarily an architectural update, not a visual redesign.

**Verification:** 95 native regression tests across the matching signed APK, including a five-client loopback TLS Town game, 1,344 adaptive geometry cases and 504 themed QR decodes. Ten freshly rendered README screenshots match Alpha17 pixel-for-pixel. The original installation certificate is retained. Physical devices, radio links and native ARM64 SimpleX start-up remain separate checks. [Detailed results](android/qa/ALPHA18-MIGRATION-CHECKPOINT.md).

## 9.0.0 Alpha 17: Grimoire hotfix

- Fixed an unintended Activity exit when closing More, resetting the visual arrangement editor or releasing its spacing slider.
- Existing games, layouts and appearance preferences are preserved.

## 9.0.0 Alpha 16: Native polish and Kotlin migration

- QR codes now use the active theme's accent and background, with a clear quiet zone and a maximum tablet display size. Tap a code to switch contrast if a phone camera needs conventional polarity.
- Script-logo shimmer is more subtle, and the Home manage-scripts icon is smaller.
- The information-token editor opens with front-side controls; reverse-side fields are available through a collapsed section.
- More closes through a shared route on tablets, restores the correct panel after rotation, and cancels stale animation work. Logo cache eviction uses stable metadata to prevent a concurrent sorting crash.
- Native script and logo rendering, Homebrew import and offline storage, character references, role draws, selected Town transport components and shared UI controls move to Kotlin. The migration continues; Java interfaces and large implementation boundaries remain where needed.

**Verification:** 103 matching-build native regression tests passed, plus 7 native screenshot and renderer checks. 504 themed QR palette/size combinations decoded; original signing identity retained. Kotlin is approximately 80% of production source bytes; migration continues. Physical camera and foldable checks remain separate. [Detailed results](android/qa/ALPHA16-INTEGRATED-RESULT.txt).

## 9.0.0 Alpha 15: A more considered tablet experience

- Landscape keeps a large grimoire and a slim, permanent Storyteller inspector. Flat portrait tablets use the existing pull tabs to reveal an adjacent narrow inspector while the board and its tokens retain their size. Cover and active panel state are retained during rotation.
- Tablet navigation controls form centered groups with consistent touch targets. Night Order is clearly labeled. The parked portrait inspector no longer exposes clipped controls.
- The More panel editor validates its draft, restores its parent safely, and supports reorder, save, reset and discard.
- Reminder tokens are grouped into in-play, not-in-play and custom sections. Small, medium and large are genuinely distinct sizes; search, recents and setup controls remain reachable.
- Scripts, Glossary, Wiki, Homebrew, Settings, onboarding, setup, draw and Towns receive tablet-specific refinements to spacing, control sizes, search placement and content presentation.
- Six curated historical plates replace low-resolution or clipped information-token artwork and typographic symbols. Saved messages remain intact; retired explicit artwork choices render without artwork.
- Towns features Augustin Hirschvogel's 1545 village church etching, sourced from the National Gallery of Art Open Access collection and rendered as transparent themed ink.

**Verification:** 86 integrated native checks passed on the initial combined candidate, including a 1,344-case adaptive layout matrix. Final artwork and portrait peek refinements passed 29 targeted native checks. The original reported More crash could not be reproduced; reorder and animated parent restoration now have explicit regressions. Physical foldable and tablet frame-pacing tests remain separate. [Detailed results](android/qa/ALPHA15-INTEGRATED-RESULT.txt).

## 9.0.0 Alpha 14: Clearer Storyteller controls

- One landscape grimoire rail brings Night, Notes, Info, Add, More and Home together. The duplicated inspector toolbar is removed, leaving more room for the active panel.
- Only the active tool is highlighted. Portrait tablets retain their stacked layout with Night and Notes in the supporting pane and a single Info control.
- Explicitly assigned pull tabs and saved quick-tool order are preserved. The animated workspace focus and covered-board state remain intact.
- The Home script grid uses an edit icon to open Manage scripts directly. Add script opens the Scripts tab without opening the import panel.

**Verification:** 18 native renderer regressions passed, including the Home management flow, custom placements, tablet and phone geometry, animated focus and covered state recreation. Physical tablet testing remains ongoing. [Detailed results](android/qa/ALPHA14-INTEGRATED-RESULT.txt).

## 9.0.0 Alpha 13: A grimoire in focus

- Landscape tablets switch between a board-focused workspace and a larger Storyteller panel with a responsive, interruptible animation. Tap an area or use the focus control; drags and scrolling do not switch focus.
- The live board and open panel stay mounted during the transition. The familiar portrait layout and hinge-safe layouts are retained.
- The grimoire cover now follows the exact canvas dimensions as the workspace changes. Covered state and the active player panel are restored across configuration recreation.

**Verification:** 17 of 18 initial integrated cases passed, followed by 5 of 5 targeted checks with the corrected recreation fixture. The 1,344-case adaptive geometry matrix passed. Real tablet animation performance still needs a hands-on check. [Detailed results](android/qa/ALPHA13-INTEGRATED-RESULT.txt).

## 9.0.0 Alpha 12: Built for bigger screens

A dedicated adaptive-layout release for Storytellers who prefer tablets and foldables, while retaining the familiar phone experience.

- The grimoire gives the board priority on landscape tablets, with a compact supporting seat roster. Portrait tablets use a stacked board and adjustable inspector.
- Home has a dedicated game station and a responsive script library; navigation rails take up less room.
- Scripts and Glossary use bounded list/detail panes where space allows, with less oversized artwork, clearer search and compact actions.
- Settings, onboarding, setup, character panels, dialogs and private reveals use layouts selected for their actual available space. Setup can place configuration and character selection side by side.
- Towns uses a more purposeful native layout and responsive player browser views for the town square, draw and reveal.
- Separating hinges, window resizing, larger text and short landscape layouts receive dedicated handling. Game data and the existing navigation and customization behavior are preserved.

**Verification:** Native renderer and geometry regression cases, Android emulator phone-to-tablet resizing and installation, and five browser viewport checks passed. Physical tablet/foldable, keyboard and network testing remain ongoing. [Detailed results](android/qa/ALPHA12-INTEGRATED-RESULT.txt).

## 9.0.0 Alpha 11: Tactile tokens and finer control

- Character tokens respond to touch with tilt; the reference fits ordinary tokens and their reminders together where space permits.
- Improved grimoire arrangement controls, including rotation, stretching and even spacing, with a larger visual adjustment surface.
- Script-logo shimmer affects coloured pigment rather than white skull artwork, with independent timing and visible hue shifts.
- Custom information cards can use a selection of historical-ink illustrations; attached character tokens remain readable.
- Refined the in-game navigation indicator, board visibility while adjusting token scale and editor reliability.

## 9.0.0 Alpha 10: A more personal grimoire

- Named theme presets, custom colour controls and smoother settings and onboarding.
- Interactive board arrangement controls and more consistent control placement across the grimoire.
- Better token reference and reminder layout, concise almanac pages and script navigation improvements.
- Refined setup transitions, script import labels, home editing and visual feedback.
- Themed information cards use sourced historical ink artwork rather than placeholder shapes.

## 9.0.0 Alpha 09: A clearer character reference

- Script-logo shimmer now shifts toward analogous colours rather than a plain white highlight.
- Character almanacs consolidate name and ability into a single lead card, with Summary first and Information last.
- Glossary groups collapse, and Make Script becomes Open draft once a draft exists.
- More consistent heading-font choices, spacing and appearance previews.
- Native Windows build tooling is documented for reproducible development.

## 9.0.0 Alpha 08: More useful at the table

- Tablet Storyteller workspaces adapt to portrait and landscape; the grimoire cover covers the board independently of private panels.
- Towns supports Storyteller-assigned roles while preserving the shared concealed draw and one-time reveal.
- Night order badges use contiguous in-play ranks. Support and Traveller reminders appear in the tray, with recent reminders and faster custom creation.
- Setup interprets structured player-count modifiers and uses a variety-aware bag picker; ambiguous rules remain available for Storyteller review.
- Supported official catalogue updates are additive, preserving offline saves and historical character definitions.
- Three-stage onboarding, clearer settings navigation, three-column phone Home and more consistent editing and keyboard actions.

## 9.0.0 Alpha 07: Consistency and flexibility

- Shared character sheets unify the Overview, Almanac and Token tabs across entry points.
- Faster home artwork loading, continuous title shimmer and less blocking during launch.
- Adjustable Home columns and tile sizing, reorderable navigation, and a connected in-game indicator.
- Direct token scale, adjustable player-panel spacing and left/right reminder placement; pull tabs can be dragged to a removal target.
- Script sharing supports PDF, PNG and public QR, and author pages use exact author-scoped results.
- Continued Kotlin migration of title geometry, layout and local connectivity components.

## 9.0.0 Alpha 06: One visual language

- Standalone and nested rounded surfaces follow consistent corner geometry.
- Removed unintended elevation shadows around clipped grimoire surfaces.
- Character almanac sections are compact and collapsed by default, with less repeated information, readable flavour text and native tables.
- Restored the original subtle patterned grimoire cover as the sole cover; older cover preferences migrate.
- Kotlin becomes the majority of Android source bytes, while the application remains a mixed Kotlin/Java project.

## 9.0.0 Alpha 05: Native foundations and refined controls

- Shared native Kotlin game models, catalogue data, character panels, private reveals, PDF rendering and Towns authority logic.
- Removed visible scrollbars, condensed reminder creation and corrected catalogue gesture reversals.
- Improved nested corner treatment.
- Experimented with attributed archival cover artwork and artist-authored smoke simulation. These cover alternatives were retired in Alpha 06.

## 9.0.0 Alpha 04: A stronger native architecture

- Moved persistence, preferences, script export, Homebrew directories, character views, almanacs, token primitives and design controls into Kotlin.
- Preserved the existing UI, saved-game format and offline assets.
- Corrected small scrolling and cover issues.
- Added native parity fixtures and an independent CI build with a development signing identity.

## 9.0.0 Alpha 03: A more coherent interface

- Compact catalogue sorting and scope controls with improved scrolling and header transitions.
- Refined grimoire geometry, display controls and staggered script-logo shimmer.
- Rich character almanacs, more compact script sharing and improved Towns feature cards.
- Introduced experimental animated cover options and a configurable corner-shape slider.
- Continued migration to Kotlin while retaining save and local wire-format compatibility.

## 9.0.0 Alpha 02: Restored flow and offline references

- Restored the familiar Home desk with animated title collapse and responsive game actions.
- Floating setup sharing actions remain accessible across both setup tabs; Randomize and Bag align.
- Corrected unintended transparency in panel transitions while preserving translucent pull handles.
- Added native bundled official character references with update controls.
- Shared Homebrew image retention reduces duplicate requests and preserves artwork for saved and imported scripts.

## 9.0.0 Alpha 01: The first V9 rebuild

- First playable native Kotlin rebuild stage, using Android Views with a separate grimoire geometry engine and existing Java integration.
- Session-aware Home desk and adaptive navigation with the familiar role-draw flow.
- Floating board controls, direct token scaling and flexible seat arrangements.
- Shared in-flight Homebrew artwork requests for character panels and script rosters.
- Preserves V8 game persistence and the existing Towns foundation.

## 8.5.17 Beta: Refined Storyteller workflow

- More room in the script editor and improved share-sheet layout.
- Consistent draggable sheets and predictive back previews in Glossary and Settings.
- Status messages avoid bottom action controls.
- Floating tabs no longer reserve a strip of the board; names use the interface font and direct zoom stays distinct at different percentages.
- Supported Homebrew artwork can load directly from an imported script without a separate character save.

## 8.5.16 Beta: Character reference and browsing

- Character tokens rotate in 90-degree increments and character panels include a token view.
- Glossary opens in alphabetical order, with Make Script beside the display controls.
- Scripts remain usable while logos load, and setup fits the three core editions plus Import on small screens.
- Improved Homebrew role artwork retention, native character reference and offline almanac support.

## V8 legacy archive (8.5.0–8.5.15)

The archive preserves the original beta APKs that led to the V9 native rebuild. This is not a collection of rebuilt packages. The archive tag is an index pointer rather than an exact source commit for every binary; the included SHA-256 manifest identifies the files.

Milestones from the documented beta series:

| Release | Main development milestone |
| --- | --- |
| 8.5.6 | Native grimoire and Towns verification; substantial layout and gameplay testing. |
| 8.5.7 | Shared character viewer, themed QR codes, customizable script tiles, setup/share actions. |
| 8.5.8 | Improved optical title-logo composition and print-ready script reverse covers. |
| 8.5.9 | UI and visual polish iteration toward the integrated Towns workflow. |
| 8.5.10 | Integrated local Towns, automatic draw view, Storyteller day/night controls and ghost-vote indicators. |
| 8.5.11 | Further Homebrew browsing, grimoire customization, privacy and artwork refinements. |
| 8.5.12–8.5.13 | Iterative visual and interaction fixes, including the red Nocturne N launcher direction. |
| 8.5.14 | Native Homebrew almanac, offline saves, compact navigation and updated token materials. |
| 8.5.15 | Initial adaptive tablet/foldable workspaces, fold awareness and recoverable save handling. |

The earliest 8.5.0–8.5.5 binaries remain in the archive; exact feature-by-version records have not been reconstructed. [Legacy APK archive](https://github.com/Asat-103/Nocturne/releases/tag/archive-v8.5.0-15).
