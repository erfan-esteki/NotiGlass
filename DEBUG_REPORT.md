# NotiGlass Engineering Audit, Root-Cause & Redesign Report

**Target Project:** NotiGlass (`com.notiglass.app`)  
**Audited Baseline:** `notiglass-source.zip` (v1.x, `targetSdk = 35`)  
**Fixed Release:** v2.0.0 (`versionCode = 200`, `targetSdk = 36`, `compileSdk = 36`, `minSdk = 26`)  
**Report Date:** December 16, 2026

---

## 1. Mission 2 — Root-Cause Report: Silent Background Inactivity

### Executive Summary
In the original codebase, NotiGlass did not fail due to a single typo; it silently became inactive over time—even while the UI Switch and status notification continued claiming it was ON—due to **six compounding lifecycle, binding, detection, and state-truthfulness defects**:

### Confirmed Root Causes (Exact File & Line Evidence)

1. **RC-1 (Critical) — Illegal / Failing `startForeground(FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` inside an OS-Bound `NotificationListenerService`**
   - **Evidence:** `AndroidManifest.xml:12-13,43,49-51` declared `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, and `android:foregroundServiceType="specialUse"` on `NotiGlassListenerService`. Inside `NotiGlassListenerService.kt:71-79` (`onListenerConnected`), `repo.refreshAllAsync` dispatched onto a background coroutine thread (`NotiGlassRepository.kt:26-27`) and called `syncForegroundNotification(...)` (`NotiGlassListenerService.kt:286-333`), which called `startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` (`lines 314-323`) inside a `try { ... } catch (_: Exception) {}` (`line 325`).
   - **Mechanism & Impact:** `NotificationListenerService` is bound via `onBind` by `NotificationManagerService`, NOT started via `startForegroundService()`. On Android 12–16 (API 31–36), promoting an unbound/background-bound service asynchronously from a background coroutine without an active foreground-service start exemption throws `ForegroundServiceStartNotAllowedException` (or `SecurityException` if `POST_NOTIFICATIONS` was denied). Line `325` swallowed the exception silently, leaving `isInForeground = false`, failing to keep any foreground promotion, and still triggering Google Play `FOREGROUND_SERVICE_SPECIAL_USE` policy rejection.
   - **Fix Applied:** Removed `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `foregroundServiceType="specialUse"`, and all `startForeground()`/`stopForeground()` calls (`AndroidManifest.xml`, `NotiGlassListenerService.kt`, `SummaryNotificationManager.kt`). Relied properly on Android's native `NotificationListenerService` system binding plus resilient `JobScheduler` + `BootReceiver` recovery.

2. **RC-2 (Critical) — Unconditional Instance Clearing on Overlapping Listener Lifecycles**
   - **Evidence:** `NotiGlassListenerService.kt:82-95` (`onListenerDisconnected` lines `84-85`; `onDestroy` lines `91-92`):
     ```kotlin
     override fun onListenerDisconnected() {
         super.onListenerDisconnected()
         instanceRef = null
         _isServiceConnected.value = false
     ...
     override fun onDestroy() {
         instanceRef = null
         _isServiceConnected.value = false
     ```
   - **Mechanism & Impact:** When Android OS restarts, rebinds, or updates the service connection, the framework frequently creates the new `NotiGlassListenerService` instance and calls `onListenerConnected()` on the new instance *before* `onDestroy()` or `onListenerDisconnected()` finishes on the previous instance. Because lines `84-85` and `91-92` wiped the shared static `instanceRef` and `_isServiceConnected` unconditionally without identity comparison (`instanceRef?.get() === this`), the old instance erased the live active reference and set `_isServiceConnected = false`.
   - **Fix Applied:** Added `@Volatile` to `instanceRef` and guarded both `onListenerDisconnected()` and `onDestroy()` with `if (instanceRef?.get() === this)` before clearing `instanceRef` or `_isServiceConnected.value`.

3. **RC-3 (High) — Fragile Substring Matching in `isNotificationAccessGranted()` Blocks Rebind**
   - **Evidence:** `NotiGlassListenerService.kt:384-391`:
     ```kotlin
     val componentName = ComponentName(context, NotiGlassListenerService::class.java).flattenToString()
     return enabledListeners.contains(componentName)
     ```
     Called as a hard precondition inside `requestServiceRebind()` (`line 374`).
   - **Mechanism & Impact:** `Settings.Secure.enabled_notification_listeners` stores colon-delimited flattened `ComponentName`s, which on several AOSP/OEM builds appear in short relative form (`com.notiglass.app/.service.NotiGlassListenerService`) rather than full form (`com.notiglass.app/com.notiglass.app.service.NotiGlassListenerService`). When stored in short form, `enabledListeners.contains(componentName)` returns `false`, causing `requestServiceRebind()` to skip `NotificationListenerService.requestRebind()` altogether—leaving the listener permanently dead until the user toggles the OS setting manually. Conversely, plain `.contains()` is also vulnerable to prefix substring collisions.
   - **Fix Applied:** Replaced with `ListenerRecovery.isNotificationAccessGranted()` using `NotificationManager.isNotificationListenerAccessGranted(component)` (API 27+) and `ListenerRecovery.parseEnabledListeners()` splitting strictly on `':'` and matching canonical full and short `ComponentName` forms cleanly.

4. **RC-4 (Critical) — Zero Process-Death Recovery, Zero Periodic Health Check, and Single-Shot Rebind Race**
   - **Evidence:** Original project had no `WorkManager` or `JobScheduler` health check, and `NotiGlassListenerService.kt:87` + `BootReceiver.kt:15` issued only a single synchronous `requestRebind()` call.
   - **Mechanism & Impact:** When the app process is killed via `SIGKILL` (Android Low Memory Killer, OEM aggressive task killers like MIUI/OneUI/ColorOS, or Android App Standby/Freezer), `onListenerDisconnected()` and `onDestroy()` are **never called**. If `NotificationManagerService` drops or throttles the initial `requestRebind()` right after `BOOT_COMPLETED` or `MY_PACKAGE_REPLACED` while the package is still settling, no retry ever runs—NotiGlass remains completely dead in the background indefinitely until the user manually opens `MainActivity`.
   - **Fix Applied:** Implemented `ListenerHealthJobService` (persisted 15-minute `JobScheduler` periodic health check `JOB_ID_PERIODIC = 7101` plus delayed one-shot `JOB_ID_REBIND = 7102` scheduled from `onListenerDisconnected()` and `BootReceiver`), backed by `ListenerRecovery.decideRecoveryAction()` which escalates from `requestRebind()` to a 15-minute cooldown-protected `PackageManager.setComponentEnabledSetting(DISABLED -> ENABLED, DONT_KILL_APP)` + `requestRebind()` after 2 failed rebinds, and always ensures the component is not stranded `DISABLED` on startup (`ensureListenerComponentEnabled`).

5. **RC-5 (High) — False "Active" Status in UI and Compact Notification While Filtering Is Dead**
   - **Evidence:**
     - `BootReceiver.kt:20-25` passed `isFilterActive = app.repository.isFilterEnabled.value` (a `SharedPreferences` boolean defaulting to `true` at `NotiGlassRepository.kt:53`) to `SummaryNotificationManager.updateCompactLog(...)`, which rendered `"NotiGlass فعال است"` (`SummaryNotificationManager.kt:120-124`) even when Notification Access was revoked or the listener was unbound!
     - `MainViewModel.kt:131-138` passed `repo.isFilterEnabled.value` instead of actual listener connectivity.
     - `DashboardScreen.kt:130-141` kept the master shield pill visibly highlighted `"سپر هوشمند: فعال"` based solely on `isFilterEnabled`, hiding battery-restriction status unless `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` had not been granted.
   - **Fix Applied:** Created `ListenerHealthState` (`ACTIVE`, `PAUSED_BY_USER`, `PERMISSION_MISSING`, `DISCONNECTED`, `BATTERY_RESTRICTED`) via `ListenerRecovery.deriveHealthState(...)`, which strictly requires BOTH `hasConsent && hasNotificationAccess` AND `isServiceConnected` before `ACTIVE` can ever be reported. Updated both `DashboardScreen` and `SummaryNotificationManager` to display truthful status and guided recovery links.

6. **RC-6 (Medium) — Main/Binder Thread Contention & Concurrent Map Races During Notification Bursts**
   - **Evidence:** `NotiGlassListenerService.kt:176-209, 246-256` performed synchronous `PackageManager.getApplicationInfo()`, feature extraction, AI scoring, `dismissActiveIfPresent()`, and `recentByKey`/`recentByContent` eviction directly on Android's `INotificationListener` binder thread whenever `aiEngine.isCacheReady()` was `true`.
   - **Mechanism & Impact:** On post-Doze burst delivery, simultaneous binder threads mutate `recentByKey.clear()` (`line 253`) and `appNameCache.clear()` (`line 351`), risking lost deduplication or binder starvation.
   - **Fix Applied:** `NotiGlassListenerService.handlePosted()` extracts an immutable `PostedSnapshot` and dispatches deduplication, `RuleEvaluator`, `OnDeviceNotiAi`, dismissal, and SQLite upsert onto `repo.runOnDbThread` (`Dispatchers.IO.limitedParallelism(1)`).

---

### Exact Lifecycle Behavior After Fixes

| System Event | What Happens Under the Fixed Architecture |
|---|---|
| **1. Device Reboot (`BOOT_COMPLETED`)** | Android `NotificationManagerService` automatically attempts to rebind approved listeners after Direct Boot / unlock. In addition, `BootReceiver` receives `ACTION_BOOT_COMPLETED`, ensures `NotiGlassListenerService` component is enabled, schedules persisted `ListenerHealthJobService` (`15 min`), schedules a `4s` delayed rebind job (`JOB_ID_REBIND`), and runs `ListenerRecovery.executeHealthCheckAndRecover("BOOT_COMPLETED")` under `goAsync()`. If binding hasn't completed yet, the 4s job triggers `requestRebind()` once the system finishes boot settling. |
| **2. Force-Stop (Settings > Force Stop)** | Android immediately kills the app (`REASON_USER_STOPPED`), clears `JobScheduler` jobs (until next user launch), and places the app in the **stopped** state where `BOOT_COMPLETED` and implicit broadcasts are blocked until the user opens the app again. **Android system `NotificationListenerService` rebinding may also be suspended until launch.** When the user next opens `MainActivity`, `onResume()` runs `ListenerRecovery.executeHealthCheckAndRecover("RESUME")`, records `REASON_USER_STOPPED` in diagnostics, re-schedules `ListenerHealthJobService`, re-requests rebind, or truthfully displays `DISCONNECTED` with a 1-tap `Reconnect Now` CTA. |
| **3. App Update (`MY_PACKAGE_REPLACED`)** | Android unbinds the old APK's listener during package replacement. Immediately after install finishes, `BootReceiver` receives `ACTION_MY_PACKAGE_REPLACED`, schedules `ListenerHealthJobService`, runs `executeHealthCheckAndRecover("PACKAGE_REPLACED")`, and schedules a `4s` delayed rebind job so filtering resumes without requiring the user to reopen the app. |
| **4. Permission Revocation & Android 13+ Restricted Settings** | If the user revokes Notification Access (or OS resets unused permissions / Restricted Settings blocks sideloaded toggle), `ListenerRecovery.isNotificationAccessGranted()` immediately detects the revocation on next job or resume, sets `ListenerHealthState.PERMISSION_MISSING`, logs `HEALTH_CHECK` (`PERM_MISSING`), updates the optional summary notification truthfully, and guides the user via Dashboard directly to `ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS` (plus an expandable Android 13+ *Allow restricted settings* guide). |
| **5. Battery Optimization / App Standby / Background Restricted** | NotiGlass no longer requests `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (Play policy compliant). `ListenerRecovery.isBackgroundRestricted()` checks `ActivityManager.isBackgroundRestricted()` (API 28+). If the user or OEM system puts the app into **Restricted** background mode, `deriveHealthState()` surfaces `BATTERY_RESTRICTED` on the Dashboard and status notification with a direct deep link to `ACTION_APPLICATION_DETAILS_SETTINGS` ("App Battery Settings") recommending *Optimized* or *Unrestricted*. |
| **6. Long Idle & Android Doze (`deviceidle`)** | `NotificationListenerService` runs inside a system-bound process exemption whenever `NotificationManagerService` delivers posted notifications across maintenance windows or high-priority wakes. If an aggressive OEM killer tears down the process during deep idle, the persisted 15-minute `ListenerHealthJobService` wakes in the next JobScheduler maintenance window, reads `ApplicationExitInfo`, requests `requestRebind()` (or `DISABLED -> ENABLED` toggle + `requestRebind()` after 2 failed rebinds with a 15-minute cooldown), and logs a privacy-safe recovery event. |

---

## 2. Mission 1 — Complete Line-by-Line Audit Table

### Part A — Confirmed Defects (Fixed in Place)

| ID | Severity | File & Original Line/Function | Evidence | Impact | Exact Fix Applied |
|---|---|---|---|---|---|
| **AUD-01** | **Critical** | `AndroidManifest.xml:12-13,43,49-51`; `NotiGlassListenerService.kt:72-79,286-333` | `startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` called from background coroutine inside OS-bound `NotificationListenerService` | Throws `ForegroundServiceStartNotAllowedException` on API 31–36; silently swallowed at line `325`; causes Google Play FGS policy rejection | Removed FGS permissions/metadata and `startForeground`/`stopForeground` completely; kept native `NotificationListenerService` + `JobScheduler` recovery |
| **AUD-02** | **Critical** | `NotiGlassListenerService.kt:84-86,91-93` | Unconditional `instanceRef = null` and `_isServiceConnected.value = false` in `onListenerDisconnected` / `onDestroy` | Overlapping rebind lifecycles overwrite the active instance reference with `null` and false disconnect state | Added `@Volatile` and `if (instanceRef?.get() === this)` identity check before clearing state |
| **AUD-03** | **Critical** | `NotiGlassListenerService.kt:372-391` | `enabledListeners.contains(componentName)` with full `flattenToString()` | Short-form entries (`pkg/.service.Cls`) return `false`, blocking `requestRebind()`; prefix substring spoofing possible | Replaced with `NotificationManager.isNotificationListenerAccessGranted` (API 27+) + `ListenerRecovery.parseEnabledListeners()` colon-token parser |
| **AUD-04** | **Critical** | `BootReceiver.kt:14-29`; `NotiGlassApp.kt` | Single-shot rebind with zero periodic watchdog and no escalation on failed rebinds | Process kill (`SIGKILL`) or boot-race unbind leaves filtering dead indefinitely | Added `ListenerHealthJobService` (15-min persisted periodic + delayed rebind) + `ListenerRecovery` cooldown-protected component-toggle escalation |
| **AUD-05** | **High** | `BootReceiver.kt:20-25`; `MainViewModel.kt:131-138`; `SummaryNotificationManager.kt:120-124` | Status notification & UI passed `isFilterEnabled` preference boolean instead of live permission/binding state | App displays "Active" while permission is missing or listener is unbound | Introduced 5-state `ListenerHealthState` (`deriveHealthState`) driving both Dashboard hero card and `SummaryNotificationManager` |
| **AUD-06** | **Critical** | `AndroidManifest.xml:15-17` | `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" tools:ignore="QueryAllPackagesPermission" />` | Automatic Google Play Store rejection for broad app-inventory access | Removed `QUERY_ALL_PACKAGES`; replaced with `<queries>` (`MAIN` + `LAUNCHER`) + `android.appInfo` extra fallback in `NotiGlassListenerService` |
| **AUD-07** | **Critical** | `AndroidManifest.xml:10`; `MainActivity.kt:125-136` | `<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />` + intent launcher | Google Play rejection under Battery Optimization exemption policy | Removed permission and intent; replaced with passive `isBackgroundRestricted()` warning linking to `ACTION_APPLICATION_DETAILS_SETTINGS` |
| **AUD-08** | **Critical** | `AndroidManifest.xml:21`; `res/xml/backup_rules.xml:3-6` | `allowBackup="true"` without `dataExtractionRules`/`fullBackupContent` wired in manifest, and `backup_rules.xml` explicitly had `<include domain="database" path="." />` | Third-party notification titles and message bodies in `notiglass.db` leaked to Google Drive Cloud Backup | Wired `dataExtractionRules="@xml/backup_rules"` and `fullBackupContent="@xml/full_backup_rules"`, both explicitly `<exclude domain="database" path="." />` |
| **AUD-09** | **Critical** | `MainActivity.kt` (missing disclosure flow) | Immediately launched `ACTION_NOTIFICATION_LISTENER_SETTINGS` with no Prominent Disclosure or affirmative consent | Violates Google Play User Data Prominent Disclosure & Consent Requirement | Added `OnboardingDisclosureScreen` + `ProminentDisclosureModal` with data-access/use disclosure, affirmative consent flag (`disclosure_accepted`), Decline option, and in-app Privacy Policy |
| **AUD-10** | **High** | `app/build.gradle.kts:11,16` | `compileSdk = 35`, `targetSdk = 35` | Fails Google Play's August 31, 2026 mandatory Android 16 (`targetSdk = 36`) submission requirement | Upgraded to `compileSdk = 36`, `targetSdk = 36` + `android.suppressUnsupportedCompileSdk=36` |
| **AUD-11** | **High** | `AndroidManifest.xml:55-58` | `BootReceiver` declared `android:exported="true"` with system-only `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` intent filter | Allows any external app to send spoofed intents to `BootReceiver` | Set `android:exported="false"` (system broadcasts continue to deliver cleanly) |
| **AUD-12** | **High** | `AndroidManifest.xml:19-26` | No explicit `android:usesCleartextTraffic="false"` or `networkSecurityConfig` | Fails security hardening checks for explicit cleartext prohibition | Added `android:usesCleartextTraffic="false"` + `res/xml/network_security_config.xml` |
| **AUD-13** | **High** | `ai/TextNormalizer.kt:20,24-42` vs `AiBrainScreen.kt:51` | `TextNormalizer.normalize()` never mapped Persian/Arabic percent signs (`٪` `U+066A`, `﹪` `U+FE6A`, `％` `U+FF05`) to `%`, and `PERCENT_REGEX` missed `100%` | `"تخفیف ۵۰٪"` failed `hasPercentageOffer()`, dropping the `+2.1f` promo feature on real Persian ads! | Normalized `٪`/`﹪`/`％` -> `%`, collapsed duplicate whitespace, and updated `PERCENT_REGEX` for `1..100%` |
| **AUD-14** | **Medium** | `ai/TextNormalizer.kt:19,85` | `OTP_REGEX = Regex("\\b\\d{4,8}\\b")` matched blindly | Round Toman prices (`50000 تومان`) and years (`2026`, `1405`) falsely got `-2.0f` `s:otp_digits` protection | Ignored round multiples of `1000` and required auth-context tokens (`کد`, `رمز`, `otp`, `pin`, etc.) for 4-digit year-like numbers |
| **AUD-15** | **Medium** | `ai/OnDeviceNotiAi.kt:433-438` | `isGenericChannel` only checked exact match or `_` prefix/suffix (`"${token}_"` / `"_${token}"`) | Hyphenated/space/dot channels like `"fcm-default"` or `"default.channel"` bypassed dampening and could poison all notifications on that channel | Split normalized channel name on non-alphanumeric delimiters (`CHANNEL_SPLIT_REGEX`) before checking `genericChannelTokens` |
| **AUD-16** | **High** | `data/NotiGlassDatabase.kt:292-330` | `updateNotificationFeedback` trusted stale UI `record.userFeedback` / `record.decision` instead of current DB state | Rapid double-taps or concurrent updates inflated `feedback_count` and `cleaned_count`/`kept_count` in `daily_app_stats` | Refactored `updateNotificationFeedback(recordId, ...)` to read current DB row inside transaction atomically and return `Boolean` |
| **AUD-17** | **Medium** | `data/NotiGlassDatabase.kt:203-216` | Rapid-update stats adjustment applied both `-1` and `+1` deltas to `record.timestamp`'s day key | Updates crossing midnight left stale counts on yesterday's day key | Separated `oldDayKey = getDayKey(matchedKeyTime)` decrement and `newDayKey = getDayKey(record.timestamp)` increment when days differ |
| **AUD-18** | **Medium** | `data/NotiGlassDatabase.kt:641` | `MAX_ITEMS_PER_BUCKET = 10` + no time-based notification expiration | High-volume apps evicted entries in minutes, breaking the 30-minute DB dedup check, while stale older notifications stayed forever if volume dropped | Raised bucket cap to `50` and added `pruneExpiredNotifications` (7-day auto-expiry) |
| **AUD-19** | **Medium** | `NotiGlassListenerService.kt:113-118,335-340` | Ignored `!sbn.isClearable`, `FLAG_NO_CLEAR`, `EXTRA_MEDIA_SESSION`, and left orphaned `FLAG_GROUP_SUMMARY` banners behind | Could attempt to cancel non-clearable/media notifications or leave ghost group summary banners | Added `sbn.isClearable`, `FLAG_NO_CLEAR`, `EXTRA_MEDIA_SESSION` guards plus orphaned `FLAG_GROUP_SUMMARY` cleanup |
| **AUD-20** | **Medium** | `NotiGlassListenerService.kt:176-209,246-256`; `ui/MainViewModel.kt:112-125` | Synchronous `PackageManager` lookup + scoring + `ConcurrentHashMap.clear()` on binder thread; synchronous SQLite preload on UI thread in `testAiOnSample` | Binder-thread contention, potential `StrictMode` disk-read violation on UI thread, and map-clear race | Offloaded listener processing onto single-threaded `dbDispatcher`; made `testSampleAsync` suspend on `dbDispatcher` |
| **AUD-21** | **Medium** | `MainActivity.kt:58,73,78` | Non-saveable `mutableIntStateOf(0)`, unconditional `POST_NOTIFICATIONS` prompt on cold start, hardcoded `LayoutDirection.Rtl` | Lost active tab on rotation/process recreation; startled users with permission dialog before explanation; broke English LTR layout | Switched to `rememberSaveable`, triggered `POST_NOTIFICATIONS` contextually when enabling Compact Summary, and bound `LayoutDirection` + `LocalContext` to active locale |
| **AUD-22** | **Medium** | `ui/theme/Theme.kt:54-86`; `ui/components/GlassComponents.kt`; `ui/screens/AiBrainScreen.kt:262-272` | Dark-only theme with hardcoded `Color` in `Typography`; `<48dp` clickable boxes without semantic roles; duplicate unconfirmed `Reset AI Memory` buttons | Poor light-mode/accessibility usability; accidental 1-tap wipe of AI memory; no confirmation dialogs | Full Material 3 Light + Dark + Dynamic Color themes, `48dp` touch targets, TalkBack semantics, confirmation dialogs for Clear/Reset |
| **AUD-23** | **High** | `gradle/wrapper/*` (missing `gradlew`, `gradlew.bat`, `gradle-wrapper.jar`); `.gitignore`; `settings.gradle.kts` | Missing Gradle Wrapper scripts; `.gitignore` only ignored keystores; `mavenCentral()` lacked fallback mirror | Project failed CI `./gradlew` invocation and committed build outputs; cold cloud builds hit Maven Central HTTP 429 | Generated Gradle `8.8` wrapper scripts/jar, hardened `.gitignore`, added Google Maven Central mirror before `mavenCentral()` |
| **AUD-24** | **Medium** | `app/build.gradle.kts:18,26-50`; `app/proguard-rules.pro:2-3` | `versionCode` defaulted to `2` locally; overly broad `-keep class com.notiglass.app.service.** { *; }` blocked R8 shrinking; hardcoded `"notiglass"` alias | Unpredictable local versioning; wasted bytecode size in release builds | Deterministic `200`/`2.0.0` defaults, `keystore.properties` + env var signing fallback, surgical R8 component keep rules + debug log stripping |
| **AUD-25** | **Medium** | `app/src/test/` (absent) | Zero unit or instrumentation tests existed in the repository | Core AI, text normalization, and recovery logic had no automated regression protection | Added 4 JUnit4 suites (`TextNormalizerTest`, `RuleEvaluatorTest`, `OnDeviceNotiAiTest`, `ListenerRecoveryTest`) |

### Part B — Environmental / Platform Risks (Non-Code External Factors)

| ID | Risk / Hypothesis | Scope & Evidence | Mitigation Built Into v2.0.0 |
|---|---|---|---|
| **RSK-01** | Aggressive OEM Background Killers (MIUI/HyperOS, OneUI, ColorOS, EMUI) | Vendor task managers force-freeze or kill bound services outside standard AOSP Doze (`ApplicationExitInfo` codes `14` `APP_FREEZER` / `3` `LOW_MEMORY`) without declaring `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Truthful `BATTERY_RESTRICTED` state detection, 15-min `ListenerHealthJobService` + `BootReceiver` rebind escalation, and user-facing guidance to `ACTION_APPLICATION_DETAILS_SETTINGS` |
| **RSK-02** | Android 15/16 Sensitive Notification / OTP Redaction | Android 15+ system redacts sensitive 2FA OTP content from non-companion / untrusted notification listeners at framework level | Keep-first `RuleEvaluator` + `TextNormalizer` preserve OTP notifications unconditionally when visible; never falsely dismisses notifications with empty/redacted text (`if (title.isBlank() && bodyText.isBlank()) return`) |
| **RSK-03** | Google Play Human Reviewer Scrutiny on `NotificationListenerService` | Manual reviewers verify Prominent Disclosure placement and core focus purpose | Full first-run `OnboardingDisclosureScreen`, `ProminentDisclosureModal`, in-app `PrivacyPolicyModalDialog`, zero `INTERNET` permission, and detailed `PLAY_STORE_CHECKLIST.md` notes |

---

## 3. Unified Patch / Diff Summary

Compared against the original baseline (`notiglass-source.zip`), **33 files were modified**, **34 files were added**, **2 obsolete API-26 adaptive-icon wrapper files were moved** (`mipmap-anydpi-v26` -> `mipmap-anydpi`, counted as deleted in the old folder and added in `mipmap-anydpi`), and **1 file was unchanged** (`build.gradle.kts`):
- **Text diff footprint:** `+7,484 insertions / -1,736 deletions` across all non-binary source, test, resource, config, and documentation files.
- **Key Added Files:**
  - `LICENSE`, `PRIVACY_POLICY.md`, `PLAY_STORE_CHECKLIST.md`, `DEBUG_REPORT.md`, `playstore-icon-512x512.png`
  - `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`
  - `app/src/main/java/com/notiglass/app/ai/RuleEvaluator.kt`
  - `app/src/main/java/com/notiglass/app/service/ListenerRecovery.kt`
  - `app/src/main/java/com/notiglass/app/service/ListenerHealthJobService.kt`
  - `app/src/main/java/com/notiglass/app/ui/screens/OnboardingDisclosureScreen.kt`
  - `app/src/main/java/com/notiglass/app/ui/screens/RulesScreen.kt`
  - `app/src/main/res/drawable/ic_launcher_monochrome.xml`
  - `app/src/main/res/mipmap-anydpi/ic_launcher{,_round}.xml` (moved from `mipmap-anydpi-v26/`)
  - `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher{,_round}.png` (10 density PNGs)
  - `app/src/main/res/values-fa/strings.xml`, `app/src/main/res/values-night/themes.xml`
  - `app/src/main/res/xml/full_backup_rules.xml`, `app/src/main/res/xml/network_security_config.xml`
  - `app/src/test/java/com/notiglass/app/ai/{TextNormalizerTest,RuleEvaluatorTest,OnDeviceNotiAiTest}.kt`
  - `app/src/test/java/com/notiglass/app/service/ListenerRecoveryTest.kt`
- **Key Modified Files:** `settings.gradle.kts`, `gradle.properties`, `.gitignore`, `.github/workflows/build-apk.yml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `AndroidManifest.xml`, `res/xml/backup_rules.xml`, `res/values/{colors,strings,themes}.xml`, `res/drawable/{ic_launcher_background,ic_launcher_foreground,ic_notiglass_status}.xml`, `NotiGlassApp.kt`, `MainActivity.kt`, `Models.kt`, `TextNormalizer.kt`, `OnDeviceNotiAi.kt`, `NotiGlassDatabase.kt`, `NotiGlassRepository.kt`, `BootReceiver.kt`, `NotiGlassListenerService.kt`, `SummaryNotificationManager.kt`, `MainViewModel.kt`, `Theme.kt`, `AppIconCache.kt`, `GlassComponents.kt`, `DashboardScreen.kt`, `NotificationFeedScreen.kt`, `AiBrainScreen.kt`, `README.md`, `gradle/wrapper/gradle-wrapper.properties`.

---

## 4. Mission 3 — Icon Design Rationale & Asset Inventory

### Concept: "Prism Filter Bell"
NotiGlass's new original icon replaces the generic sharp shield-and-sparkle with a calm, unmistakable **notification + glass filter** metaphor:
1. **Sapphire Night Field (`#080F24` -> `#132452`)** with soft cyan (`#38BDF8`) and mint (`#2DD4BF`) optical radial glow matching the Material 3 Frosted Prism palette.
2. **Upper Notification Bell Silhouette (`#FFFFFF` -> `#CCECFD`)**: instantly readable at `24dp` and `48dp` launcher sizes as a notification tool.
3. **Frosted Cyan-Mint Glass Prism Lens Bar (`#7DD3FC` -> `#38BDF8` -> `#2DD4BF`)**: sweeps cleanly across the bell's lower waist with a subtle specular rim, symbolizing intelligent on-device optical filtering.
4. **Glowing Mint Signal Clapper (`#2DD4BF`)**: sits isolated beneath the prism lens, representing the single important signal allowed through after noise is filtered out.

### Complete Icon Asset Manifest (Wired into `AndroidManifest.xml` & Adaptive Resources)

| Asset Path | Format & Dimensions | Size (Bytes) | Purpose |
|---|---|---|---|
| `playstore-icon-512x512.png` | PNG 32-bit, `512x512` (full-bleed) | 57,775 | Google Play Store High-Res App Icon |
| `app/src/main/res/mipmap-anydpi/ic_launcher.xml` | Adaptive Icon XML (API 26+) | 344 | Adaptive launcher icon + monochrome |
| `app/src/main/res/mipmap-anydpi/ic_launcher_round.xml` | Adaptive Icon XML (API 26+) | 344 | Adaptive round launcher icon + monochrome |
| `app/src/main/res/drawable/ic_launcher_background.xml` | VectorDrawable (`108x108dp`) | 1,789 | Sapphire gradient & optical glow background |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | VectorDrawable (`108x108dp`) | 2,877 | Bell + frosted prism + signal jewel inside 66dp safe zone |
| `app/src/main/res/drawable/ic_launcher_monochrome.xml` | VectorDrawable (`108x108dp`) | 1,079 | Android 13–16 Material You themed icon silhouette |
| `app/src/main/res/drawable/ic_notiglass_status.xml` | VectorDrawable (`24x24dp`) | 892 | White status-bar small notification icon |
| `app/src/main/res/mipmap-mdpi/ic_launcher.png` & `_round.png` | PNG `48x48` | 2,759 / 3,231 | Legacy MDPI icons |
| `app/src/main/res/mipmap-hdpi/ic_launcher.png` & `_round.png` | PNG `72x72` | 4,640 / 5,310 | Legacy HDPI icons |
| `app/src/main/res/mipmap-xhdpi/ic_launcher.png` & `_round.png` | PNG `96x96` | 6,868 / 7,731 | Legacy XHDPI icons |
| `app/src/main/res/mipmap-xxhdpi/ic_launcher.png` & `_round.png` | PNG `144x144` | 11,562 / 12,952 | Legacy XXHDPI icons |
| `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png` & `_round.png` | PNG `192x192` | 16,790 / 18,315 | Legacy XXXHDPI icons |

---

## 5. Mission 4 — UI/UX Redesign Summary

### Core Design Decisions
- **Material 3 / Material You Frosted Prism Identity:** Replaced custom non-standard hardcoded dark-only neon components with genuine Material 3 `Surface`, `Card`, `NavigationBar`, `SingleChoiceSegmentedButtonRow`, `FilterChip`, `Switch`, `AlertDialog`, and `Scaffold` with `WindowInsets.safeDrawing`, supporting System, Dark, and Light themes plus Android 12+ wallpaper-derived `dynamicDarkColorScheme` / `dynamicLightColorScheme`.
- **Full Bilingual Localization & Bidirectional Layout:** Extracted all UI strings to `values/strings.xml` (English) and `values-fa/strings.xml` (Persian), added runtime in-app language switching (`System` / `English` / `فارسی`) with automatic `LayoutDirection.Ltr` / `LayoutDirection.Rtl` and locale-aware digit formatting.
- **Accessibility & Ergonomics:** Enforced `>= 48.dp` minimum touch targets (`Modifier.defaultMinSize(minHeight = 48.dp)`), TalkBack semantic roles/headings/state descriptions (`heading()`, `stateDescription`, clear `contentDescription` on icon actions), `FlowRow` wrapping under large font scales, and WCAG-AA contrast tokens across both Light and Dark themes.
- **Edge-to-Edge & Predictive Back:** Dynamic `enableEdgeToEdge` updates status/navigation bar icon brightness automatically based on active Light/Dark theme; `android:enableOnBackInvokedCallback="true"` plus `BackHandler` smoothly navigates secondary tabs back to Overview.

### Screen-by-Screen Changes

| Screen | Status | Before -> After Rationale |
|---|---|---|
| `OnboardingDisclosureScreen.kt` | **New** | Previously absent (jumped directly into system settings). Now explains Notification Access, 100% offline processing, 7-day backup-excluded storage, Privacy Policy viewer, and requires affirmative consent (`I Agree` vs `Not Now`). |
| `DashboardScreen.kt` | **Redesigned** | Previously hid disconnect/battery nuances behind a toggleable banner and hardcoded Persian pills. Now renders a truthful 5-state System Health hero card (`ACTIVE`, `PAUSED`, `PERMISSION_MISSING`, `DISCONNECTED`, `BATTERY_RESTRICTED`), Android 13+ restricted-settings tip, 2x2 metrics, 1-tap per-app policy dropdowns, and diagnostics preview. |
| `NotificationFeedScreen.kt` | **Redesigned** | Previously displayed two separate 10-item tabs with no search or app filter. Now provides a unified segmented Activity view (`Cleaned` / `Important`) over 50+50 7-day records, real-time search bar, horizontal per-app `FilterChip` bar, contextual empty states, and a 1-tap `Add Rule` shortcut. |
| `RulesScreen.kt` | **New** | Previously users could not create deterministic rules or configure per-app policies. Now delivers full Create/Edit/Toggle/Delete keyword rules with validation, a searchable `<queries>`-powered App Picker with real icons, and a searchable Per-App Policies manager (`Smart AI`, `Always Keep`, `Always Clean`). |
| `AiBrainScreen.kt` | **Redesigned** | Merged AI Sensitivity + async Live Test Lab + Appearance/Theme/Dynamic Color/Language + Compact Summary permission flow + Privacy-Safe Service Diagnostics (`ApplicationExitInfo`, rebinds, last connected, 40 non-PII events) + Confirmation Dialogs for Clear/Reset + In-App Privacy & MIT License viewers. |

---

## 6. Build, Unit Test, Lint & Release Binary Verification Results

### Verification Environment
- **JDK:** OpenJDK 21 (`JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`, compiling to JVM 17 bytecode via `JavaVersion.VERSION_17` / `jvmTarget = "17"`)
- **Gradle / AGP / Kotlin:** Gradle `8.8` (wrapper included), Android Gradle Plugin `8.5.2`, Kotlin `2.0.21`
- **Android SDK:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, Android Build-Tools `35.0.0`

### 6.1 Unit Tests, Debug Lint & Debug APK Build

```text
$ ./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon --console=plain
...
> Task :app:compileDebugKotlin
> Task :app:compileDebugUnitTestKotlin
> Task :app:testDebugUnitTest
> Task :app:assembleDebug
> Task :app:lintReportDebug
Wrote HTML report to file:///home/antigravity/NotiGlass/app/build/reports/lint-results-debug.html
> Task :app:lintDebug

BUILD SUCCESSFUL in 1m 33s
54 actionable tasks: 23 executed, 31 up-to-date
```

- **Unit Test Results (`app/build/test-results/testDebugUnitTest/`): 14 passed, 0 skipped, 0 failed, 0 errors**
  - `com.notiglass.app.ai.OnDeviceNotiAiTest`: 3 passed, 0 failed (`0.270s`)
  - `com.notiglass.app.ai.RuleEvaluatorTest`: 4 passed, 0 failed (`0.010s`)
  - `com.notiglass.app.ai.TextNormalizerTest`: 4 passed, 0 failed (`0.019s`)
  - `com.notiglass.app.service.ListenerRecoveryTest`: 3 passed, 0 failed (`0.013s`)
- **Android Lint (`lintDebug` with `abortOnError = true`): 0 errors, 10 benign warnings**
  - Warnings only: 4x `[ApplySharedPref]` (intentional synchronous `.commit()` inside single-threaded `dbDispatcher` for state durability before IPC/exit), 5x `[GradleDependency]` advisory version notices, 1x `[SwitchIntDef]` defensive literal `14 -> "APP_FREEZER"`.

### 6.2 Release APK & Android App Bundle (R8 + Resource Shrinking + `lintVitalRelease`)

```text
$ ./gradlew assembleRelease bundleRelease --no-daemon --console=plain
...
> Task :app:compileReleaseKotlin
> Task :app:lintVitalAnalyzeRelease
> Task :app:minifyReleaseWithR8
> Task :app:lintVitalReportRelease
> Task :app:lintVitalRelease
> Task :app:buildReleasePreBundle
> Task :app:shrinkReleaseRes
> Task :app:packageReleaseBundle
> Task :app:optimizeReleaseResources
> Task :app:packageRelease
> Task :app:assembleRelease
> Task :app:shrinkBundleReleaseResources
> Task :app:bundleRelease

BUILD SUCCESSFUL in 2m 40s
59 actionable tasks: 58 executed, 1 up-to-date
```

- **`lintVitalRelease`:** `No issues found.`
- **Generated Binary Outputs & Exact Byte Sizes:**
  - `app/build/outputs/apk/debug/app-debug.apk`: **`16,938,682` bytes**
  - `app/build/outputs/apk/release/app-release-unsigned.apk`: **`1,513,657` bytes** (~91% size reduction via R8 + resource shrinking; unsigned because the private production upload keystore is held exclusively by the developer account holder)
  - `app/build/outputs/bundle/release/app-release.aab`: **`3,382,388` bytes**

### 6.3 Merged Release Manifest & 16 KB Page-Size Verification

- **Merged Release `AndroidManifest.xml` (`app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml`):**
  - `android:versionCode="200"`, `android:versionName="2.0.0"`, `minSdkVersion="26"`, `targetSdkVersion="36"`
  - Declared permissions ONLY:
    - `android.permission.POST_NOTIFICATIONS`
    - `android.permission.RECEIVE_BOOT_COMPLETED`
    - `com.notiglass.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (`signature`, injected by AndroidX Core)
  - **Zero** `INTERNET`, `QUERY_ALL_PACKAGES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `FOREGROUND_SERVICE*`, `WAKE_LOCK`, or `ACCESS_NETWORK_STATE`.
  - Security attributes verified: `android:usesCleartextTraffic="false"`, `android:networkSecurityConfig="@xml/network_security_config"`, `android:dataExtractionRules="@xml/backup_rules"`, `android:fullBackupContent="@xml/full_backup_rules"`, `android:extractNativeLibs="false"`, `android:enableOnBackInvokedCallback="true"`, `BootReceiver` (`exported="false"`), `ListenerHealthJobService` (`exported="false"`).
- **64-Bit & 16 KB Memory Page-Size Alignment:**
  - Release APK & AAB contain zero project JNI libraries; Jetpack Compose transitively packages `libandroidx.graphics.path.so` (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
  - `readelf -l` confirmed `Align 0x4000` (16 KB) on all `LOAD` segments in both `arm64-v8a` and `x86_64`.
  - `/opt/android-sdk/build-tools/35.0.0/zipalign -c -P 16 -v 4 app/build/outputs/apk/release/app-release-unsigned.apk` verified:
    - `1130496 lib/arm64-v8a/libandroidx.graphics.path.so (OK)` (`1130496 / 16384 = 69`)
    - `1179648 lib/x86_64/libandroidx.graphics.path.so (OK)` (`1179648 / 16384 = 72`)
    - `Verification succesful`
