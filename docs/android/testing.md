---
title: Android testing and evidence
---

# Android testing and evidence

## What CI checks

| Job | Evidence |
| --- | --- |
| Typecheck, tests, lint | TypeScript, the Node test suite, ESLint, and documentation links |
| Standalone on Linux, Windows, and macOS | Local production builds, platform-native renderer tests, and standalone provider/server smoke tests. Linux also checks 21 phone and tablet widths across four routes, simulated Android bridge actions, and initial JavaScript budgets. |
| Android debug APK | Android JVM unit tests, Gradle builds and lint, packaging Python tests, manifest and ARM64 native payload inspection |
| Android release signing | On upstream `main`, the non-debuggable split and universal APKs are signed and checked against the repository certificate fingerprint after the validation jobs succeed |

## Inspect an APK

```bash
apk=android/app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
apkanalyzer manifest application-id "$apk"
apkanalyzer manifest version-name "$apk"
apkanalyzer manifest min-sdk "$apk"
apksigner verify --print-certs "$apk"
python3 android/verify_apk.py --application-id io.github.vyasdevgna.learnharness "$apk"
python3 -m unittest android.tests.test_verify_apk android.tests.test_prepare
```

Repeat the inspection for the universal variant. Android CI checks application ID with `apkanalyzer`; the Python verifier checks the ZIP, runtime checksum, private-data exclusion, ARM64 ELF headers and load alignment. Check the exact SHA and release assets in the relevant [CI run](https://github.com/vyas-devgna/learnharness-android/actions/workflows/ci.yml).

For a signed release APK, add `--aapt2 /path/to/android/build-tools/36.0.0/aapt2` to the Python command. AAPT2 resolves the launcher icon from the compiled resource table because release packaging shortens resource paths.

## Browser and hardware evidence

Use synthetic data when testing the web UI. [The mobile QA record](../mobile-ux.md) documents the earlier portrait, landscape, short-window and keyboard simulation results for `android.4`. Build and check this revision separately.

```bash
node scripts/build-server.mjs
LH_TEST_CHROME=/usr/bin/google-chrome LH_MOBILE_CAPTURES=mobile-captures node scripts/smoke-android-web.mjs
```

Set `LH_TEST_CHROME` to your Chromium or Edge executable. The screenshot directory is optional. The browser tests cover share-to-draft, deferred Settings, reading bridge requests, simulated backup status and manual update states. They use local fixtures and a fake Android host bridge.

Physical checks on earlier builds include a Xiaomi 2411DRN47I (Android 16) and a contributor report for a POCO M6 5G (Android 15). Earlier Android 15 translated-emulator diagnostics used an ARM64 runtime through `libndk_translation`. These reports are historical. Current release checks use CI and desktop Chromium. OEM keyboards, TalkBack, document pickers, legacy-to-signed restore, renderer recovery, and native home-screen actions require validation on physical devices.
