# Native Windows build

Use Python 3.11+ from PowerShell:

    python android/build-windows.py --preflight
    python android/build-windows.py "F:\BotC\Nocturne\Releases\Nocturne-9.0.0-Alpha12.apk"

The script defaults to the portable Android SDK 35.0.0 and Kotlin 1.9.24 in the sibling Development Tools directory, and the installed JDK 22. Paths can be overridden with --sdk, --kotlin, --jdk, and --private-signing. SDK/API and Kotlin compiler versions match the existing Linux build entrypoint. Packs must pass their repository SHA256 manifest before extraction; unpacked assets, build intermediates and APKs are not source files.

Signing uses the existing installation identity only. On other machines supply the original private keystore via GRIMOIRE_SIGNING_KEY and the matching environment variables GRIMOIRE_KS_PASS and GRIMOIRE_KEY_PASS. Do not check credentials, signing keys or the historical private archive into Git. If the original key is not available, the script fails instead of producing an incompatible update. For Steve's local backup, existing credentials are recovered without extracting or printing them and the APK signing certificate is verified.

## Native UI regression tests on Windows

After compiling, run from the repository root:

    python android/qa/renderer/run-windows.py --bootstrap
    python android/qa/renderer/run-windows.py HomeNavigationAlpha07Spec LogoShimmerSpec

The signed build is not changed. The pinned Maven runtime is cached in the sibling Development Tools directory. Checksums are verified; screenshots and logs remain under ignored android/out/native-tests. Real-device animation and radio testing remain separate.

For isolated native UI edits, the runner also accepts --overlay android/out/<compiled-classes> before the test names. Overlay classes take precedence over the baseline build; use a complete signed rebuild for release verification.

If the portable resource linker stalls, use --aapt2 with the absolute path to an installed compatible Android SDK aapt2. The verified --resume-linked recovery mode accepts only a resource-only linked APK whose version and asset inventory match the current build; it runs the normal compiler, DEX and original signing steps.
