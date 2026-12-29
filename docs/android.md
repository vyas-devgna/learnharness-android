# Android build and installation

LearnHarness for Android runs the existing LearnHarness server and interface locally on an ARM64 phone. It needs no desktop server, Termux app or ADB connection after installation. Provider requests still use the provider configured in the app and require internet access.

The documented minimum is **Android 13 on ARM64 (`arm64-v8a`)**. Device evidence is narrower than that target:

| Device and Android version | Evidence |
| --- | --- |
| Xiaomi 2411DRN47I, Android 16 | Previously exercised on an earlier build. The current `main` revision has not been rechecked on hardware. |
| Xiaomi 23128PC33I (POCO M6 5G), Android 15 / HyperOS 2.0 | Contributor report (`AP3A.240905.015.A2` / `2.0.209.0.VGQINXM`): debug-signed ARM64 APK installed and local server started. Not reproduced in CI. |
| Android 15 (API 35) Play Store emulator (`x86_64` + `libndk_translation`) | CI runtime probe verified `server.zip` extraction, `SOURCES.txt`, `libnode.so` 26.15.1 (OpenSSL 4.1.1, ICU 79.1, SQLite 3.55.0, zlib 1.4), `liblh_canvas.so`, `liblh_resvg.so`, and Next.js 16.4.3 HTTP checks (`403`/`403`/`200`) with `LD_LIBRARY_PATH` unset. |
| Other models and Android versions | Not verified. |

Treat the minimum version as a build target, not a promise that every device has been tested.

## Split and universal APKs

Gradle builds both ABI-split and universal APKs under `android/app/build/outputs/apk/debug/`:

- **`app-arm64-v8a-debug.apk`** — `arm64-v8a` split APK (renamed to `learnharness-<version>-arm64-v8a-debug.apk` on GitHub pre-releases).
- **`app-universal-debug.apk`** — universal APK (renamed to `learnharness-<version>-universal-debug.apk` on GitHub pre-releases).

Because Termux Node.js 26 and the pinned `@napi-rs/canvas` / `resvg` Android native binaries are currently packaged only for `arm64-v8a`, **both APKs carry the same `arm64-v8a` native payload**. 32-bit `armeabi-v7a` and `x86_64` devices are not supported yet.

## Install

### 1. Pre-release APKs from GitHub Releases
1. Open the [Releases](https://github.com/vyas-devgna/learnharness-android/releases) page and download either `*-arm64-v8a-debug.apk` or `*-universal-debug.apk`, plus `SHA256SUMS.txt`.
2. (Optional) Verify the download on your computer:
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   ```
3. Copy or open the APK on your phone and tap **Install**. If Android prompts you, allow **Install unknown apps** for your browser or file manager.

### 2. Build via GitHub Actions (no Linux PC)
1. Fork this repository and open the **Actions** tab to enable workflows.
2. Run the **CI** workflow (`workflow_dispatch`).
3. When the **Android debug APK** job finishes, download the **`learnharness-apks`** artifact zip, extract the APK, and install it on your phone.

### 3. Local install via ADB or file transfer
If you build from source on Linux (see below), install over a matching-key installation while preserving data:

```bash
adb install -r android/app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
adb shell am start -n ai.learnharness.android/.MainActivity
```

You can also copy either `app-arm64-v8a-debug.apk` or `app-universal-debug.apk` to the phone and open it there.

### Signing, backups, and upgrades
These are debug-signed direct-install builds, not Play Store releases. Android refuses an in-place upgrade signed with a different key (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), and GitHub Actions generates an ephemeral `Android Debug` keystore on each run. Uninstalling or clearing app storage erases learning records and provider connections.

When switching between differently signed builds:
1. Export an encrypted backup from **Settings → Backup** and store it outside app storage.
2. Uninstall the old LearnHarness app.
3. Install the new APK and open it.
4. Restore the backup from **Settings → Backup**, then reconnect your providers.

## Build from source

The commands below target Linux. Install Node.js 26 with npm, Java 17 or newer, Android SDK 36, Python 3, Rustup, and the `ar`, `readelf`, `bsdtar`, `patchelf`, and `gnupg` (`gpgv`) tools. Set `ANDROID_HOME` to the SDK directory. Network access is needed to install npm dependencies and fetch the checksum-pinned Android runtime packages and source.

```bash
npm ci
npm run build
node scripts/build-server.mjs
python3 android/prepare.py
./android/gradlew -p android testDebugUnitTest assembleDebug lintDebug
```

`android/prepare.py` stays strictly pinned to `android/runtime/termux-lock.json` and uses a digest-keyed download cache (`android/runtime/cache/<pkg>-<sha256[:12]>.deb`). It builds `resvg` from a checksum-pinned upstream source revision using Rust 1.99.1 and Android NDK 29 with 16 KB ELF page alignment; the Android canvas binary is pinned by the npm lockfile's integrity hash. Packaging bundles the production server and required runtime files, restores Next.js package symlinks, writes `android-notices/SOURCES.txt` using the resolved Node.js version, preserves license notices, and excludes host-platform native binaries.

CI runs `android/verify_apk.py` and `apkanalyzer` against both the `arm64-v8a` split APK and the universal APK, checking app identity, private-data exclusion, AArch64 ELF machine type, and 16 KB page alignment, and runs Python unit tests (`android.tests.test_verify_apk` and `android.tests.test_prepare`).

### Refreshing pinned Termux packages
Termux's rolling APT repository periodically removes older `.deb` versions, which causes HTTP 404s on fresh builds. To refresh `android/runtime/termux-lock.json` intentionally:

```bash
python3 android/prepare.py --update-lock
```

This fetches `dists/stable/InRelease`, verifies it with `gpgv` against `android/runtime/termux-archive-keyring.gpg` (assembled from `termux/termux-packages` `termux-keyring` 3.15), parses **only** the signed payload written by `gpgv --output`, checks `Packages.gz` against that digest, validates `Filename` (`pool/main/...*.deb`, no traversal), `SHA256`, `Architecture` (`aarch64`/`all`), and Node.js major `26.` for each locked package, downloads and verifies every `.deb`, and writes `termux-lock.json` atomically only when changed. Commit the updated lockfile and let CI verify the resulting APKs.

## Android behavior

- The app starts Node from its packaged native library directory and binds the local server to `127.0.0.1:43871`. A per-launch random cookie plus host and origin checks gate the server.
- Learning records and provider connections stay in app-private storage. Android cloud backup and device transfer are disabled for that profile.
- On launch, the runtime package is reused only when its install marker and server entrypoints are present; an incomplete extraction is discarded and unpacked again.
- A foreground service keeps accepted work running while the interface detaches. When the app is backgrounded, it stops the local server after ten idle minutes; active work is rechecked every minute. Android can still stop data-sync work at its system time limit; reopening the app restarts the local server and upstream recovery behavior applies.
- File imports and Markdown, SVG and HTML exports use Android's document picker. Exports are limited to 25 MB.
- General settings can create a password-encrypted backup of sessions, knowledge, preferences and prompt overrides. Restore checks the archive before offering merge or replace. Saved provider credentials, subscription sign-ins, diagnostics and temporary jobs are excluded; users reconnect providers after restoring.
- Browser-based subscription sign-in opens in the phone's browser and returns through the local callback listener.
- Demo checks run in a separate WebView with file access and the app bridge disabled. Requests are capped at 4 MiB, diagnostics at 64 entries of 512 characters per category, probe results at 256 KiB, and responses at 1 MiB; the runner reports console errors, page errors, failed resources and asynchronous probe results.
- Android Back dismisses the active menu or dialog before navigating. Menus, settings, information panels, chains controls and chat layout adapt to small viewports and keyboard resizing.

Desktop-only local CLI providers and Electron's desktop updater are not Android features. Install a newer build to update.

## Checks and limits

The source suite covers the local app capability check, bounded Android demo diagnostics/transport, export picker bridge, draft isolation, atomic JSON writes, runtime-extraction readiness and encrypted backup validation/restore recovery. Android CI runs JVM unit tests, Python packaging/verification tests, and `assembleDebug` + `lintDebug` for both split and universal APKs, validating app identity, private-data exclusion, and 16 KB ELF alignment.

The earlier Android 16 device check exercised installation, provider connection, lesson generation, demos, keyboard resizing, Back navigation and opening the document picker (the picker save/import round trip was not completed). On the Android 15 (API 35) Play Store `x86_64` emulator, `RuntimeService.java` passes `LD_LIBRARY_PATH=<lib/arm64>`, which currently leaks into the `x86_64` `ndk_translation_program_runner_binfmt_misc_arm64` loader; running `libnode.so` directly without `LD_LIBRARY_PATH` (using `RUNPATH=$ORIGIN`) worked end-to-end. That launch path has not been modified yet because physical ARM64 hardware verification is still pending.

Local browser sweeps found no page-wide horizontal overflow on Home at 320, 360, 640, 800 and 1024 CSS pixels; Settings at 320, 360, 640 and 800 pixels; and Chains at 320, 360 and 800 pixels. Samples included an 800×480 short-landscape viewport, but do not cover every app surface, phone, tablet, font scale or Android window mode. TalkBack acceptance, release signing, and Android 15 background timeout behavior remain unverified.

The ChatGPT subscription-backed lesson was tested using a user-authorized account connection. This repository does not add API-key billing. Provider access, model availability and account terms remain controlled by each provider.
