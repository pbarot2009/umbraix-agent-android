# Umbraix Agent

A private, sideloaded **Jarvis-style Android AI Agent** built with **Kotlin**, **Jetpack Compose**, and **Material Design 3 Expressive** (`material3:1.5.0`, `compileSdk 37.2`), tuned for Android 16+ / Xiaomi HyperOS (Redmi 13 5G).

## Features (Phase 3 — `v0.3.0-phase3`)

- **BYOK Gemini Studio Integration:** Encrypted local API key vault (`EncryptedSharedPreferences` + AES-256-GCM) with live dynamic model fetching from `/v1beta/models`, automatic Free/Paid & Speed classification, and smart chat-model filtering.
- **Material 3 Expressive UI Overhaul:** Inspired by open-source Compose flagships (RikkaHub, Seal, PixelPlayer), featuring crisp hairline-bordered floating capsules, tonal surface layering, **System / Light / Dark / Pure AMOLED** themes, native Markdown + code-block rendering, and a theme-aware **AGSL GPU Jarvis Orb**.
- **Voice + Text Commands:** One-tap voice recognition or floating pill text composer with local persistent chat sessions.
- **Floating Jarvis Overlay (`SYSTEM_ALERT_WINDOW`):** Two-window architecture with a **touch-passthrough AGSL glowing screen edge** and a **draggable edge-snapping Jarvis Orb / Stop-Takeover pill** powered by an Android 15/16 `specialUse` Foreground Service.
- **HyperOS / Redmi 13 5G Readiness Checklist:** Built-in permission status checks and one-tap shortcuts for Overlay, Notifications, Xiaomi Autostart, and Battery Optimization.
- **Ultra-Lean Release Builds:** R8 code shrinking + resource shrinking + custom lightweight vector icons keep the signed release APK around ~3.5–4 MB.

## 10-Phase Roadmap

1. **Phase 1 (Done):** Android 17 / M3 Expressive foundation, encrypted BYOK key vault, live Gemini Studio model fetcher.
2. **Phase 2 (Done):** AGSL GPU Orb, Gemini-style drawer & composer, R8 release compression.
3. **Phase 3 (Done):** Complete M3E UI overhaul, Markdown renderer, Floating Jarvis Overlay + AGSL edge glow + Android 16 / HyperOS FGS.
4. **Phase 4 (Next):** `AccessibilityService` UI tree & action engine.
5. **Phase 5:** `MediaProjection` live 1 FPS vision + `FLAG_SECURE` detector.
6. **Phase 6:** Real-time WebRTC Gemini Live API voice + vision.
7. **Phase 7:** Autonomous non-blocking multi-step agent loop.
8. **Phase 8:** Safety confirmation gates, vault & SQLite memory.
9. **Phase 9:** HyperOS Restricted Settings wizard & Shizuku fallback.
10. **Phase 10:** Final R8 hardening & Release `v1.0`.

## Building from Source

1. Create a local keystore `app/umbraix-personal.jks` (or switch `signingConfig` in `app/build.gradle.kts` to debug for local testing).
2. Run unit tests and build the release APK:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
3. Never commit your Gemini API key or `.jks` keystore—both are excluded via `.gitignore`.
