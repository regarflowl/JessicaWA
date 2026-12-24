# JessicaWA

English | [Bahasa Indonesia](README_ID.md)

An Xposed/LSPosed module for WhatsApp and WhatsApp Business. JessicaWA is a maintained fork of [WaEnhancer](https://github.com/Waenhancer-Dev/WaEnhancer) adding hook diagnostics, privacy profiles, local automation, a sandboxed JavaScript plugin engine, and an optional BYOK AI companion while preserving upstream hook compatibility.

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Pre-release](https://img.shields.io/github/v/release/regarflowl/JessicaWA?include_prereleases&label=Release)](https://github.com/regarflowl/JessicaWA/releases)
[![Android API](https://img.shields.io/badge/Android-API%2028%2B-3DDC84.svg)](app/build.gradle.kts)

---

## What's Different from Upstream

All JessicaWA additions are isolated under `com.wmods.wppenhacer.jessicawa.*` with minimal upstream hook touches:

- **Hook Health Monitor & Crash Guard**: Tracks per-feature hook load state (`ACTIVE`, `FALLBACK`, `FAILED`) across WhatsApp updates with diagnostics report export. Automatically enters Safe Mode to bypass non-essential hooks if 3 uncaught crashes occur within 60 seconds.
- **1-Tap Privacy Profiles & Quick Settings Tile**: Built-in presets (`Normal`, `Ghost Mode`, `Work Mode`, `Focus Mode`) mapped directly to existing privacy preference keys with live reload, optional time-window scheduling, and an Android Quick Settings tile.
- **Local Automation & Smart Media Organizer**: Room-backed local message scheduler, rule-based auto-reply (`EXACT`, `CONTAINS`, `REGEX` with contact/group scope, active hours, and per-contact anti-spam cooldowns), and per-contact media subfolders (`Download/JessicaWA/<ContactName>/`) for Status and View Once downloads.
- **Sandboxed JavaScript Plugin Engine**: Installable `.jwaplugin` extensions with `jwa.*` sync/async event hooks, granular manifest permissions, mandatory `allowed_domains` HTTP allowlisting, 500 ms execution timeout watchdog, 16 MB memory cap, and a 3-strike circuit breaker. See [docs/PLUGINS.md](docs/PLUGINS.md).
- **BYOK AI Companion**: Optional bring-your-own-key integration (Gemini, OpenAI-compatible, or local Ollama) with API keys stored in `EncryptedSharedPreferences`. All HTTP requests run in the Manager Bridge process; supports in-chat `/sum` and `/rewrite <tone>`.
- **Settings UX, Risk Badges & Preset Sharing**: Scenario-based search filtering (`Privacy`, `Appearance`, `Productivity`, `Diagnostics`), per-setting ban risk indicators (`SAFE`, `MODERATE`, `HIGH RISK`), and sanitized JSON/QR preset export and import.

---

## Requirements

- Rooted Android device (Android 9 / API 28 or higher).
- [LSPosed](https://github.com/LSPosed/LSPosed) or Vector framework (libxposed API 101+).
- Supported version of WhatsApp (`com.whatsapp`) or WhatsApp Business (`com.whatsapp.w4b`).

---

## Installation

1. Download the APK for your target package (`JessicaWA` for WhatsApp, `JessicaWA-Business` for WhatsApp Business) from [Releases](https://github.com/regarflowl/JessicaWA/releases) or GitHub Actions.
2. Install the APK and open LSPosed / Vector Manager.
3. Enable the **JessicaWA** module and select WhatsApp (or WhatsApp Business) in its scope.
4. Force-stop and relaunch WhatsApp.

---

## Building from Source

Requires **JDK 21** and the **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `ndk;28.2.13676358`, `cmake;3.22.1`).

```bash
git clone https://github.com/regarflowl/JessicaWA.git
cd JessicaWA

# Build WhatsApp debug APK
./gradlew assembleWhatsappDebug

# Build WhatsApp Business debug APK
./gradlew assembleBusinessDebug

# Run JVM unit tests
./gradlew testWhatsappDebugUnitTest
```

Output APKs are written to `app/build/outputs/apk/<flavor>/debug/`.

---

## Disclaimer & License

Modifying the WhatsApp client may violate WhatsApp's Terms of Service and carries account restriction risk, especially for features marked `HIGH RISK`. This project is provided as-is for educational and personal research purposes; use at your own risk.

JessicaWA is a derivative work of [Waenhancer-Dev/WaEnhancer](https://github.com/Waenhancer-Dev/WaEnhancer). All upstream copyrights and license notices are preserved. Licensed under the [GNU General Public License v3.0](LICENSE).
