<div align="center">

# Nocturne

**An Android grimoire for running Blood on the Clocktower in person**

[![Android 8+](https://img.shields.io/badge/Android-8%2B-453253)](android/AndroidManifest.xml)
[![V9 Alpha 01](https://img.shields.io/badge/V9-Alpha_01-AC7734)](android/README.md)
[![Kotlin and Java](https://img.shields.io/badge/Kotlin_%2B_Java-17-453253)](android/kotlin/)

[Build the app](android/README.md) · [Explore the source](android/src/com/pocketgrimoire/v2/nativeapp/) · [Run the Towns benchmark](TOWNS-BENCHMARK.md)

</div>

| Choose a script | Run the town | Check a character | Browse the glossary |
|:---:|:---:|:---:|:---:|
| ![V9 home screen with edition tiles](android/screens/s0.png) | ![Seven seats around the grimoire](android/screens/nboard.png) | ![Fortune Teller token and ability](android/screens/stoken.png) | ![Single-column glossary in light mode](android/screens/n6.png) |

Nocturne keeps the Storyteller’s private board, player reveals and public script reference on one device. Pick an edition or import a script, deal roles, then move through the night with reminders and character information close at hand.

## At the table

- **Setup** — Choose the script and characters, then distribute roles. Homebrew discovery is optional.
- **Grimoire** — Arrange seats, track deaths and ghost votes, and attach reminders. A player’s shown role can differ from their actual role.
- **Reference** — Read an ability, open the physical-style token or consult a downloaded official almanac. Search Discover with `@author` or tap a byline to filter by author.
- **Towns** — Share a local player view over a common Wi-Fi network or hotspot. Internet sync remains unverified.

## V9 · Alpha 01

This branch is the first playable stage of the Kotlin rebuild. [Main](https://github.com/Asat-103/Nocturne/tree/main) holds the 8.5.17 beta. The two versions share an Android application ID. **Export a backup before installing the alpha.** A build signed with the original key replaces the beta, and Android usually blocks a downgrade.

| Area | What to try |
| --- | --- |
| Home | Start a game, leave during a draw and return. The desk adapts to the session and keeps hidden roles off the home screen. |
| Navigation | Rotate a phone or open the app on a tablet. Wider layouts give scripts their own scroll area alongside the game controls. |
| Grimoire | Align seats and compare 100%, 120% and 140%. Floating controls leave the full board available for placement. |
| Homebrew | Open an unsaved character on a script and in its panel. Both views can share one pending image request. |

The new Kotlin UI uses Android Views. The grimoire uses Canvas and a separate geometry engine. Existing Java screens, game persistence and Towns remain in use. See the [architecture and verification guide](android/README.md) for the migration boundary and tests.

## Included from 8.5.17

The script editor has more room between fields. **Share script** opens with both option groups visible and the same draggable sheet as the other tools. The glossary and settings pages support a live preview during Back. Status messages appear near the top, away from the bottom action bar.

Floating tabs no longer reserve a strip of the board. Player names use the interface font and an outlined background. Zoom applies directly to the token face, so 120% and 140% stay distinct even in a crowded town. At high zoom, tokens can overlap on small boards.

Homebrew art loads from supported wiki image references without requiring a separate character import. Views waiting for the same image share the request. Unsupported hosts keep the fallback icon.

### Earlier changes in 8.5.16

Seat rotation now advances by 90°. The glossary starts as one alphabetical list, with **Make Script** beside the display controls. Saved script names and actions are usable while logos load. The character panel adds a token view, and small-screen setup keeps the three core editions and Import in one row.

The [Android project](android/) contains the mobile app. The [Towns benchmark](TOWNS-BENCHMARK.md) at the repository root is a separate manual test environment with its own pinned source snapshot. Running it does not build or publish an APK.

## Credits

Nocturne is an unofficial community project based on [Pocket Grimoire](https://github.com/Skateside/pocket-grimoire). Blood on the Clocktower belongs to The Pandemonium Institute. See [artwork and font provenance](android/ASSET-PROVENANCE.md), the [Android license](android/LICENSE) and [transport notices](android/assets/towns-transport/). Keep private builds and signing keys out of Git.
