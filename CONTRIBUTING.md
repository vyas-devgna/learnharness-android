# Contributing

## Report a problem

Use the [issue templates](https://github.com/vyas-devgna/learnharness-android/issues/new/choose). Include the app version, Android version and device model, a short reproduction, and the expected and observed result. Screenshots and logs help when they omit account names, keys, personal lesson content, and backup files. For vulnerabilities, use [private reporting](SECURITY.md).

## Make a change

1. Read the [development guide](docs/development.md) and [Android builder's guide](docs/android.md).
2. Reproduce the issue with synthetic data. State which platform and workflow the change affects.
3. Run `npm ci`, `npm run typecheck`, `npm test`, `npm run lint`, and `npm run build`. For Android changes, run the applicable [native and APK checks](docs/android/testing.md).
4. Explain the observed behavior, verification, and remaining gaps in the pull request. For layout changes, include representative compact and short-window captures with viewport dimensions.

Follow the existing architecture and keep upstream credit. By contributing you agree to license the contribution under [AGPL-3.0-only](LICENSE).
