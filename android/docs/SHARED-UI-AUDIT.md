# Shared native UI audit, Alpha05

The purpose of unification is consistent user-visible behavior and less reallocation, not eliminating every context-specific screen.

| Surface | Observation | Direction |
| --- | --- | --- |
| Official character reference | Glossary had MainActivity sheet/inline, script previews opted into a separate ScriptTools window; both assembled the same character content. | Canonical character panel and common tabs, preserving parent/modal and contextual actions. |
| Native setup, picker and bag | NativePicker previously constructed multiple CharacterViewer instances per render, including one per inventory role. | Reuse one scoped viewer per render; keep selection callbacks, copies, and privacy constraints. |
| Glossary list | CatalogAdapter reused outer rows but discarded their card views and callbacks during a rebind. | Retain measured row/card instances, rebind stable keys and generation-gate image callbacks. |
| Homebrew directory | PageAdapter ignored recycled row; theme/ability presentation diverges from CharacterViewer. | Adopt reusable public display spec, not synthetic saved/private role state. Keep online browse separate from offline saved data. |
| Saved Scripts | Each query change rebuilt the entire list and AsyncCatalogueLogo views. | Diff retained stable script IDs and normalized title/author search, preserve Home-linked reorder semantics. |
| Towns public roster | A separate read-only PublicCharacter presentation. | Share display component where useful without exposing private ST roles, notes, or reminders. |
| Script creator export | Character draft export duplicates part of ScriptTools export UI despite common codec. | Share options and native export surface, retain draft validation and creator actions. |
| Settings sliders | Shared visual SliderStyle but repeated commit/debounce wiring. | Common commit-on-release listener, preserving theme reconstruction versus in-place setting update. |

Shared already: CharacterViewer art, token skin/engraving, script identity composition, QR generation, public/private asset policy and appearance palette. The browser player page is a separate client and must remain so. The local-only Towns mode gates older messaging routes; these aren't counted as currently user-visible duplicates. 

## Alpha06 verified implementation updates
- Glossary: retained one native card/image across 181 sequential adapter binds; Homebrew retained one card/row across 24 binds. New role data, selection callbacks and artwork generations rebound correctly.
- Saved & Discover: native script card controller retains identical cached rows across refreshed responses; view changes don't refetch. Actual sheet/PDF viewport and roster are shared, tested against frozen Java implementation.
- All Settings and Appearance body/route controllers native Kotlin, using one deferred slider commit handler.
- Corner policy: ordinary controls no longer evaluate arbitrary ancestor corners while drawing. Deliberate inset surfaces opt into uniform measured subtraction, explicit joined pieces retain explicit component radii; 418 ordinary/25 joined actual surfaces audited across three device-width/theme contexts with zero unexpected mixed radii.
