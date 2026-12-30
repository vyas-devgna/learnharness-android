---
title: Android performance measurements
---

# Android performance measurements

The baseline was the Android 4 pre-release source, commit `739e6367fcd0986f8e01ba400081dfd7cb152f6d`. Measurements below use a Windows PC and Node `26.15.1`. They describe the standalone web runtime. Android native startup, first paint, idle resume and unpack time need separate device measurements.

## Reproduce

```bash
npm ci
npm run build
node scripts/build-server.mjs
node scripts/measure-android-web.mjs
```

Copy the measurement script to a clean baseline checkout to compare across commits. It starts a fresh process for every sample on an ephemeral loopback port, uses a disposable empty profile, and records the first complete HTTP response on each route. Each listed JS total covers the unique initial scripts referenced by the HTML. Gzip values are the sum of each script compressed independently. Later chunks, browser parse work, and AI response time are outside this measurement. Use `LH_BENCH_REPETITIONS` to change the default three repetitions.

| Metric | Android 4 source | Android 5 source | Change |
| --- | ---: | ---: | ---: |
| Home first complete response, median | 1,936 ms | 882 ms | 54% less time |
| New session first complete response, median | 1,794 ms | 857 ms | 52% less time |
| Settings API first complete response, median | 1,755 ms | 743 ms | 58% less time |
| Home initial JS | 2,188,686 B raw · 645,510 B gzip | 1,712,112 B raw · 508,885 B gzip | 22% less raw · 21% less gzip |
| New session initial JS | 2,087,447 B raw · 614,362 B gzip | 1,611,579 B raw · 477,848 B gzip | 23% less raw · 22% less gzip |

CI caps gzip sizes at 540,000 bytes for Home and 500,000 bytes for New session. It checks bytes on the build host. The time results above come from three fresh processes per route on the same Windows PC.

## What changed

The page shell and Settings read use a lightweight server entry point that avoids initializing the agent stack. The native readiness check avoids initializing settings in the startup probe. Activity readiness notifications replace the second polling loop. Settings dialog code loads when opened, and Android packaging drops documentation images, a macOS icon, the npm lockfile, and JavaScript/CSS source maps from the embedded server. The application keeps learning prompts, PDF workers, licenses, and native runtime inputs.

On-device validation should compare fresh install, cold launch, warm launch, and resume after the idle stop on an ARM64 phone. Record the WebView version, build SHA, device model, battery mode, and raw samples before comparing results.
