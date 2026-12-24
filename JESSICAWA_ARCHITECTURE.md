# JessicaWA Architecture & Upstream Isolation Blueprint

> Read-only audit of `regarflowl/JessicaWA` (GPL-3.0 fork of `Waenhancer-Dev/WaEnhancer`).
> All new JessicaWA features must follow this isolation plan to keep upstream merges/rebases conflict-free and preserve JNI, AIDL, and hook stability.

---

## 1. Project Identity & Build Configuration

| Property | Value | Source |
| :--- | :--- | :--- |
| Root Project | `JessicaWA` (single Gradle module `:app`) | `settings.gradle.kts` |
| `applicationId` | `org.jessicawa` (`whatsapp` default) / `org.jessicawa.w4b` (`business`) | `app/build.gradle.kts:25-39` |
| Internal `namespace` | `com.wmods.wppenhacer` (**DO NOT RENAME**) | `app/build.gradle.kts:18` |
| SDK / Toolchain | `compileSdk = 37`, `minSdk = 28`, `targetSdk = 34`, Java 17, Kotlin 2.4.10, AGP 9.3.1, KSP 2.3.10 | `app/build.gradle.kts`, `gradle/libs.versions.toml` |
| Xposed Stack | `libxposed:api 102.0.0`, `YukiHookAPI 1.5.0`, `KavaRef 1.1.1`, `DexKit 2.3.0` | `gradle/libs.versions.toml:11-14` |
| Storage & Network | `Room 2.8.4` (KSP), `OkHttp 5.4.0`, `Material 1.14.0`, `RikkaX` | `gradle/libs.versions.toml:10-58` |
| Native / JNI | `app/src/main/cpp/CMakeLists.txt` (`AudioOpusConverter.cpp`, `libopusenc`, `ogg`, `opus`; ABIs `armeabi-v7a`, `arm64-v8a`) | `app/build.gradle.kts:59-92` |
| Resource Package ID | `--allow-reserved-package-id --package-id 0x64` | `app/build.gradle.kts:136` |

---

## 2. Xposed Entry Points & Hook Lifecycle

1. **Module Entry**: `app/src/main/java/com/wmods/wppenhacer/WppXposed.kt`
   - `@YukiHookLibXposedEntry(minApiVersion = 101, targetApiVersion = 101, scope = ["com.whatsapp", "com.whatsapp.w4b", "system"])`
   - System/App hooks: `Patch`, `ScopeHook`, `AntiUpdater`.
   - Inside WhatsApp main process: `disableSecureFlag()`, `GlobalResourceHooker()`, then hooks `Instrumentation.callApplicationOnCreate(Application)` to invoke `FeatureLoader.start(hostClassLoader, application, sourceDir)`.
2. **Feature Orchestrator**: `app/src/main/java/com/wmods/wppenhacer/xposed/core/FeatureLoader.kt`
   - Initializes `Unobfuscator` (DexKit), `moduleContext`, `RemotePrefs`, `CrashHandler.install()`, `WaCallback`, `ModuleReceivers.register()`, `UnobfuscatorCache`, `SharedPreferencesWrapper`, `ReflectionUtils`, and version support check.
   - `initComponents()` bootstraps `FMessageWpp`, `FStatusWpp`, `ProtocolTreeNodeWpp`, `AlertDialogWpp`, `WaContactWpp`, `WppCore`, `DesignUtils`, `Utils`.
   - `loadFeatures()` iterates `FeatureRegistry.features` (73 features) on a single-threaded `WAE-HookInstaller` executor (15s timeout), collecting failures into `errors: List<LoadError>`.
   - **Hook Health Integration Point**: `FeatureLoader.loadFeatures()` (lines 247–266) already wraps each feature in `try/catch` and measures load duration—ideal 1-line registration site for `HookHealthRegistry`.
3. **Crash Handler**: `app/src/main/java/com/wmods/wppenhacer/xposed/core/CrashHandler.kt`
   - Installs `Thread.setDefaultUncaughtExceptionHandler` launching `CrashReportActivity` on main-thread exceptions or `Error`.
   - **Safe Mode Integration Point**: Record crash timestamps in `CrashHandler.install()` before delegating; check 3-crashes-in-60s guard inside `FeatureLoader.loadFeatures()` to bypass non-essential hooks.

---

## 3. Bridge / AIDL IPC Layer

- **Existing AIDL (READ-ONLY — do not break)**:
  - `app/src/main/aidl/com/wmods/wppenhacer/xposed/bridge/WaeIIFace.aidl` (`openFile`, `createDir`, `listFiles`, `exists`).
- **Manager Process Server**:
  - `xposed/bridge/service/BridgeService.kt` + `HookBinder.kt` (`WaeIIFace.Stub`)
  - Fallback provider: `xposed/bridge/providers/HookProvider.kt` (`${applicationId}.hookprovider`, `call("getHookBinder")`).
- **WhatsApp Process Client**:
  - `WppCore.initBridge(context)` (`WppCore.kt:229-262`) auto-negotiates `BridgeClientKt` (binds `BridgeService`, wakes via `ForceStartActivity`) and `ProviderClientKt`.
- **JessicaWA IPC Extension Strategy**:
  - Keep `WaeIIFace.aidl` untouched.
  - Add a dedicated JessicaWA IPC channel in `com.wmods.wppenhacer.jessicawa.bridge.*` (e.g., `JessicaWABridgeProvider` with authority `${applicationId}.jessicawa.bridge` and/or `JessicaWABridgeService` with its own AIDL) to handle Manager-process work:
    - Domain-whitelisted `jwa.http.fetch()`
    - Isolated per-plugin `jwa.storage`
    - `HookHealthRegistry` status sync (WhatsApp → Manager)
    - BYOK AI Companion HTTP requests

---

## 4. SharedPreferences / XSharedPreferences Sync

- **Manager Process → WhatsApp Process**:
  1. `App.kt:41-42` starts `RemotePreferencesSync(this).start()` and broadcasts `${BuildConfig.APPLICATION_ID}.PREFS_CHANGED` on local `DefaultSharedPreferences` changes.
  2. `RemotePreferencesSync.kt` mirrors all keys into the LibXposed remote store (`preferences("${BuildConfig.APPLICATION_ID}_preferences")`) on a background thread and broadcasts `PREFS_CHANGED`.
  3. `provider/PrefsProvider.kt` (`content://${applicationId}.preferences`, method `getAll`) serves as ContentProvider fallback.
- **WhatsApp Process Reader**:
  1. `xposed/core/RemotePrefs.kt` caches a thread-safe snapshot (`loadRemote()` → fallback `Settings.System` hook → fallback `PrefsProvider`).
  2. `xposed/core/ModuleReceivers.kt:29` listens for `PREFS_CHANGED` and calls `RemotePrefs.instance?.invalidate()`.
- **Implication for Privacy Profiles (Step 3)**:
  - Writing mapped keys atomically via `DefaultSharedPreferences.edit()` in Manager triggers `RemotePreferencesSync` + `PREFS_CHANGED` + `RemotePrefs.invalidate()`, giving live preference updates without restarting WhatsApp for hooks that read `xprefs` dynamically.

---

## 5. Existing Soft Sculptural Minimalism UI Tokens

Already present in the repository—all new JessicaWA screens must reuse these exact tokens:

- **Colors** (`app/src/main/res/values/colors.xml`):
  - Canvas: `@color/background_color` (`#F2F2F0`)
  - Cards (no M3 `surfaceTint`): `@color/surface_color` / `@color/surface_container` (`#FFFFFF`), `@color/surface_container_subtle` (`#E8E8E5`), `@color/surface_container_pill` (`#F7F7F5`)
  - Accents: Terracotta `@color/primary_color` (`#E25835`), pressed `#CC4A29`, accessible `#C94726`, soft tint `#FBEAE5`; Obsidian `@color/obsidian_ink` (`#141416`), `@color/on_obsidian` (`#FFFFFF`)
  - Semantic Badges: `@color/status_active` (`#4E8A6B` / tint `#E6F2EC`), `@color/status_warning` (`#B85D19` / tint `#FBEAE5`), `@color/status_inactive` (`#C03939` / tint `#FCEAEA`), `@color/accent_cobalt` (`#343A9E`)
- **Dimensions** (`app/src/main/res/values/dimens.xml`):
  - `@dimen/radius_card` (`24dp`), `@dimen/radius_hero_card` (`28dp`), `@dimen/radius_preference_row` (`20dp`), `@dimen/radius_sheet_top` (`32dp`), `@dimen/radius_pill` (`999dp`)
  - `@dimen/screen_horizontal_padding` (`20dp`), `@dimen/card_gutter` (`12dp`), `@dimen/card_internal_padding` (`18dp`)
- **Styles** (`app/src/main/res/values/themes.xml`):
  - `Base.AppTheme.Light` (`elevationOverlayEnabled = false`, `elevationOverlayColor = @android:color/transparent`)
  - `StatusCardStyle`, `ModernButton`, `ModernButton.Outlined`, `BottomNavStyle`
- **Navigation & Search**:
  - `activities/MainActivity.kt` (`ViewPager2` + `MainPagerAdapter`), `utils/FeatureCatalog.kt` + `activities/SearchActivity.kt`.

---

## 6. Exact Hook Injection Points (Thin Event Dispatcher)

All upstream hook edits are restricted to 1–2 line calls delegating into `com.wmods.wppenhacer.jessicawa.core.ThinEventDispatcher`.

| Event / Feature | Exact File Path | Target Method / Line | Dispatch Mode | Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Outgoing Message Send** (`onBeforeSend`, `onSlashCommand`) | `app/src/main/java/com/wmods/wppenhacer/xposed/core/WppCore.kt` | `actionUser` (`Unobfuscator.loadActionUser(loader)`) at `L112`, `senderMethod` filter (returns `List`, params include `String` + `List<UserJid>`) at `L265-293` | **Sync (`<500ms`)** | Hook `before` on `senderMethod` (registered from isolated `jessicawa` Feature) to rewrite `args[textIdx]` or cancel send (`result = emptyList<Any>()`). Reuse `WppCore.sendMessage(number, message)` for Scheduler/Auto-Reply/`jwa.reply`. |
| **Incoming Message Receive** (`onMessageReceived`, Auto-Reply) | `app/src/main/java/com/wmods/wppenhacer/xposed/features/general/Tasker.kt` | `hookReceiveMessage()` at `L44-66` using `Unobfuscator.loadReceiptMethod(classLoader)` | **Async** | Prefer hooking `Unobfuscator.loadReceiptMethod(classLoader)` inside an isolated `jessicawa` Feature (so it works even when `tasker` pref is off). Extract `FMessageWpp.Key(args[3]).fMessage` (`remoteJid`, `phoneNumber`, `messageStr`), skip `args[4] == "sender"` and `userJid.isStatus`. |
| **Message Revoked** (`onMessageRevoked`) | `app/src/main/java/com/wmods/wppenhacer/xposed/features/general/AntiRevoke.kt` | `antiRevokeMessageMethod.hook { before { ... } }` at `L209-238` (`Unobfuscator.loadAntiRevokeMessageMethod`) | **Async** | 1-line async dispatch with `FMessageWpp` DTO when revocation is detected. |
| **Status Viewed** (`onStatusViewed`) | `app/src/main/java/com/wmods/wppenhacer/xposed/features/providers/MenuStatusProvider.kt` | `menuStatusMethod.hook { after { ... } }` at `L71-109` & `Unobfuscator.loadStatusPlaybackNavigationMethod` (`Unobfuscator.kt:3039`) | **Async** | Emit `StatusItemWpp` DTO (`senderJid`, `isMediaFile`, `messageStr`) when status playback opens/advances. |
| **Status & View Once Media Download** (Smart Media Organizer) | `app/src/main/java/com/wmods/wppenhacer/xposed/features/media/StatusDownload.kt` & `DownloadViewOnce.kt` | `StatusDownload.getStatusDestination()` (`L192-204`) & `DownloadViewOnce.downloadFile()` (`L105-124`) | **Async / IO** | Route destination subfolder resolution through `SmartMediaOrganizer.resolveDestination(...)` (`<DownloadDir>/JessicaWA/<SanitizedContactName>/`) when enabled. |
| **Chat Opened** (`onChatOpened`) | `app/src/main/java/com/wmods/wppenhacer/xposed/core/WppCore.kt` | `hookConversationUserJid()` at `L158-186` & `WppCore.addListenerActivity` (e.g. `ContactVerify.kt:66`) | **Async** | Subscribe via `WppCore.addListenerActivity` from isolated `jessicawa` Feature—zero upstream edits required. |
| **Voice Note Transcription** (AI Companion) | `app/src/main/java/com/wmods/wppenhacer/xposed/features/others/AudioTranscript.kt` | `Unobfuscator.loadTranscribeMethod` at `L48-80` | **Async (Bridge IPC)** | Pass transcribed text to Manager Bridge for BYOK AI summary. |

---

## 7. Isolated Package Layout (`com.wmods.wppenhacer.jessicawa.*`)

Keeping new code in a dedicated package inside `:app` avoids breaking YukiHook KSP generation, `R` / `BuildConfig` access, and `FeatureRegistry` wiring while maintaining strict separation from upstream files.

```text
app/src/main/java/com/wmods/wppenhacer/jessicawa/
├── bridge/          # Isolated JessicaWA Manager <-> WhatsApp IPC (ContentProvider/Service)
│   ├── JessicaWABridgeProvider.kt
│   └── JessicaWABridgeClient.kt
├── core/            # Shared DTOs, ThinEventDispatcher, RiskRegistry, PresetExporter
│   ├── ThinEventDispatcher.kt
│   ├── FeatureRiskRegistry.kt
│   └── PresetConfigManager.kt
├── diagnostics/     # Phase 1B: HookHealthRegistry, CrashGuard (Safe Mode), HookHealth UI
├── profiles/        # Phase 2A: PrivacyProfileManager, Auto-Schedule, JessicaWAProfileTileService
├── automation/      # Phase 2B: Room ScheduledMessage DB, MessageScheduler, AutoReplyEngine, SmartMediaOrganizer
├── plugins/         # Phase 3A: QuickJS Sandbox, PermissionGate, .jwaplugin loader, Plugin Store UI
└── ai/              # Phase 3B: EncryptedSharedPreferences BYOK store, AI Bridge Client, /sum & /rewrite
```

### Upstream Touch Budget
To keep future `git merge` / `git rebase` clean, only these upstream files should receive minimal 1–2 line additions across all phases:
1. `FeatureRegistry.kt` — register isolated `jessicawa` Xposed `Feature` entrypoints.
2. `FeatureLoader.kt` & `CrashHandler.kt` — 1-line `HookHealthRegistry` + `CrashGuard` calls.
3. `AntiRevoke.kt` — 1-line `onMessageRevoked` async dispatch.
4. `StatusDownload.kt` & `DownloadViewOnce.kt` — 1-line destination resolver delegation to `SmartMediaOrganizer`.
5. `AndroidManifest.xml` — declare JessicaWA Activities, `TileService`, and `JessicaWABridgeProvider`.
6. `FeatureCatalog.kt` & `MainActivity.kt` / `BasePreferenceFragment.kt` — wire risk badges, Diagnostics/Profiles/Plugins/AI entrypoints without altering existing preference keys.
