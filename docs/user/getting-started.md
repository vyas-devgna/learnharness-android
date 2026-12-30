---
title: Install and start a lesson
---

# Install and start a lesson

You need an Android 13 or newer phone with an ARM64 processor, internet access for model use, and a supported provider account or API key. A desktop server and Termux are not required.

## Install the app

1. Open [Android Releases](https://github.com/vyas-devgna/learnharness-android/releases) on your phone. Choose the newest signed pre-release and download its `arm64-v8a.apk`. The universal variant also contains only the ARM64 runtime.
2. Open the APK. If Android requests permission for your browser or file manager to install apps, follow the system prompt. You can turn that permission off again once installation finishes.
3. Launch LearnHarness. The first launch extracts the embedded server, so leave the app open until Home appears. If it stops at the startup screen, see [Troubleshooting](troubleshooting.md).

If an older debug edition is installed, move your learning records using [the migration guide](backup-and-upgrade.md#move-from-the-debug-edition).

## Connect and learn

1. Open the sidebar and choose **Settings → Providers**. Connect the account you want to use or add an API key. Return to LearnHarness after completing a browser sign-in.
2. When the model setup appears, select Strong, Cheap, and Vision models available to you. [What each slot does](providers.md#choose-models)
3. Enter one learning goal in the composer and send. For example, “Help me understand how SQL indexes change the cost of a query. I know basic SELECT statements.”
4. Answer the opening questions, ask for clarification when needed, and open the session again from the sidebar to continue.

Try sharing text from your browser into a draft or opening **Quick practice** from a long press on the LearnHarness launcher icon. [More learning workflows](lessons-and-practice.md)
