---
title: Encrypted backup, migration, and updates
---

# Encrypted backup, migration, and updates

A backup carries sessions, knowledge graph data, preferences, and prompt overrides. It does not carry provider secrets or subscription sign-ins. Android cloud backup and device transfer for the private app profile are disabled.

## Create a backup

1. Go to **Settings → General → Backup** and choose **Create**.
2. Enter a password of at least 12 characters and keep it somewhere you can recover.
3. Save the encrypted file using the Android document picker. Pick a destination you can open after uninstalling the app, such as Downloads or a storage provider you trust.

## Set up automatic backups

Open **Automatic encrypted backups** under Backup and restore, enter a backup password, and choose a writable folder. LearnHarness creates a backup on setup and the first time you open the app after a week. **Back up now** creates another copy on demand. Android Keystore protects the saved password on this installation. Keep your own copy of the password for restore on another phone. Each backup creates a dated file. Manage any older copies from the folder you chose.

## Move from the debug edition

1. Create the backup in the old edition. Keep the old app and the encrypted file.
2. Install the signed edition from the [Android Releases page](https://github.com/vyas-devgna/learnharness-android/releases). The old app used `ai.learnharness.android`. The signed edition uses `io.github.vyasdevgna.learnharness`, so both can be installed during the transfer.
3. Open the signed edition and choose **Settings → General → Backup → Restore**. Select the file, enter its password, and review the preview. Use merge to preserve existing data in the destination. Use replace only when you intend to overwrite the destination profile.
4. Open a previous session, check your graph and preferences, then reconnect providers. Once you have confirmed the restore, you can remove the old edition.

## Update a signed installation

Use **Settings → General → Check for updates** or open the releases page. Install a newer signed APK over the existing signed edition. Android checks the app ID, signing certificate, and version. Create a fresh backup before a pre-release update.

For optional update tracking, add `https://github.com/vyas-devgna/learnharness-android` in [Obtainium](https://wiki.obtainium.imranr.dev/sources/). Enable pre-releases and select the signed ARM64 APK. Avoid older assets ending in `-debug.apk`, which belong to a different signing track.

Developers can verify an APK's certificate against the [published fingerprint](https://github.com/vyas-devgna/learnharness-android/blob/main/android/release-cert.sha256). [Release verification](../android/release.md)
