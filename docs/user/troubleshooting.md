---
title: Troubleshooting Android
---

# Troubleshooting Android

| Symptom | What to try |
| --- | --- |
| Android refuses to install the APK | Confirm Android 13+ and ARM64. Download the ARM64 asset from GitHub Releases again if the file may be incomplete. For a signing conflict, keep the current app installed and [follow the migration guide](backup-and-upgrade.md). Device verification requirements vary. See [Android's developer verification reference](https://developer.android.com/developer-verification). |
| The app stays on the startup screen | The first launch extracts the runtime. Check that the phone has free space, keep LearnHarness open, and use the retry action if startup fails. Keep your backup before clearing storage. |
| Provider sign-in loops or returns to a blank page | Finish on the same phone, leave the system browser open until the provider returns, and inspect the provider row after returning to the app. Check whether your account supports the selected provider and model. |
| The first lesson asks for model setup again | Choose Strong, Cheap, and Vision in setup. If a selected model is unavailable, connect its provider or choose a model that you can use. |
| A lesson stalls or fails when offline | Existing stored records are local. Generation, model-backed import, and provider sign-in need connectivity. Reconnect and retry from the same session when the UI offers a retry. |
| Export or restore fails | Use a document provider with free space and a writable destination. For restore, use the original encrypted file and password. Review any validation error before trying replace. |
| LearnHarness stops in the background | Android can stop data-sync services. LearnHarness also stops its local runtime after an idle grace period. Open the app and check the session and activity before submitting the same request again. |

When filing an [Android bug report](https://github.com/vyas-devgna/learnharness-android/issues/new?template=android_bug_report.yml), include the APK version, whether it was signed or debug, Android version, device model, and steps with expected and actual outcomes. Redact keys, connection tokens, personal prompts, and paths. The developer [runtime guide](../android/runtime.md) identifies local diagnostics.
