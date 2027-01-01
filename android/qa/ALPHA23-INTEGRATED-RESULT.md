# Alpha23 integrated verification

- Android package com.pocketgrimoire.nativegrimoire, version 9.0.0-alpha23 (80140), minimum SDK 26. Signed APK 29,545,441 bytes. SHA-256 e69da312b87628ecf897757523ed57f1d2b8312a8b27ebfae075c8ba10d0c208. Original signing identity preserved. ZIP CRC verified.
- All handwritten Android production source is Kotlin (2,903,155 bytes including the generated logo profile, 0 Java bytes).
- Native Android renderer: 88 Grimoire, arrangement, support, reminder, cover, tablet focus, info-token and setup cases; 89 catalogue, Settings, navigation, appearance, Town, logo and adaptive presentation cases.
- Initial integrated runs identified two outdated expectations: square ≥300px demon artwork and Archives opening a separate root tab. Both tests were updated for the intended behaviour, preserving actual small-scale legibility/alpha checks and requiring the same Settings scene through navigation. Both three-case targeted rechecks passed on the unchanged signed APK. Total: 177 distinct cases passing with corrected tests.
- NavigationHistory23Spec verifies visit-order Back, archives in place, nested data/archives, close and tablet detail navigation. GrimFocus13Spec checks tablet routing, opacity, pane height, cover sequencing, landscape handles and nested setup actions. New off-centre drag and InfoTextStyle persistence tests passed.
- Fourteen current native README captures rendered and reviewed on compact phone, landscape and portrait tablet. Edition palette samples documented in ALPHA23-EDITION-PALETTES.txt.
- Android 15+ high-refresh preference is a platform hint; physical frame pacing, actual foldable and tablet hardware, and network conditions are not claimed verified. Independent GitHub CI will run on the source commit.
