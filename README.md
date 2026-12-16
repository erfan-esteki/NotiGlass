<div align="center">

# NotiGlass

### Calm, 100% On-Device Android Notification Filter

**Filters promotional clutter locally, protects OTPs and important messages, learns from one-tap feedback, and runs strictly offline.**

[![CI](https://github.com/erfan-esteki/NotiGlass/actions/workflows/build-apk.yml/badge.svg)](https://github.com/erfan-esteki/NotiGlass/actions/workflows/build-apk.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![Target SDK](https://img.shields.io/badge/Target%20SDK-36%20(Android%2016)-3DDC84)
![License: MIT](https://img.shields.io/badge/License-MIT-0D9488)

</div>

---

## Overview

**NotiGlass** is a lightweight Kotlin + Jetpack Compose (Material 3 / Material You) Android utility that keeps your notification shade calm without blindly muting entire apps. Instead of blocking apps wholesale, NotiGlass combines user-defined rules with an offline bilingual (English + Persian) hybrid classifier directly on your phone to dismiss promotional noise while keeping security codes, bank alerts, delivery updates, and personal conversations intact.

---

## Key Capabilities

- **True On-Device Filtering (Zero Internet Permission)**:
  - Evaluates notifications in under 1 ms locally using a hybrid Logistic / Naive-Bayes model (`OnDeviceNotiAi`) with `tanh` log-odds bounding and error-driven feedback adaptation.
  - Bilingual English & Persian normalization (`TextNormalizer`) handles Arabic/Persian character variants, Persian/Arabic numerals, Persian percent signs (`٪`), ZWNJ, and distinguishes OTP codes from prices and calendar years.
- **Deterministic Rules & Per-App Policies (`RuleEvaluator`)**:
  - Create custom **Keep** or **Clean** keyword rules scoped to all apps or any chosen app via a searchable app picker.
  - Set per-app overrides (**Smart AI**, **Always Keep**, **Always Clean**) directly from the Overview or Rules screen; **Keep** policies always take precedence over **Clean** rules.
- **Resilient Listener Lifecycle & Truthful Health Diagnostics**:
  - Uses Android's native OS-bound `NotificationListenerService` without an abusive always-on Foreground Service.
  - Recovers cleanly across reboots, app updates, and binder drops using `BootReceiver`, `ListenerHealthJobService` (15-minute persisted `JobScheduler` health check + delayed rebind), `ListenerRecovery` component-toggle escalation with 15-minute cooldown, and OS `ApplicationExitInfo` diagnostics.
  - Truthful 5-state dashboard status: **Active**, **Filtering Paused**, **Notification Access Required**, **Listener Disconnected**, and **Background Activity Restricted**.
- **Material 3 / Material You Bilingual UI**:
  - Full Light and Dark themes plus Android 12+ dynamic wallpaper theming, edge-to-edge system bars, in-app English / فارسی switcher with automatic LTR/RTL layout direction, prominent in-app disclosure onboarding, real-time search & per-app filter chips, predictive back navigation, and TalkBack accessibility (`48dp` minimum touch targets, semantic roles/headings).

---

## Architecture

```
com.notiglass.app
├── MainActivity.kt                  # Edge-to-edge host, locale/RTL wrapper, Material 3 Scaffold, BackHandler
├── NotiGlassApp.kt                  # Repository initialization, notification channel & periodic health job
├── ai/
│   ├── TextNormalizer.kt            # Bilingual normalizer, FNV-1a 64-bit fingerprint, OTP/promo signal extractors
│   ├── RuleEvaluator.kt             # Safety-first deterministic policy & keyword rule matcher
│   └── OnDeviceNotiAi.kt            # Offline hybrid classifier, RAM weight cache, error-driven online learner
├── data/
│   ├── Models.kt                    # Health states, notification records, rules, policies, diagnostics, theme/locale
│   ├── NotiGlassDatabase.kt         # SQLite WAL v5 (50+50 bounded 7-day buffer, atomic feedback, rules/diagnostics)
│   └── NotiGlassRepository.kt       # Single-threaded DB/AI queue, StateFlows, telemetry persistence
├── service/
│   ├── ListenerRecovery.kt          # Pure recovery state machine, exact component parser, rebind/toggle recovery
│   ├── ListenerHealthJobService.kt  # Persisted 15-min JobService & delayed rebind scheduler
│   ├── NotiGlassListenerService.kt  # Non-blocking binder listener, orphan group-summary cleanup
│   ├── BootReceiver.kt              # BOOT_COMPLETED & MY_PACKAGE_REPLACED recovery trigger
│   └── SummaryNotificationManager.kt# Optional throttled, localized status notification
└── ui/
    ├── MainViewModel.kt             # Lifecycle-aware state coordinator & async AI sample testing
    ├── theme/Theme.kt               # Frosted Prism Material 3 light/dark + Dynamic Color schemes
    ├── components/                  # AppIconCache (<queries>-scoped) & accessible Material 3 UI primitives
    └── screens/                     # OnboardingDisclosure, Dashboard, NotificationFeed, Rules, AiBrain
```

---

## Build, Test & Verification

### Prerequisites
- Android Studio Ladybug / Meerkat or newer
- JDK 17 (or JDK 21 targeting JVM 17)
- Android SDK Platform 36 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`)

### Commands
```bash
# Run JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Run Android Lint checks
./gradlew lintDebug --no-daemon

# Build Debug APK
./gradlew assembleDebug --no-daemon

# Build Release APK & Google Play App Bundle (AAB) with R8 shrinking
./gradlew assembleRelease bundleRelease --no-daemon
```

> **Release Signing**: Configure `keystore.properties` at the repository root (git-ignored) or export `NOTIGLASS_KEYSTORE_FILE`, `NOTIGLASS_KEYSTORE_PASSWORD`, `NOTIGLASS_KEY_ALIAS`, and `NOTIGLASS_KEY_PASSWORD` before running `bundleRelease`. Never commit `.jks`, `.keystore`, or `keystore.properties`.

---

## Minimal Permissions & Rationale

NotiGlass declares only **2** manifest permissions and a minimal `<queries>` block:

| Declaration | Type | Purpose & Justification |
|---|---|---|
| `android.permission.POST_NOTIFICATIONS` | Runtime (Android 13+, optional) | Displays the optional, user-togglable compact status summary notification. Core filtering works even if declined. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Normal (install-time) | Schedules `ListenerHealthJobService` and requests `NotificationListenerService` rebind after device restart (`BOOT_COMPLETED`). |
| `<queries>` (`MAIN` + `LAUNCHER`) | Package Visibility | Lists user-launchable apps and icons in the in-app Rules picker without declaring `QUERY_ALL_PACKAGES`. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | System Binding Protection | Protects `NotiGlassListenerService` so only the Android OS `NotificationManagerService` can bind to it once the user explicitly grants Notification Access in system settings. |

NotiGlass **does not** request `INTERNET`, `QUERY_ALL_PACKAGES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, or `FOREGROUND_SERVICE*`.

---

## Privacy Summary

- **100% On-Device Processing**: Zero network permissions, zero telemetry, zero ads, and zero cloud transmission.
- **Bounded Auto-Expiring History**: At most 50 cleaned and 50 kept notification previews are cached locally for 7 days (`notiglass.db`), and daily aggregate counts expire after 30 days.
- **Excluded from Cloud Backup**: `backup_rules.xml` (`dataExtractionRules`) and `full_backup_rules.xml` (`fullBackupContent`) explicitly exclude `notiglass.db` from Google Drive Cloud Backup and Device-to-Device transfer.
- **Privacy-Safe Diagnostics**: Service lifecycle diagnostics record event codes (`LISTENER_CONNECTED`, `RECOVERY_REBIND`, OS exit codes) without ever logging notification titles, bodies, or third-party app contents.
- Full text available in [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md).

---

## Documentation & Release Artifacts

- [`DEBUG_REPORT.md`](DEBUG_REPORT.md) — Root-cause analysis of silent inactivity, full line-by-line audit table, patch summary, UI/UX redesign rationale, and build/test/lint results.
- [`PLAY_STORE_CHECKLIST.md`](PLAY_STORE_CHECKLIST.md) — Google Play policy compliance pack, Data Safety answers, Notification Access declarations, store copy, and release steps.
- [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) — Ready-to-host privacy policy matching code behavior.

---

## License

NotiGlass is licensed under the **MIT License**. See [`LICENSE`](LICENSE) for the full license text (`Copyright (c) 2026 erfan-esteki and NotiGlass contributors`).
