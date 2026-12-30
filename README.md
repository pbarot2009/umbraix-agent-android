# Umbraix Agent

A private, sideloaded **Jarvis-style Android AI Agent** built with **Kotlin**, **Jetpack Compose**, and **Material Design 3 Expressive** (`material3:1.5.0`, `compileSdk 37.2`, `minSdk 29`, `targetSdk 37`), tuned for Android 10–17 and Xiaomi HyperOS (Redmi 13 5G).

## What's New in `v2.0.0`

- **GNOME 50 / Libadwaita Minimal UI:** Calm grouped preference cards (`GroupedCard`, `GroupedRow`, `GroupedSwitchRow`, `GroupedSliderRow`), floating frosted pill top bar, clean two-row chat composer with slash-command popover, collapsible chat history drawer, **Auto / Light / Dark / OLED** themes, dynamic wallpaper color (Android 12+), and a lightweight custom vector icon set (`UmbraixIcons`).
- **Control Center (`Live` · `Agent` · `Setup`):** Unified 3-tab swipeable hub combining Floating Overlay & Ambient Edge Glow controls, real-time Gemini Live voice sessions, 1 FPS Screen Vision, Autonomous Multi-Step Loop with live step timeline, Accessibility UI Tree viewer, local SQLite Memory editor, and HyperOS/Android permission readiness checklist.
- **Phase 0 Security & Android 10–17 Fixes:**
  - Encrypted local API key vault (`EncryptedSharedPreferences` + AES-256-GCM) with graceful in-memory session-only warning if the keystore is unavailable and auto-re-hiding keys on `ON_PAUSE`.
  - `FLAG_SECURE` black-frame privacy guard with 2-frame debouncing, automatic pause/clear of captured buffers, and sensitive node/password/OTP/UPI redaction & blocking in the Accessibility engine.
  - Approval gates (`ActionSafetyGate`) requiring explicit user confirmation for sensitive/critical actions (payments, UPI, delete, uninstall, send, MMI/USSD dial codes, risky URL schemes) with 30s fail-closed timeout.
  - Separate `specialUse` (`JarvisOverlayService`) and `mediaProjection` (`ScreenVisionService`) foreground services with proper Android 14–17 lifecycle ordering, `WindowInsets`/`currentWindowMetrics` guards, `Build.VERSION_CODES` checks down to API 29, and predictive back support.
- **Ultra-Lean R8 Full Mode Builds:** Code shrinking, resource shrinking, `en`-only locale filtering, and zero bloated icon font bundles. All 4 `@Serializable` DTOs are explicitly preserved in `app/proguard-rules.pro`.

## Feature Set (Phases 1–10)

1. **BYOK Gemini Studio Integration:** Live paginated `/v1beta/models` fetcher, smart Free/Pro & Speed classification (`ModelClassifier`), quick chat model switcher, and SSE streaming with Gemini 3/4 `thoughtSignature` preservation.
2. **Native Voice & TTS:** Zero-popup in-app 16 kHz PCM/WAV voice capture with smooth Canvas waveform plus optional on-device TTS reply playback.
3. **Markdown + Code Blocks:** Headings, lists, blockquotes, GFM aligned tables, balanced-paren links, muted syntax highlighting, wrap/scroll toggle, and one-tap copy.
4. **Floating Overlay & AGSL Edge Glow:** Draggable edge-snapping orb, Live status pill, bottom Live dock, floating safety approval card, and audio-reactive AGSL edge glow (Android 13+, graceful gradient fallback on API 29–32).
5. **Accessibility Action Engine & Phone Tools:** Multi-window UI tree serializer, tap/long-press/type/scroll/global actions, ranked app launching with foreground verification, and emergency `AgentKillSwitch`.
6. **1 FPS Screen Vision (`MediaProjection`):** Dedicated FGS with `rowStride` padding handling, dynamic resize support, screen-off pause, and `/see` grounding.
7. **Gemini Live API (`BidiGenerateContent`):** Native OkHttp WebSocket client with echo-gated full-duplex audio (`LiveAudioEngine`), dynamic headset routing, barge-in flush, 1 FPS video frame pump, and synchronous phone tool calls.
8. **Autonomous Multi-Step Loop (`/auto`):** Self-correcting planner with `LoopGuard` repetition/2-cycle/unchanged-screen detection and live progress reporting.
9. **Local SQLite Memory (`/remember`):** On-device key/value fact store with context injection and in-app CRUD sheet.
10. **Automated Testing & Release Hardening:** Unit tests for safety gates, sensitive node guards, `LoopGuard`, `ModelClassifier`, and `SecureFrameGuard`, plus Roborazzi screenshot tests (`UmbraixScreenshotTest`).

## Building & CI

### GitHub Actions (Recommended)

The workflow in `.github/workflows/build-release.yml` runs on pushes to `main` and manual `workflow_dispatch`:
1. Sets up Java 21, Android SDK, and Gradle (generates the wrapper automatically if missing).
2. Optionally configures release signing from repository secrets:
   - `UMBRAIX_KEYSTORE_BASE64`
   - `UMBRAIX_STORE_PASSWORD`
   - `UMBRAIX_KEY_ALIAS`
   - `UMBRAIX_KEY_PASSWORD`
3. Runs `./gradlew --no-daemon testDebugUnitTest assembleRelease`.
4. Uploads the built release APK as the `umbraix-agent-release-apk` workflow artifact.

### Local Build

```bash
./gradlew testDebugUnitTest assembleRelease
```

If release keystore env vars/properties (`UMBRAIX_KEYSTORE_PATH`, `UMBRAIX_STORE_PASSWORD`, `UMBRAIX_KEY_ALIAS`, `UMBRAIX_KEY_PASSWORD`) are omitted, Gradle assembles an unsigned release APK. Never commit your Gemini API key or `.jks` keystore.
