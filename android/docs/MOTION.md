# Nocturne motion notes

Keep the familiar physical grimoire materials rather than imitating translucent glass. Motion should communicate contact, continuity and spatial ownership.

- For position and scale, use short, interruptible motion that starts from the current rendered value. A new tap must retarget the existing indicator, not jump to the destination before animating backward.
- Give direct manipulation an immediate, restrained press deformation and a slightly elastic return; never shrink the touch target or delay the action. Keep color and opacity transitions bounded, with no overshoot.
- Animate the shared component once rather than independently animating every selected tab. Keep page content, navigation and private panels in their correct physical layers.
- Respect app Reduce Motion and Android animation settings. Avoid opaque blur, constant background motion, heavy effects or new animation dependencies.
- Test rapid consecutive taps, cancellation, predictive Back, adaptive rails, and one continuous press/drag gesture in addition to settled screenshots.

References: [Material 3 motion](https://m3.material.io/styles/motion), [Material 3 Expressive motion theming](https://m3.material.io/blog/m3-expressive-motion-theming), [Apple WWDC: Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/). The inspiration is responsive touch behavior, not a visual reskin.
