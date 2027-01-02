# Beta 3 integrated verification

Version 9.0.0-beta3, code 80150, original installation signer.

## Interaction changes

- Radial hold, Add hold and Add double-tap settings are numeric fields with 50–1000 ms sliders; values stay synchronized, validated and saved. App radial default is 100 ms independent of Android's device timeout, Add defaults to 250 ms; System timing is explicit. Existing values are clamped to the custom range.
- Character-linked reminder radial Show opens the actual source character privately, including script-only homebrew roles; general reminders have no misleading role shortcut. Shrouded players gain Use Ghost Vote / Restore Vote using common state and undo paths. Checked shroud icon in radial and player panel.
- Compact navigation indicator retargets from current rendered position without a destination flash. Rail/fold selection uses interruptible bounded ink fades; predictive Back freezes the running indicator. Shared segmented controls flex slightly, press feedback compresses and elastically returns with app/system reduced-motion support. See [motion notes](../docs/MOTION.md).
- Home long press begins edit mode in place and retains the original touch target, allowing one continuous anchored drag, cancellation, auto-scroll and accessible resize/reorder. Done persists changes; Discard does not.

## Verification

- All four isolated Kotlin overlays compiled; concurrent native readers were stopped because of disk contention, not app deadlock. Final full signed build compiled successfully.
- Final matching integrated native run: 65/67 passed initially. Only the two new mid-animation assertions failed because the paused native Choreographer did not advance frames from the test looper. Both initial no-flash checks passed. Revised tests seek the actual production animator's playback time, assert intermediate rendered position/opacity, continuous retarget, second intermediate movement and exact settle. Both passed (2/2), so all 67 cases verified. No production source or APK changed during retest. Evidence `20270102-162913-35256/result.log` and `20270102-163445-33352/motion-only.log`.
- Independent candidate CI [53287937320](https://github.com/Asat-103/Nocturne/actions/runs/53287937320): 120 Storyteller tests passed, 187/189 controls passed; same two stale clock fixture assertions only. Final tag CI reruns the corrected verification.
- Native tests cover actual setting entry and Add hold, reminder/ghost radial actions and source-role privacy, shroud art, compact and rail retargets, Home phone drag/commit and tablet cancel, accessibility reorder, previous Home regressions and all 14 README visuals; stable screenshot exports are byte-identical.
- Kotlin 3,029,059 bytes (66,132 generated logo-profile), Java 0; Android production 100% Kotlin. APK `Nocturne-9.0.0-Beta03.apk`, 29,857,228 bytes, SHA-256 `dc5ab8ad85cbcca9593e5e566dc9f1ab2909d6668fc3571b8ac4c6a4313ef721`. Original signer SHA-256 `ec53113257be0cdfaea89f3ef10d172776bf6021274d4e0c103b9bf63930dd94`; signature v2/v3, ZIP CRC and package/version verified.
- No installed emulator or physical device frame-rate measurement this version. Physical gesture feel, foldable hardware and multi-device Town checks remain part of stable readiness.
