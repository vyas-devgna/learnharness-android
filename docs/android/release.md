---
title: Android release and signing
---

# Android release and signing

Official assets in this repository's Android release track use application ID `io.github.vyasdevgna.learnharness` and a persistent APK signing certificate. This GitHub distribution is independent of Play Store distribution. A changed app ID or certificate can prevent upgrades. See the [user migration guide](../user/backup-and-upgrade.md).

## Release checklist

1. Update `versionCode` and `versionName` in [the Android Gradle file](https://github.com/vyas-devgna/learnharness-android/blob/main/android/app/build.gradle). Increment the integer code. Use names such as `0.4.1-android.5-rc.1`, where the Android component matches the code.
2. Push verified changes to `main`. Record its SHA and wait for all CI jobs for that SHA, including **Android release signing**. Debug artifacts use a different certificate and are for development.
3. Download `learnharness-signed-apks` and verify `SHA256SUMS.txt`. Compare the certificate on both APKs with the [public fingerprint](https://github.com/vyas-devgna/learnharness-android/blob/main/android/release-cert.sha256).
4. Tag the verified SHA once. Publish a GitHub pre-release with the ARM64 APK, universal APK, checksum file, and QA evidence. Link the previous tag and explain migration or hardware verification limitations.
5. Download the public assets and verify their hashes. Check that the release and tag point to the tested revision.

## Signing key custody

The upstream repository uses `LH_ANDROID_KEYSTORE` and `LH_ANDROID_KEYSTORE_PASSWORD` in the `android-release` GitHub Actions environment, restricted to `main`. The first is a base64-encoded PKCS#12 keystore with alias `learnharness`. The password opens the keystore and key. The verifier compares the public fingerprint with the committed pin. The signing job keeps the keystore in a temporary file and excludes it from artifacts.

Keep a recoverable encrypted copy of the keystore and independently keep its password in a trusted recovery location. On the provisioning Windows machine, the encrypted PKCS#12 and a Windows-user-bound DPAPI password record are in the maintainer's local app data. The DPAPI record requires the original Windows user profile. GitHub Actions secrets are write-only and cannot serve as a recovery copy. Keep a second recoverable copy before a broad public launch.

## Distribution

Use the [official Android developer-verification guidance](https://developer.android.com/developer-verification) for current regional requirements and registration options. Installation eligibility and policies vary by device. GitHub signing and Android developer verification are separate.
