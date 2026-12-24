# JessicaWA — Agent Engineering Rules

## 1. Execution & Output Discipline
- Zero small talk. Output direct file paths, minimal diffs, and exact build commands.
- Read `JESSICAWA_ARCHITECTURE.md` before modifying any code.
- Always verify changes with `./gradlew assembleDebug` (and `./gradlew testDebugUnitTest` when adding logic/engines). Stop iterating once verification passes.

## 2. Branding & UI Consistency (JessicaWA)
- App Name: `JessicaWA` | Repo: `https://github.com/regarflowl/JessicaWA`
- `applicationId`: `org.jessicawa` (and `org.jessicawa.w4b` for WhatsApp Business flavor).
- All new Manager App screens must strictly follow JessicaWA's **Soft Sculptural Minimalism** design language: Light Mode default, `#FFFFFF` cards (Material 3 `surfaceTint` disabled), Terracotta (`#E25835`) & Obsidian accents, and uniform `24dp` card corners.

## 3. Upstream Preservation (STRICT)
- NEVER rename or refactor the internal `namespace` (`com.wmods.wppenhacer`), C++/JNI native signatures, AIDL interfaces, or existing SharedPreferences keys.
- Treat all upstream WaEnhancer hook files as read-only unless wiring a 1–2 line Thin Event Dispatcher call (`onBeforeSend`, `onSlashCommand`, `onMessageReceived`, `onMessageRevoked`, `onStatusViewed`, `onChatOpened`, or `HookHealthRegistry`).
- Do NOT reformat untouched upstream files (prevents noisy `git merge`/`rebase` conflicts).

## 4. Package & Module Isolation
- Place ALL new JessicaWA features inside a dedicated isolated package (`com.wmods.wppenhacer.jessicawa.*`) or separate Gradle module:
  - `jessicawa/diagnostics/` — Hook Health Monitor & Crash Guard (Safe Mode)
  - `jessicawa/profiles/` — 1-Tap Privacy Profiles, Scheduler & Quick Settings Tile
  - `jessicawa/automation/` — Message Scheduler, Rule-Based Auto-Reply & Smart Media Organizer
  - `jessicawa/plugins/` — QuickJS Sandbox, Permission Gate, Event Dispatcher & Plugin Store
  - `jessicawa/ai/` — BYOK AI Companion (EncryptedSharedPreferences + Bridge client)

## 5. Xposed Two-Process & Sandbox Safety
- **WhatsApp Process (Hooked)**: Keep synchronous hooks under 500ms. NEVER execute HTTP/network requests, heavy DB writes, or blocking I/O inside the WhatsApp process.
- **JessicaWA Manager Process (Bridge IPC)**: Route all network calls (`jwa.http.fetch`, AI BYOK APIs, GitHub Plugin Store) and heavy storage through the Manager App Bridge Service.
- **QuickJS Sandbox**: Enforce `SingleThreadExecutor`, 500ms execution timeout watchdog, 16MB memory cap, 3-strike Circuit Breaker, explicit manifest permissions (`allowed_domains` mandatory for `network.http`), and plain JSON DTOs only (zero Java reflection exposure).
- **Secrets & Privacy**: Store user API keys strictly in `EncryptedSharedPreferences`. Never hardcode keys, never log chat content in release builds, and never send chat data externally without explicit user action.

## 6. License & Attribution (GPL-3.0)
- Preserve all upstream WaEnhancer GPL-3.0 license files and copyright notices.
- Do not add dependencies with licenses incompatible with GPL-3.0.
