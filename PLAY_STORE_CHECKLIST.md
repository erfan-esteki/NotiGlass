# NotiGlass — Google Play Release Readiness Pack

**Package ID:** `com.notiglass.app`  
**Target / Compile / Min SDK:** `targetSdk = 36` (Android 16) / `compileSdk = 36` / `minSdk = 26` (Android 8.0)  
**Version:** `2.0.0` (`versionCode = 200`)  
**Policy Baseline Date:** December 16, 2026  

---

## 1. Official Policy & Technical Baseline (Cited Sources)

1. **Google Play Target API Level Requirement** (`https://developer.android.com/google/play/requirements/target-sdk`, updated Dec 4, 2026):
   - Starting **August 31, 2026**, all new apps and app updates must target **Android 16 (API level 36)** or higher.
   - **NotiGlass Status:** Upgraded from `targetSdk = 35` to `targetSdk = 36` (`compileSdk = 36`).
2. **16 KB Memory Page Sizes** (`https://developer.android.com/guide/practices/page-sizes`, updated Dec 9, 2026):
   - Apps targeting API 35+ must support **16 KB memory page sizes** on 64-bit devices (Play Console blocks non-compliant updates starting Feb 1, 2027).
   - **NotiGlass Status:** Zero custom C/C++ JNI code; the sole transitive native library bundled by Jetpack Compose (`lib/*/libandroidx.graphics.path.so`) was verified with `readelf -l` (`Align 0x4000` / 16 KB LOAD segments) and `/opt/android-sdk/build-tools/35.0.0/zipalign -c -P 16 -v 4 app-release-unsigned.apk` (`Verification succesful`, exact `16,384`-byte zip offsets). Built with AGP `8.5.2` (>= `8.5.1`).
3. **User Data & Prominent Disclosure and Consent** (`https://support.google.com/googleplay/android-developer/answer/10144311` and `https://support.google.com/googleplay/android-developer/answer/11150561`):
   - Apps accessing sensitive user data outside reasonable expectation or in the background must show an in-app Prominent Disclosure explaining what data is accessed and how it is used/shared, obtain explicit affirmative user consent, provide a decline option, and link a Privacy Policy.
4. **Data Safety Section** (`https://support.google.com/googleplay/android-developer/answer/10787469`):
   - "Collection" means transmitting data off the user's device; "Sharing" means transferring collected data to a third party. Every app (even offline apps collecting zero data) must complete the Data Safety form and supply a hosted Privacy Policy URL.
5. **App Account Deletion Requirement** (`https://support.google.com/googleplay/android-developer/answer/13327111`):
   - Only apps allowing in-app account creation require in-app + web account deletion URLs; apps without accounts must explicitly declare that account creation is not offered.
6. **Broad Package Visibility (`QUERY_ALL_PACKAGES`)** (`https://support.google.com/googleplay/android-developer/answer/10158779` & `https://developer.android.com/training/package-visibility/declaring`, updated Dec 4, 2026):
   - Broad inventory access is rejected when `<queries>` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`) satisfies the feature.
7. **Foreground Services (`FOREGROUND_SERVICE_SPECIAL_USE`) & Battery Exemptions** (`https://support.google.com/googleplay/android-developer/answer/16559646`, `https://support.google.com/googleplay/android-developer/answer/13392821`, `https://developer.android.com/about/versions/14/changes/fgs-types-required` updated Sep 21, 2026):
   - Always-on `specialUse` FGS and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` trigger strict Play Console rejection unless narrowly exempted. NotiGlass uses OS-bound `NotificationListenerService` + `JobScheduler` instead.
8. **Play Protect & Permitted `BIND_NOTIFICATION_LISTENER_SERVICE` Uses** (`https://developers.google.com/android/play-protect/warning-dev-guidance`):
   - Explicitly lists *"Apps that aggregate notifications to help users focus"* as an allowed use case for `BIND_NOTIFICATION_LISTENER_SERVICE`.
9. **Content Ratings (IARC) & Target Audience** (`https://support.google.com/googleplay/android-developer/answer/9859655`, `https://support.google.com/googleplay/android-developer/answer/9867159`):
   - All apps must complete the IARC content rating questionnaire and Target Audience selection.

---

## 2. Minimal Permissions Audit & Written Justifications

### Permissions Removed for Play Compliance
- `android.permission.QUERY_ALL_PACKAGES` — **REMOVED**. Replaced with `<queries><intent><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent></queries>` plus `BundleCompat` `android.appInfo` fallback in `NotiGlassListenerService`.
- `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — **REMOVED**. Replaced with passive `isBackgroundRestricted()` detection and truthful guidance linking to `ACTION_APPLICATION_DETAILS_SETTINGS`.
- `android.permission.FOREGROUND_SERVICE` & `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` — **REMOVED**. `NotificationListenerService` is already bound persistently by Android `NotificationManagerService`.

### Remaining Manifest Permissions & Justifications

| Permission / Capability | Protection Level | Written Policy Justification |
|---|---|---|
| `android.permission.POST_NOTIFICATIONS` | Runtime (API 33+, optional) | Strictly optional; used only when the user enables the quiet "Compact Status Notification" card summarizing today's cleaned notifications and connection state. Core filtering still works if denied. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Normal (Install-time) | Allows `BootReceiver` and persisted `ListenerHealthJobService` to restore listener binding after device restart (`ACTION_BOOT_COMPLETED`) or app update (`ACTION_MY_PACKAGE_REPLACED`) so filtering does not silently stay dead after reboot. |
| `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` (on `<service>`) | System-enforced service binding permission | Standard Android framework binding guard on `NotiGlassListenerService` so ONLY Android's system `NotificationManagerService` can bind after explicit user approval in Notification Access settings. |
| `<queries>` (`MAIN` + `LAUNCHER`) | Manifest visibility filter | Least-privilege visibility to list user-launchable applications and icons in the per-app Rules picker and Activity feed. |
| `android.permission.INTERNET` | **NOT DECLARED** | Zero network capability by design. |

---

## 3. Notification Listener Access Declaration & Reviewer Notes

> **Note:** Google Play Console surfaces permission declaration forms when a manifest declares restricted permissions (such as `QUERY_ALL_PACKAGES`, `FOREGROUND_SERVICE_*`, `SMS`, `AccessibilityService`, etc.). Because `NotiGlass` uses `NotificationListenerService` (which requires explicit user activation in Android System Settings and accesses third-party notification content in the background), Play review still evaluates **User Data Prominent Disclosure**, **App Purpose**, and **Play Protect / Malicious Behavior** rules. Paste the following into **Play Console > App content > App access / Reviewer instructions** (and any Sensitive API / Notification Access declaration prompt if shown in your Play Console workflow):

### Copy-Paste Declaration / Reviewer Instructions
> **Core Purpose & NotificationListenerService Usage:**
> NotiGlass is a 100% offline notification-filtering utility designed to help users focus by separating promotional clutter from important alerts (OTPs, banking alerts, delivery updates, and direct messages).
>
> **Data Accessed & Processing Scope:**
> Only after the user explicitly reviews the in-app **Notification Access Disclosure** (which appears on first launch and again via modal whenever enabling access) and taps **"I Agree & Enable Notification Access"**, the user is directed to Android's system Notification Access screen to bind `NotiGlassListenerService`. Incoming notifications (package name, channel ID, category, title, and message body) are evaluated strictly on-device in RAM against user-configured rules and an offline hybrid classifier.
>
> **No Off-Device Collection or Sharing:**
> NotiGlass does NOT declare the `INTERNET` permission, includes zero third-party analytics or ad SDKs, and never transmits notification content, installed app inventories, or diagnostics off the device. Up to 50 recent cleaned and 50 kept notifications are cached locally in app-private storage (auto-deleted after 7 days and explicitly excluded from Android Cloud Backup and Device Transfer).
>
> **Testing Steps for Reviewers:**
> 1. Launch NotiGlass: observe the Prominent In-App Disclosure screen with **I Agree & Enable Notification Access**, **Not Now**, and **Read Privacy Policy**.
> 2. Tap **I Agree & Enable Notification Access**, enable NotiGlass in system settings, and return.
> 3. Open **AI & Settings > Live On-Device Test Lab** or post any test notification from another app to see instant classification and rule evaluation.

---

## 4. Prominent In-App Disclosure Verification Checklist

- [x] Displayed inside the app itself during normal first-run flow (`OnboardingDisclosureScreen.kt`) AND via `ProminentDisclosureModal` before redirecting to Android Notification Access settings (`MainActivity.kt`).
- [x] Clearly names the data accessed (`NotificationListenerService`, package name, channel, category, title, message text).
- [x] Explains how data is used (local rules + on-device AI scoring, 50+50 7-day cache excluded from backup, zero off-device transmission).
- [x] Requires an affirmative tap (**"I Agree & Enable Notification Access"** / **"I Agree & Continue"**); backing out or tapping **"Not Now"** does NOT grant consent and keeps `hasAcceptedDisclosure = false`.
- [x] Includes an in-app **Read Privacy Policy** action opening `PrivacyPolicyModalDialog`.

---

## 5. Google Play Console — Data Safety Form Answers (Field-by-Field)

> Select **App content > Data safety > Start / Manage** in Google Play Console and enter these exact answers:

1. **Overview / Privacy Policy check:** Confirm Privacy Policy URL is already added under *App content > Privacy policy*.
2. **Does your app collect or share any of the required user data types?**
   - Answer: **`No`**
   - *Basis per Google Play policy (`answer/10787469`):* "Collect" means transmitting data off a user's device; "Share" means transferring collected data to a third party. NotiGlass has no `INTERNET` permission, zero third-party SDKs, and processes all notifications exclusively on-device.
3. **Is all of the user data collected by your app encrypted in transit?**
   - *(Skipped automatically when "Does your app collect or share..." = **No**).*
4. **Account deletion / Data deletion section:**
   - **Does your app allow users to create an account?** -> **`No`** (`My app does not allow users to create an account`).
   - *Note:* NotiGlass has no login, sign-up, or cloud profile; users can clear local history and AI weights in-app at any time.
5. **Security practices (optional badges shown only if applicable):**
   - Independent security review (MASA): **`No`** (unless developer undergoes formal MASA audit).

---

## 6. Technical, Security & Store Policy Compliance Matrix

| Requirement | Implementation Verified |
|---|---|
| Target / Compile / Min SDK | `targetSdk = 36`, `compileSdk = 36`, `minSdk = 26` (`app/build.gradle.kts`) |
| 64-bit & 16 KB page sizes | Zero custom JNI; sole transitive Compose lib (`libandroidx.graphics.path.so`) verified 16 KB ELF (`Align 0x4000`) & `zipalign -c -P 16` (`Verification succesful`), AGP `8.5.2` |
| Package format | AAB supported via `./gradlew bundleRelease` (`app-release.aab`) |
| R8 code shrinking & resource shrinking | `isMinifyEnabled = true`, `isShrinkResources = true` in `release` buildType + surgical `proguard-rules.pro` |
| Exported components | `MainActivity` (`exported="true"` with `MAIN`/`LAUNCHER`); `NotiGlassListenerService` (`exported="true"` guarded by `BIND_NOTIFICATION_LISTENER_SERVICE`); `ListenerHealthJobService` (`exported="false"`, `BIND_JOB_SERVICE`); `BootReceiver` (`exported="false"`) |
| Intent-filter & PendingIntent security | All `PendingIntent` instances use `FLAG_IMMUTABLE`; no implicit service starts; no dynamic receivers |
| Cleartext / Network security | `android:usesCleartextTraffic="false"` + `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`) + zero `INTERNET` permission |
| Backup & data extraction rules | `backup_rules.xml` (`dataExtractionRules`) and `full_backup_rules.xml` (`fullBackupContent`) exclude `database` (`notiglass.db`) from cloud backup & device transfer |
| Ads / In-App Purchases | None (`No ads`, `No IAP / billing library`). Declare **No, my app does not contain ads** in Play Console. |
| Content Rating (IARC) | Utility / Productivity app; zero violence, sexual content, profanity, gambling, user-generated sharing, or location sharing -> expected **Everyone / PEGI 3 / USK 0**. |
| Target Audience | Select **`13–15`, `16–17`, `18 and over`** (NOT primarily designed for children under 13, avoiding Google Play Families SDK/policy scope). |

---

## 7. Google Play Store Listing Copy (Ready to Paste)

### English (Default — `en-US`)
- **App Title (28 / 30 chars):** `NotiGlass: Notification Filter`
- **Short Description (78 / 80 chars):** `Calm your notifications with 100% offline AI filtering and custom smart rules.`
- **Full Description:**
```
Tired of promotional flash-sale alerts burying important one-time passcodes, bank alerts, delivery updates, and real messages?

NotiGlass quietly filters your notification shade right on your device — without blocking entire apps and without ever sending a single byte to the cloud.

KEY FEATURES
• Smart Per-Notification Filtering: Separates marketing clutter from critical alerts within the exact same app. Keep OTPs, delivery tracking, and security notices while automatically dismissing spam.
• 100% Offline & Private: Zero internet permission, zero analytics, zero ads, and zero cloud AI. All rules and machine-learning scoring run locally on your phone.
• Custom Rules & Per-App Policies: Create keyword rules (Always Keep / Always Clean) for all apps or specific apps, or override any app to Smart AI, Always Keep, or Always Clean.
• Instant One-Tap Training: Mark any notification as Important or Spam to adapt the on-device classifier to your preferences immediately.
• Resilient & Transparent Health Monitor: Clearly shows listener connection status, detects OS battery restrictions, recovers automatically across reboots and updates, and logs only privacy-safe connection events (never message contents).
• Material 3 & Bilingual Support: Crafted with adaptive Material You colors, Light & Dark themes, and full English & Persian (RTL) support.

PRIVACY PROMISE
NotiGlass requires Android Notification Access solely to read and filter incoming notifications locally on your device. Recent filtered items stay in private on-device storage for 7 days for your review, are excluded from cloud backups, and can be cleared anytime in one tap.
```

### Persian (`fa` — Optional Localized Listing)
- **App Title (29 / 30 chars):** `NotiGlass: فیلتر نوتیفیکیشن`
- **Short Description (79 / 80 chars):** `پاک‌سازی هوشمند تبلیغات نوتیفیکیشن با هوش مصنوعی ۱۰۰٪ آفلاین و قوانین شخصی`
- **Full Description:**
```
از اینکه پیام‌های تبلیغاتی و جشنواره‌های فروش باعث گم شدن کدهای تایید، پیامک‌های بانکی و پیام‌های مهم می‌شوند خسته شده‌اید؟

NotiGlass نوار اعلان‌های گوشی شما را به‌صورت ۱۰۰٪ آفلاین روی دستگاه مرتب می‌کند — بدون مسدود کردن کامل اپلیکیشن‌ها و بدون ارسال حتی یک بایت داده به اینترنت.

ویژگی‌های اصلی
• تفکیک هوشمند داخل هر اپ: به جای بستن کامل یک برنامه، کد تایید و وضعیت سفارش را نگه می‌دارد و تبلیغات را پاک می‌کند.
• ۱۰۰٪ آفلاین و خصوصی: بدون دسترسی اینترنت، بدون تبلیغ، بدون ابزار ردیابی و بدون سرور ابری.
• قوانین شخصی و سیاست اپ‌ها: ساخت قانون کلمه‌ای (همیشه نگه دار / همیشه پاک کن) یا تعیین سیاست مستقل برای هر اپلیکیشن.
• یادگیری آنی با یک لمس: با علامت زدن موارد مهم یا تبلیغاتی، هوش مصنوعی داخلی فوراً با سلیقه شما تطبیق پیدا می‌کند.
• پایش شفاف سلامت سرویس: نمایش دقیق وضعیت اتصال سرویس، هشدار محدودیت باتری و بازیابی خودکار پس از ری‌استارت یا آپدیت گوشی.
• طراحی Material 3 / Material You: پشتیبانی کامل از حالت روشن و تیره، رنگ پویا و زبان‌های فارسی و انگلیسی.
```

---

## 8. Store Graphics & Pre-Launch Test Plan

### Store Graphic Assets Checklist
- [x] **App Icon (`512x512` PNG, 32-bit, full-bleed, <= 1024 KB):** Included at project root as `playstore-icon-512x512.png` (57,775 bytes).
- [ ] **Feature Graphic (`1024x500` JPEG or 24-bit PNG):** Manual design step — showcase the Prism Filter Bell emblem on Sapphire background with Dark/Light Overview & Activity cards.
- [ ] **Phone Screenshots (2 to 8 PNG/JPEG, 16:9 or 9:16, >= 320px):** Capture screenshots on a physical/emulator device covering:
  1. Prominent Disclosure Onboarding screen
  2. Overview Dashboard (Active state + metrics)
  3. Activity Feed (Cleaned vs Important + Search)
  4. Rules & App Policies editor
  5. AI Lab & Service Diagnostics
- [ ] **Tablet / Large-Screen Screenshots (7-inch & 10-inch):** Recommended for Play Store quality compliance on API 36 large-screen devices.

### Pre-Launch Test Plan (Before Production Rollout)
1. **Unit Tests & Lint:** `./gradlew testDebugUnitTest lintDebug` (automated in CI and verified locally).
2. **Release AAB + R8 Smoke Test:** Install release APK generated from `bundletool build-apks` on physical Android 13, 14, 15, and 16 devices.
3. **16 KB Page Size Emulator Check:** Verify on Android 15/16 16 KB system image (`adb shell getconf PAGE_SIZE` == `16384`).
4. **Lifecycle & Resilience Torture Tests:**
   - Reboot phone (`adb reboot`) -> verify `BootReceiver` + `ListenerHealthJobService` restore `ACTIVE` status automatically within seconds.
   - Simulate process kill -> verify `ListenerRecovery` rebinds automatically on next periodic job or resume.
   - Toggle Notification Access OFF in System Settings -> verify Dashboard immediately displays `Notification Access Required` (never falsely `ACTIVE`).
   - Enable Background Restricted battery mode -> verify Dashboard immediately flags `Background Activity Restricted` with direct shortcut to App Battery Settings.
   - Enter Android Doze (`adb shell dumpsys deviceidle force-idle`) -> wake and post notification -> verify instant classification.
   - Verify offline integrity: confirm device network monitor shows **0 bytes** outbound traffic and `adb backup` / cloud backup excludes `notiglass.db`.

---

## 9. Explicit Manual Steps Required from Developer Account Holder

1. **Host `PRIVACY_POLICY.md` at a Public HTTPS URL:**
   - Replace the two `[DEVELOPER ACTION REQUIRED]` placeholders (support email and canonical URL) in `PRIVACY_POLICY.md`.
   - Host it publicly (e.g., GitHub Pages at `https://erfan-esteki.github.io/NotiGlass/privacy-policy` or a custom domain).
2. **Generate & Secure Your Upload Keystore (Play App Signing):**
   - Run locally (NEVER commit to Git):
     ```bash
     keytool -genkey -v -keystore notiglass-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias notiglass
     ```
   - Create `keystore.properties` (git-ignored) or set `NOTIGLASS_KEYSTORE_PASSWORD` & `NOTIGLASS_KEY_PASSWORD`, then run `./gradlew bundleRelease`.
   - Opt in to **Google Play App Signing** when creating the app in Play Console.
3. **Complete Play Console App Content & Store Listing Forms:**
   - **Privacy Policy:** Enter the hosted HTTPS URL.
   - **Data Safety:** Enter exact answers from Section 5 (`No` collection, `No` sharing, `No` account creation).
   - **Ads:** Select `No, my app does not contain ads`.
   - **App Access:** Select `All functionality is available without special access` and paste Reviewer Notes from Section 3.
   - **Content Rating (IARC):** Complete Utility questionnaire (expected Everyone / PEGI 3).
   - **Target Audience:** Select `13-15`, `16-17`, `18 and over`.
   - **Store Listing:** Paste copy from Section 7 + upload `playstore-icon-512x512.png`, Feature Graphic (`1024x500`), and Screenshots.
4. **Closed Testing (New Personal Accounts) & Production Submission:**
   - If using a personal developer account created after Nov 2023, complete Play Console's 12+ testers / 14-day closed testing requirement before requesting production access.

---

## 10. Residual Policy & Review Risks (Honest Assessment)

No engineering audit can ethically guarantee automated or human Play Store approval. Remaining residual risks to plan for:
- **Human Review of `NotificationListenerService`:** Even with Prominent Disclosure, zero network permission, and zero restricted permissions, human reviewers occasionally issue an initial *"Inadequate Prominent Disclosure"* or *"Personal and Sensitive Information"* request if the screencast/reviewer notes aren't clear or if the app's Play listing lacks explicit clarity on notification reading. The onboarding flow and Section 3 reviewer notes directly minimize this risk.
- **OEM Battery Aggression (Outside Play Policy Control):** HyperOS/MIUI, OneUI Sleeping Apps, ColorOS, and EMUI may still put user-installed utilities into aggressive vendor standby unless the user manually selects *Unrestricted* in App Info. Because `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` violates Google Play policy for this category, NotiGlass truthfully detects OS background restriction and guides the user transparently without policy-violating prompts.
- **Android 15/16 Restricted Settings & Enhanced Notifications:** Side-loaded debug/APK builds trigger Android 13+ Restricted Settings (fixed in Play Store distribution, and documented via in-app help for sideloaded builds). Android 15+ "Sensitive notifications" (`RECEIVE_SENSITIVE_NOTIFICATIONS` / OTP redaction for untrusted listeners) may limit raw 2FA OTP visibility for non-Play/non-companion listeners on Android 15+, which is intentional OS privacy protection.
