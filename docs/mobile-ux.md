# Mobile-first UI/UX architecture and QA matrix

This pass adapts LearnHarness for phones, landscape handsets, split-screen windows, and tablets while keeping the existing design system (`#141414` / `#1c1c1c` / `#434343` / `#e6e6e6`), `4px` spacing rhythm, JetBrains Mono / Source Sans 3 / CMU Serif typography, radii ladder, shadcn/Radix primitives, Lucide icons, and `motion`.

## Key architectural improvements

### Shared touch and ergonomics layer (`app/globals.css`)
- **44px minimum effective hit areas** on coarse pointers and viewports under `640px` using invisible `::after` overlays inside `@layer base` so visual chrome remains compact while adjacent dense-list controls (`session-row`, `sort-*`, `.lh-chain-row`) grow in layout without overlapping hit boxes.
- **No input focus zoom**: text inputs, textareas, and selects render at `16px` with `44px` minimum height on mobile/coarse pointers.
- **Readable mobile floor**: `.text-xs`, `.text-[10px]`, and `.text-[11px]` lift to `--text-sm` (`12.5px`) on `<640px`.
- **Bottom sheets in thumb reach**: dialogs, menus (`[data-lh-menu]`), and `.lh-sheet` popovers anchor near the bottom edge on phones (`<640px`) with safe-area bottom inset clearance and bounded `max-height`.
- **Touch action & reduced motion**: `touch-action: manipulation` on mobile interactive elements removes tap delay; `@media (prefers-reduced-motion: reduce)` honors system motion preferences.
- **Bounded horizontal scroll**: wide KaTeX display formulas (`.katex-display`) scroll horizontally inside their container instead of overflowing the viewport.

### Native Android host (`android/app/src/main/java/ai/learnharness/android/MainActivity.java`)
- **Single inset application**: `setOnApplyWindowInsetsListener` applies system bars, display cutouts, and IME padding once and returns `WindowInsets.CONSUMED` so WebView does not apply duplicate CSS `env(safe-area-inset-*)` padding on edge-to-edge Android 13–16 devices.
- **Complete Back-button layer stack**: Android Back checks `[data-lh-menu]`, `[role=dialog]`, `[role=menu]`, `[data-testid=cheat-sheet]`, `[data-testid=mermaid-overlay]`, `[data-testid=plan-popup]`, `[data-testid=chain-table-overlay]`, and `[data-testid=session-find]`, then closes an open `.lh-sidebar`, before falling back to WebView history or `moveTaskToBack(true)`.
- **Pinch-to-zoom accessibility**: enabled `setSupportZoom(true)`, `setBuiltInZoomControls(true)`, and `setDisplayZoomControls(false)` to preserve WCAG 2.2 AA zoom without cluttering the UI.

### Screen-by-screen surface inventory

| Surface | Files | Mobile problem | Change | Status |
| --- | --- | --- | --- | --- |
| Home & graph chrome | `components/home.tsx`, `components/graph-view.tsx`, `components/notes-import.tsx`, `components/minimal-home.tsx` | Wrapping `"Import notes…"` pill towered over `"Chains"`; mode switch lacked icon on Teach; graph settings clipped on narrow screens; desktop-width search squeezed row. | Matched icon-only `Chains` / `Import` / `Settings` buttons on `<640px` (`hidden sm:inline` labels preserve DOM/SSR text); icons on `Files`/`Folder` menu items; `BookOpenIcon` + `DumbbellIcon` mode switch; icon-paired minimal home summary; responsive bottom-sheet graph settings. | Verified (0px overflow, 0 small touch targets) |
| Dictation & stats bar | `components/dictation.tsx`, `components/model-picker.tsx`, `components/composer-actions.tsx`, `components/setup-cta.tsx` | Dictation collapsed to a 1px sliver at `320px`; `— ▾` model/thinking pills had no distinguishing icons. | Compact `min-w-10` mic button on mobile (`hidden sm:inline` idle label); `order-first` `CpuIcon` and `SlidersHorizontalIcon` on model/thinking pills (preserves existing SSR DOM assertions); `XIcon` on clear pills; `min-h-10` touch targets. | Verified |
| Sidebar & session list | `components/sidebar.tsx` | Stacked tiny `25–27px` action/filter buttons; `"Sessions"` label squeezed search; context menu lacked icons; tight mobile filter tracking. | Side-by-side 44px `Teaching` / `Practice` doors on mobile; full-width `40px` search; icon-forward kind filter (`BookOpen`, `Dumbbell`, `Layers`) with relaxed mobile tracking; 44px `Settings` entry; Lucide icons on `Rename`, `Export as Markdown…`, `Delete…`. | Verified (0px overflow, 0 small touch targets) |
| Teaching & practice chat | `components/chat.tsx`, `components/dock-height.ts`, `components/question-dock.tsx`, `components/practice-dock.tsx`, `components/extraction-coverage.tsx`, `components/md-blocks.tsx` | Header chips squeezed session title; landscape quizzes starved answer options; copy button was hover-only; coverage ring lacked accessible name. | Icon-compact `Plan` / `Practice` chips on `<640px`; short-viewport dock budget scrolls full content cleanly when height ≤ 500px; `CopyCorner` visible on `hover: none` devices; `aria-label="Extraction coverage"` on coverage ring. | Verified |
| Overlays & search | `components/chain-table.tsx`, `components/session-find.tsx`, `components/plan-block.tsx`, `components/session-overlay.tsx` | Small close/zoom buttons; wide `px-6` find bar on narrow phones; statements squeezed in expanded chains; plain Clear/Delete floating bar. | `40px–44px` close/zoom/find buttons on mobile; tighter `px-3` find bar; hidden redundant spacer/date columns in expanded chain statements; icon-paired selection bar (`XIcon`, `DumbbellIcon`, `Trash2Icon`). | Verified |
| Settings & encrypted backup | `components/settings/settings-dialog.tsx`, `components/settings/backup-restore.tsx` | Bare text 3×2 nav grid; 7-line backup prose pushed Create/Restore buttons below viewport fold on `360px` phones. | Crisp Lucide icon + label 3×2 mobile tab grid (`KeyRound`, `Bot`, `Palette`, `Network`, `Keyboard`, `SlidersHorizontal`); concise 2-line backup summary + collapsible `<details>` caveats; side-by-side `Create` / `Restore` icon buttons fitting cleanly above the fold. | Verified |
| Native Android shell | `android/app/src/main/java/ai/learnharness/android/MainActivity.java`, `android/app/build.gradle` | Returned unconsumed `insets` (double safe-area padding risk); Back selector missed `plan-popup`, `mermaid-overlay`, `cheat-sheet`, and `session-find`; zoom disabled/implicit. | Return `WindowInsets.CONSUMED`; broadened Back-layer selector; enabled pinch-to-zoom controls without visible overlay buttons; bumped `versionCode 3`, `versionName 0.4.1-android.3-rc.1`. | Compiled & verified in CI |

## Reproducible emulator-free verification

Browser audits run against `next start` using the repository's deterministic `tests/fixtures/golden-data` dataset in headless Chromium (Edge):
- **21-width responsive sweep**: `320, 340, 360, 375, 384, 390, 393, 400, 412, 430, 480, 600, 639, 640, 641, 768, 900, 927, 928, 929, 1024` CSS px across Home, Teaching chat, and New Practice (`63` checks: `0` horizontal overflows, `0` effective touch targets under `40px` on `<640px`, `0` console/page errors).
- **Key screen audit**: `360x800`, `320x568`, `800x480` landscape, and `360x420` keyboard-open height across Home, Graph settings, Sidebar, all 6 Settings sections, Chains (collapsed + expanded), New Practice, Teaching chat, and Practice chat.
- **Dense chain-table note**: small native tree expander glyphs (`14×20px` painted) report reduced horizontal hit box (`18–28px` wide, `48px` tall) because adjacent checkbox/expander/icon controls sit side by side on the same row.
- **Automated suite**: full TypeScript check (`npm run typecheck`), ESLint (`npm run lint`), production build (`npm run build`), full Linux test suite (`npm test` in CI), standalone smoke builds (macOS ARM64, Windows x64, Linux x64), and Android JVM tests + Gradle `assembleDebug`/`lintDebug` + `verify_apk.py` for both split and universal APKs.

## Hardware-only verification gaps

These behaviors are **not** conclusively verified by headless desktop Chromium or JVM/Gradle checks and remain unverified on physical ARM64 Android hardware for this pre-release:
- Real Android 13–16 edge-to-edge inset rendering with `WindowInsets.CONSUMED` across OEM gesture/3-button bars and camera cutouts.
- Physical software keyboard animation, IME composition, autocorrect, and predictive-bar overlap.
- TalkBack screen-reader focus order and announcements.
- Real Android document-picker (`ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT`) import/export round trips and OAuth browser callback return.
- Android 15/16 background data-sync foreground-service timeout behavior and release-key signing/upgrade flow.
