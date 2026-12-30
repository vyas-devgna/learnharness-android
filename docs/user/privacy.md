---
title: Privacy and data flow
---

# Privacy and data flow

| Data | Where it goes |
| --- | --- |
| Sessions, graph, settings, and saved credentials | The Android app's private profile. Clearing app data removes the profile. Saved provider credentials are protected by Android's app sandbox. |
| Model prompts, relevant context, and selected attachments | The provider involved in that request. Background roles and web tools can use additional configured providers. Check the selected models and tools before sharing private material. |
| Browser sign-ins | The provider's login page in the system browser. LearnHarness stores the resulting connection locally. |
| Dictation with Deepgram | Microphone audio streams to Deepgram when you start that dictation mode. |
| On-device dictation and read aloud | Android recognises speech locally when it provides an on-device service. Read aloud uses an offline Android voice. |
| Release check | GitHub receives an ordinary release-list request when you tap **Check for updates**. The app does not send the contents of your profile with that request. |
| Documents and backups | The files you select or save with Android's picker. If you choose a cloud storage provider, that provider can store the exported file. |
| Automatic backup password | Encrypted by a key from Android Keystore in the app profile when you enable automatic backups. Backup files use the password you supply for portable restore. |

The project adds no product analytics or crash-report upload. Android and services you connect may have separate privacy terms. Read those terms before connecting accounts or sending sensitive material.

## Removing and moving data

- Remove a provider connection in **Settings → Providers**. For account-wide revocation, use the provider's own settings.
- Remove sessions or sources in LearnHarness. An export or copy outside the app remains wherever you saved it.
- For a device move or uninstall, [create and verify an encrypted backup](backup-and-upgrade.md) first. After you uninstall, Android removes the private profile.

For a suspected vulnerability, use the [private reporting instructions](https://github.com/vyas-devgna/learnharness-android/security/policy).
