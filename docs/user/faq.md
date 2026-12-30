---
title: Android FAQ
---

# Common questions

**Does it need a desktop or a LearnHarness account?**

The Android app includes its server and uses whichever AI provider you connect. You can open locally stored sessions without a separate LearnHarness account.

**Can it teach offline?**

Your stored learning records live locally. Provider sign-in, new model responses, and model-backed extraction require internet access.

**Will my learning records sync to another phone?**

Use the [password-encrypted backup and restore flow](backup-and-upgrade.md) to move them. Reconnect providers on the destination.

**Why is there a universal APK if it still needs ARM64?**

Gradle creates a universal variant, but the project currently builds native runtime libraries only for `arm64-v8a`. Choose ARM64 unless you have a reason to compare the two variants.

**Is this the upstream developer's mobile app?**

This is an unofficial, independently maintained Android adaptation of [Amos Blomqvist’s LearnHarness](https://github.com/amosblomqvist/learnharness).

**Where do I ask for help?**

Start with [Troubleshooting](troubleshooting.md) or file an [issue](https://github.com/vyas-devgna/learnharness-android/issues).
