<p align="center">
  <img src="android/app/src/main/res/drawable-nodpi/app_icon.png" alt="" width="88">
</p>

# LearnHarness for Android

**Learn a topic, test your understanding, and build a personal knowledge graph on your phone.**

LearnHarness starts by asking what you already know. It uses your answers to shape the lesson, offers practice, and links ideas across sessions. Bring a question, share a passage from another Android app, or import your own notes.

[Download for Android](https://github.com/vyas-devgna/learnharness-android/releases) · [Start your first lesson](docs/user/getting-started.md) · [Help and documentation](docs/index.md)

[![CI](https://github.com/vyas-devgna/learnharness-android/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/vyas-devgna/learnharness-android/actions/workflows/ci.yml)

## Install and start

1. On an **Android 13+ ARM64** phone, download the `arm64-v8a.apk` from [Releases](https://github.com/vyas-devgna/learnharness-android/releases). Open the APK and follow Android's installation prompts.
2. Open LearnHarness. Under **Settings → Providers**, connect a supported subscription or add your own API key. Select models for the Strong, Cheap, and Vision slots when prompted.
3. Start a lesson. Try “Teach me how spaced review helps me remember concepts” or share a passage from your browser and edit it before sending.

The app runs its server and stores learning records on your phone. Lessons that use AI send relevant content to your selected provider over the internet. Provider account requirements and costs vary. This project adds no product analytics. Read the [privacy guide](docs/user/privacy.md).

> **Coming from an older Android build?** Create a password-encrypted backup in **Settings → General → Backup**. The signed edition uses a new Android app ID. Install it alongside the old edition, restore the backup, and check your sessions before removing the old app. [Migration and updates](docs/user/backup-and-upgrade.md)

## Explore

| If you want to… | Start here |
| --- | --- |
| Learn a topic and revisit it later | [Lessons and practice](docs/user/lessons-and-practice.md) |
| Connect a provider or choose models | [Provider setup](docs/user/providers.md) |
| Import course notes and explore connections | [Knowledge graph and notes](docs/user/knowledge-graph.md) |
| Fix installation, sign-in, or startup | [Troubleshooting](docs/user/troubleshooting.md) |
| Build or test the Android app | [Developer guide](docs/android.md) |
| Report a defect or help with a change | [Contributing](CONTRIBUTING.md) |

## See it in use

<p align="center">
  <img src="docs/assets/mobile/lesson.png" alt="A lesson about how plants turn light into stored energy, with a Read aloud control" width="240">
  <img src="docs/assets/mobile/share-to-draft.png" alt="A new lesson draft with buttons to add text shared from Android or dismiss it" width="240">
  <img src="docs/assets/mobile/settings-and-backup.png" alt="Android update and encrypted backup controls in General settings" width="240">
</p>

Mobile Chromium captures with sample learning data and a simulated Android bridge.

## Project and license

This is an independent, unofficial Android adaptation of [LearnHarness by Amos Blomqvist](https://github.com/amosblomqvist/learnharness), maintained by Vyas Devgna. See the [upstream showcase discussion](https://github.com/amosblomqvist/learnharness/discussions/472), [credits](CREDITS.md), and [AGPL-3.0-only license](LICENSE).
