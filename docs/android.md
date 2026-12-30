---
title: Android developer guide
---

# Build LearnHarness for Android

This guide targets Linux. For installation on your phone, use the [quick start](user/getting-started.md). For a CI build from your own fork, run **Actions → CI → Run workflow** and download the `learnharness-apks` debug artifact from the Android job.

## Build from source

Use the same tools as [.github/workflows/ci.yml](https://github.com/vyas-devgna/learnharness-android/blob/main/.github/workflows/ci.yml). You need Node.js 26, npm, Java 17, Android SDK 36, Android NDK `29.0.14206865`, Python 3, and Rust 1.99.1 with the `aarch64-linux-android` target. Install `binutils`, `libarchive-tools`, `patchelf`, and `gnupg` on Ubuntu. Set `ANDROID_HOME` to the SDK. The runtime build needs network access for checksum-pinned inputs.

```bash
npm ci
npm run build
node scripts/build-server.mjs
python3 android/prepare.py
./android/gradlew -p android testDebugUnitTest assembleDebug lintDebug
```

Find the split and universal debug APKs in `android/app/build/outputs/apk/debug/`. Both include ARM64 runtime libraries. [Inspect the APKs and reproduce CI](android/testing.md).

For local Android development, install the APK using your own test setup. If using ADB on a voluntarily connected device, launch with:

```bash
adb install -r android/app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
adb shell am start -n io.github.vyasdevgna.learnharness/ai.learnharness.android.MainActivity
```

A debug APK uses a debug certificate. Use a separate test profile or back up first if you already have a signed release on the device. [Signing and updates](android/release.md)

## Refresh the pinned runtime

Termux is a rolling repository and may remove old package versions. In response to a verified package-availability failure, refresh the lock intentionally:

```bash
python3 android/prepare.py --update-lock
```

The tool verifies the Termux `InRelease` signature using the checked-in archive keyring, checks the corresponding package-index digest, and verifies the package architecture, filename and hash before updating the lock. The ARM64 Node runtime and native libraries stay bundled. CI rebuilds and verifies both APK variants. Review the lockfile changes and native compatibility before publishing.

## Where to look next

- [Runtime and security boundaries](android/runtime.md)
- [CI, mobile browser checks, and device evidence](android/testing.md)
- [Versioning, signing, and release runbook](android/release.md)
- [Performance baseline and measurement](android/performance.md)
- [Web and Electron development](development.md)
