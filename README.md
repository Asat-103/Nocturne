<div align="center">

# Nocturne

**An Android grimoire for running Blood on the Clocktower in person**

[![Android 8+](https://img.shields.io/badge/Android-8%2B-453253)](android/AndroidManifest.xml)
[![Beta 8.5.17](https://img.shields.io/badge/Beta-8.5.17-AC7734)](android/README.md)
[![Native Java](https://img.shields.io/badge/Java-17-453253)](android/src/)

[Build the app](android/README.md) · [Explore the source](android/src/com/pocketgrimoire/v2/nativeapp/) · [Run the Towns benchmark](TOWNS-BENCHMARK.md)

</div>

| Choose a script | Run the town | Check a character | Browse the glossary |
|:---:|:---:|:---:|:---:|
| ![Dark home screen with edition tiles](android/screens/s0.png) | ![Seven seats around the grimoire](android/screens/nboard.png) | ![Fortune Teller token and ability](android/screens/stoken.png) | ![Single-column glossary in light mode](android/screens/n6.png) |

Nocturne keeps the Storyteller’s private board, player reveals and public script reference on one device. Pick an edition or import a script, deal roles, then move through the night with reminders and character information close at hand.

## At the table

- **Setup** — Choose the script and characters, then distribute roles. Homebrew discovery is optional.
- **Grimoire** — Arrange seats, track deaths and ghost votes, and attach reminders. A player’s shown role can differ from their actual role.
- **Reference** — Read an ability, open the physical-style token or consult a downloaded official almanac. Search Discover with `@author` or tap a byline to filter by author.
- **Towns** — Share a local player view over a common Wi-Fi network or hotspot. Internet sync remains unverified.

## What changed in 8.5.17

The script editor has more room between fields. **Share script** opens with both option groups visible and the same draggable sheet as the other tools. The glossary and settings pages support a live preview during Back. Status messages appear near the top, away from the bottom action bar.

Floating tabs no longer reserve a strip of the board. Player names use the interface font and an outlined background. Zoom applies directly to the token face, so 120% and 140% stay distinct even in a crowded town. At high zoom, tokens can overlap on small boards.

Homebrew art loads from supported wiki image references without requiring a separate character import. Views waiting for the same image share the request. Unsupported hosts keep the fallback icon.

### Earlier changes in 8.5.16

Seat rotation now advances by 90°. The glossary starts as one alphabetical list, with **Make Script** beside the display controls. Saved script names and actions are usable while logos load. The character panel adds a token view, and small-screen setup keeps the three core editions and Import in one row.

The [Android project](android/) contains the mobile app. The [Towns benchmark](TOWNS-BENCHMARK.md) at the repository root is a separate manual test environment with its own pinned source snapshot. Running it does not build or publish an APK.

## Credits

Nocturne is an unofficial community project based on [Pocket Grimoire](https://github.com/Skateside/pocket-grimoire). Blood on the Clocktower belongs to The Pandemonium Institute. See [artwork and font provenance](android/ASSET-PROVENANCE.md), the [Android license](android/LICENSE) and [transport notices](android/assets/towns-transport/). Keep private builds and signing keys out of Git.
