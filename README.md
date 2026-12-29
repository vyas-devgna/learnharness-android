<p align="center">
  <img src="android/app/src/main/res/drawable-nodpi/app_icon.png" alt="LearnHarness app icon" width="112">
</p>

<h1 align="center">LearnHarness for Android</h1>

<p align="center">An unofficial, standalone Android adaptation of <a href="https://github.com/amosblomqvist/learnharness">LearnHarness</a>, created by <a href="https://github.com/amosblomqvist">Amos Blomqvist</a>.</p>

The Android app packages LearnHarness's existing learning engine and interface in a native Android host. After installation, it runs on the phone without a computer or a remote LearnHarness server. Model features require internet access and a provider connection configured in Settings.

## Compatibility

- Android 13 or newer (API 33+, target SDK 36)
- ARM64 (`arm64-v8a`) phones (32-bit `armeabi-v7a` and `x86_64` native runtimes are not bundled)
- Device evidence:
  - **Xiaomi 2411DRN47I (Android 16):** exercised on an earlier build; not yet rechecked on current `main`.
  - **Xiaomi 23128PC33I / POCO M6 5G (Android 15, HyperOS 2.0):** reported by a contributor (`AP3A.240905.015.A2` / `2.0.209.0.VGQINXM`) — debug APK installed and local server started.
  - **Android 15 (API 35) Play Store emulator:** `libnode.so` 26.15.1, native libraries, and Next.js 16.4.3 server verified directly (see [Checks and limits](docs/android.md#checks-and-limits)).

## What works

- Adaptive lessons, practice, chat history and the learning graph
- Provider sign-in, including a ChatGPT subscription connection
- Local file import and export through Android's document picker
- Password-encrypted backup and restore (**Settings → Backup**)
- Interactive demo checks in a separate, restricted WebView
- Layouts adapted for narrow screens, with Android keyboard and Back navigation support

This adaptation adds no API-key billing or paid service. Your chosen provider may have its own account, subscription or usage terms. Records and provider connections are kept in the app's private storage; uninstalling the app erases them.

## Download and install

### 1. Pre-release APKs (Recommended)
Download a build from the [Releases](https://github.com/vyas-devgna/learnharness-android/releases) page:

- **`*-arm64-v8a-debug.apk`** — ARM64 split APK (recommended for modern Android phones)
- **`*-universal-debug.apk`** — universal APK (currently contains the same `arm64-v8a` native payload because only ARM64 Termux binaries and native bindings are bundled)
- **`SHA256SUMS.txt`** — SHA-256 digests to verify downloads

Open the APK on your phone, allow installation from unknown sources for your browser or file manager if prompted, and install it.

### 2. Build via GitHub Actions (No Linux PC)
Fork this repository, enable workflows in the **Actions** tab, and run the **CI** workflow. When the **Android debug APK** job finishes, download the **`learnharness-apks`** artifact zip, extract the APK you want, and install it on your phone.

### 3. Build from source (Linux)
See [Android build and installation](docs/android.md) for Linux prerequisites, source setup, Termux lockfile updates, ADB install commands, and known limits.

> **Signing and upgrades:** Direct-install builds are debug-signed, not Play Store releases. Android requires an in-place update to share the installed app's signing key, and CI runs generate ephemeral debug keys per run. Before installing a build signed with a different key, export an encrypted backup from **Settings → Backup**, uninstall the existing app (which erases local records and provider connections), install the new APK, and restore the backup.

## Upstream and credits

LearnHarness's learning engine, web interface and Android app icon come from the upstream project by **Amos Blomqvist**. This repository contains an independent Android adaptation maintained by **Vyas Devgna**. It is not an official release and is not endorsed by the upstream developer. See [CREDITS.md](CREDITS.md) and the [upstream repository](https://github.com/amosblomqvist/learnharness).

Showcase thread: [LearnHarness for Android on the upstream repository](https://github.com/amosblomqvist/learnharness/discussions/472).

## License

The source is distributed under the [GNU Affero General Public License v3.0](LICENSE), following the upstream project.
