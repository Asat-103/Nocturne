# Nocturne adaptive layouts (Alpha12)

The same native activity and game model serves phones, tablets and foldables.
The viewport is the fitted, measured navigation host in physical pixels, not
the device model or an assumed orientation. Configuration screen dp is a
bootstrap hint. Keyboard-only height changes are transient, not a reason to
recreate the active scene.

## Shared policy

- AdaptiveWindow: compact <600dp, medium 600-839dp, expanded >=840dp. A
  supporting workspace also considers height, available content width and a
  separating hinge. The compact landscape rail is deliberately maintained for
  the established Home/Grimoire round-trip.
- Physical chrome: 76dp rail reservation, 48dp minimum touch target, 16dp
  tablet content gutter. UI/text scale affects content and layout choices but
  does not multiply the rail reservation. Wide catalogue panes use physical
  minima; narrow panes use the compact detail route rather than stretching
  content or squeezing inaccessible controls.
- AndroidX WindowManager separating features create safe panes. Single-pane
  destinations select an unobstructed pane; two-pane destinations use the
  actual hinge gap. Transient dialogs choose a safe area, use task-specific
  width profiles, and do not straddle the fold. Private reveals retain an
  opaque whole-window backdrop.
- On window changes, logical routes and selection keys are retained, the
  board workspace is captured/restored, and the first-run wizard retains its
  unsaved draft closure. Private reveals intentionally return to safe state.

## Screen compositions

- Home: a game station (brand, current/new/saved games) alongside a bounded
  script library. Sparse landscapes center both groups; longer lists scroll.
  Auto layout chooses tile columns from pane width; explicit user sizes and
  drag/edit behavior remain.
- Grimoire: playing board first, bounded supporting inspector; portrait uses
  a stacked board and an adjustable inspector. The default inspector shows
  useful public seat names/status; character identity is explicit opt-in.
  Covering the board and hiding private panels remain independent.
- Scripts, glossary, wiki and homebrew catalogues: list/detail only when
  room is sufficient. Compact artwork/header, meaningful role rows, visible
  search, small bounded actions or wrap when necessary. Single-pane portrait
  glossary gets its own two-column default, without rewriting phone settings.
- Settings: bounded master/detail layout and visual groupings on wider panes;
  preview controls are compact and one-pane layouts remain scrollable.
  Onboarding is still three draft-based stages.
- Setup and transient screens: split configuration and role picker only where
  a usable right pane exists. Bounded native dialogs, readable character
  reference and private token displays, adaptive draw grid. Phone behavior
  remains the compact implementation.
- Towns: native landing and host workflow use a bounded single-pane layout or
  separate content/actions on wide screens. Player browser layouts adapt to
  portrait/landscape and differ for draw, reveal and town square. Browser
  segment CSS is a fallback; actual segmented-browser behavior requires
  hardware testing.

## Reference and regression

Android Views guidance: https://developer.android.com/develop/ui/views/layout/responsive-adaptive-design-with-views
Canonical supporting/list-detail layouts: https://developer.android.com/develop/adaptive-apps/guides/canonical-layouts
Adaptive quality criteria: https://developer.android.com/develop/adaptive-apps/quality-guidelines/adaptive-app-quality/tier-2

See qa/ALPHA12-INTEGRATED-RESULT.txt for actual tested viewport/profile and
release status. Native Robolectric graphics produces Android-view screenshots,
not physical-device input latency, system keyboard behavior or hinge hardware.
