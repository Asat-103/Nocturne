# Alpha07 — interaction and native architecture

## Launch and visual motion
- The first Home render no longer synchronously composes all script title art or rewrites an unchanged saved state.
- The app-owned splash does not hold a fixed blocking dwell; it fades after its first drawn frame.
- Home and catalogue title artwork share a bounded, visible-first exact raster queue with cached art and an immediately readable Home title. Artwork remains the original resolution.
- The enchanted-style script sheen is continuous, subtle, independently phased and independently timed. Reduced Motion and the shimmer preference disable it; exports remain static.
- Secondary common controls use the regular interface weight. Primary actions and headings retain emphasis.

## Navigation, pages, sheets
- Home and Grimoire are the fixed first and last tab. Optional Wiki is inserted before Grimoire. Movable tabs can be reordered by holding/dragging and using accessible reorder actions.
- The active game chip is joined to its tab outline without moving the bar or impersonating the selected tab.
- Settings predictive back follows logical page direction, independent of the gesture edge.
- Native navigable pages do not advertise a fake sheet handle; true compact script detail, comments, filter and character panels use the shared native bottom-sheet route. Wide inline catalogue detail remains a genuine pane.
- Glossary view changes retain their visible character and header collapse, including when Homebrew is disabled.

## Home and Setup
- Home grid columns stay identical in normal and editing modes. Choose Auto or 2–5 columns in Edit tiles or Settings; Discard restores the previous layout and Done commits it.
- Setup edition tiles retain their actual views and the floating public-script action tray during script changes. Height fits the number of rows, while longer libraries scroll inside the sheet.
- Randomize and Bag continue to share the setup planner and character viewer.

## Grimoire
- 100% face size is a physical 88dp diameter independent of arrangement or seat count, except the unavoidable viewport bound; automatic fit updates the slider's displayed percentage rather than silently changing the meaning of 100%. Moving the slider disables automatic fit. Manual range is 20–160%.
- Player layout editing: centered Edit panel; set the Add reminder control on the left or right; horizontal and vertical dividers with resizable gaps; adjacent character info control.
- Pull tabs clip within the gold board border, drag freely between all four sides, and display a central removal target during drag. Dropping on it removes the pull tab from the layout (the underlying tool remains available).
- More has left Export game, highlighted central Archive & new, and red End game. The reference card shows living count, vote threshold, and base character-type distribution.
- Grimoire toolbar has Settings immediately right of monochrome control.
- Default portable layout schema 7 remains valid; schema 8 includes Home columns, reminder side and auto sizing when customized.

## Scripts and character reference
- Discover search placeholder and search icon are shared with app conventions. The dedicated author page scopes both request and local results to the exact normalized author; empty source pages are labeled honestly.
- Share PDF is prominent; public QR expands in the same sheet. Share as PNG generates real native artwork, with per-page image permissions for multi-page exports.
- Copy JSON and Share JSON preserve public script only, and have compact padded controls.
- One Character sheet route from Glossary, script cards and reference contexts, with Overview / Almanac / Token tabs, per-tab scroll retention and animated content fit.
- 181 official almanacs remain available offline; the Wiki semantic parser preserves prior structured content exactly.

## Kotlin
Native Home/grid/navigation, player layout and Grimoire controls, optical title geometry and asynchronous native logos, Wiki semantic parsing, local authenticated TLS and native radio lifecycle are genuine Kotlin implementations. Browser guest HTML/JavaScript remains its own public client. Source-byte and line counts are both reported; unchanged generated artwork and data do not count as migrated behavior.
