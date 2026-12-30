---
title: Android runtime architecture
---

# Android runtime architecture

```text
MainActivity → RuntimeService → packaged Node.js → Next.js standalone on loopback
    │               └──── separate local socket → restricted demo WebView
    └──── app WebView → loopback with per-run HttpOnly capability cookie
```

## Launch and stop

1. The service extracts `assets/server.zip` into an app-private staging directory. It only reuses a runtime that has the install marker and the necessary entry points.
2. It starts `libnode.so` from the app's native library directory, then listens on `127.0.0.1:43872`. The new port allows the legacy app on `43871` to remain installed during transfer.
3. An authenticated `/__android_ready` response signals that the bundled server is listening. The service notifies the activity, which sets the WebView cookie before navigating. A successful readiness response measures local server availability. The first full page request still initializes the learning application when needed.
4. The service checks for idle work after ten minutes in the background. Active work is rechecked after a minute. On resume after an idle stop, the activity reuses the WebView and reloads the current local URL with the new cookie. Android can also impose system limits on its foreground data-sync service.

## Data and boundaries

- The app profile is under `files/profile`. The Node log is `cache/runtime.log`. Logs can contain private material. Use a debug build and redact before sharing.
- The main local server checks host, origin and an ephemeral capability. Settings, provider management, backup and Android update status use the same protection.
- The app WebView limits top-level navigation to its loopback origin. External HTTPS links use the system browser.
- Native export uses a main-frame message port and an Android document picker. Files staged for export are bounded to 25 MB.
- Generated demonstrations run in a separate restricted WebView with no access to the main app's bridge, files, or local origin. Input and diagnostic output are bounded.
- Packaging uses pinned Termux inputs, Android-native canvas and SVG bindings, and 16 KB ELF page alignment. [APK verification](testing.md#inspect-an-apk)

See [the user privacy guide](../user/privacy.md) for provider and document data flows.
