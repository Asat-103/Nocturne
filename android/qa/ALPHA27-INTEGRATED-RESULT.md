# Alpha27: final portrait Night Order polish

## Change

On a slim tablet inspector, a single-player Night Order card previously placed the role and seat above a separate full-height row for the artwork and completion mark. These controls now share a compact composition. The role title and seat still have distinct tap zones; the completion control remains at least 48dp. Waking unseated roles remain independently checkable, and all Night Order modes use the same existing game state.

## Actual Android runtime validation

A temporary read-only Medium Tablet AVD running Android 16/API 36 was booted and resized to 2560×1440 at 320dpi (1280×720dp, before system insets), then rotated to 1440×2560 (720×1280dp). This was an installed APK, distinct from Robolectric.

- Alpha15 updated in place to Alpha26, retaining an eight-seat saved game and customised Home tile sizes. Alpha26 then updated to Alpha27, retaining that same game and the new unseated token and its completion state.
- Four repeated More open/close cycles retained the app's process. Grimoire cover remained opaque across rotation and the portrait inspector could be focused and reopened with the pull tab.
- A duplicate Poisoner was added without a seat. Eight actual seats remained; the new independent wake step could be marked complete without changing the seated Poisoner's state.
- The old portrait card's role/completion centers differed by 198 physical pixels; the final installed Alpha27 card differs by 48 pixels, removing a whole unnecessary row. Actual Android screenshots and accessibility bounds confirmed the improved layout.
- Cold launch reported 2.64 seconds for Alpha26 and 2.39 seconds for Alpha27 on the software-rendered headless emulator. The sampled Alpha26 transition sequence had 149/289 janky frames (51.56%, 50th percentile 18ms, 90th 61ms). This is not a physical Lenovo performance benchmark; actual hardware frame pacing remains a beta gate.
- The read-only emulator session was closed without saving persistent emulator changes. Real user test screenshots are kept out of the public source repository.

## Independent verification

Alpha26's exact source CI passed 254 native tests, all 181 offline almanacs and native token faces, 2,304 adaptive geometry cases, 1,396 setup-rule assertions and cross-version Town compatibility checks: https://github.com/Asat-103/Nocturne/actions/runs/53178239938.

The following physical-device gates remain: touch and animation frame pacing, keyboard behavior, foldable hardware, camera scanning, and actual multi-device games over shared WiFi/hotspot. See [beta readiness](../docs/BETA-READINESS.md).

## Signed build

- APK `Nocturne-9.0.0-Alpha27.apk`, 29,697,073 bytes; SHA-256 `799cb1f35555e585867bddf5314eae892c9bbc90b213688a4968cc61ead0203a`. Package `com.pocketgrimoire.nativegrimoire`, versionCode 80144, versionName 9.0.0-alpha27. ZIP CRC and original signing identity verified. Handwritten production source: 2,970,592 Kotlin bytes, zero Java bytes.

- Exact final native build: 37 Storyteller/Setup/Grimoire/portrait Night Order tests plus 17 catalogue, adaptive, token artwork and README tests, all passed (54 total). The 2,304-window geometry matrix and all 181 token renders passed again. All fourteen README captures regenerated and visually reviewed; their stable images matched the prior release.
