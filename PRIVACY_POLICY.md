# Privacy Policy for NotiGlass

**Effective Date:** December 16, 2026  
**Application:** NotiGlass (`com.notiglass.app`)  
**Developer:** erfan-esteki / NotiGlass contributors  
**Support & Privacy Contact:** `[DEVELOPER ACTION REQUIRED: insert your public support email before hosting]`  
**Canonical Policy URL:** `[DEVELOPER ACTION REQUIRED: insert the HTTPS URL where you host this document]`

---

## 1. Summary

NotiGlass is an offline, on-device Android notification filtering utility. **NotiGlass does not collect, transmit, sell, or share any personal or sensitive user data.** The application does not declare the Android `INTERNET` permission and contains zero third-party analytics, advertising, telemetry, or crash-reporting SDKs.

---

## 2. Information Accessed On Your Device

When you explicitly grant consent in the app and enable **Notification Access** in Android system settings, NotiGlass uses the Android `NotificationListenerService` API exclusively on your device to inspect incoming notifications in real time. Specifically, it reads:

- Originating application package name and display label
- Notification channel ID and system notification category
- Notification title and message text
- Notification timestamp and status bar key

NotiGlass also queries launchable applications on your device locally via a minimal Android `<queries>` manifest declaration (`ACTION_MAIN` / `CATEGORY_LAUNCHER`) solely so you can select apps in the in-app Rules screen and see accurate application icons next to filtered notifications.

---

## 3. How Information Is Used (100% On-Device)

All notification processing occurs strictly inside your device's RAM and private app storage (`notiglass.db` and `notiglass_prefs.xml`):

- **Deterministic Rules & Per-App Policies:** Incoming notifications are matched locally against any keyword rules or per-app Keep/Clean policies you configured.
- **On-Device AI Classification:** An offline logistic/Naive-Bayes hybrid classifier scores notification patterns locally in under 1 millisecond.
- **Adaptive Learning:** When you tap *Important* or *Mark as Spam*, local token/pattern weights are updated on-device in `ai_weights` so future similar notifications are handled accurately.
- **No Cloud AI or Server Processing:** Zero notification text, metadata, or installed app lists ever leave your phone.

---

## 4. Data Storage, Retention, and Backup Exclusion

- **Bounded Local Storage:** To let you review cleaned spam and train the filter, NotiGlass temporarily caches up to **50** recently cleaned notifications and **50** recently kept notifications in its private SQLite database (`notiglass.db`).
- **Automatic Expiration:** Cached notification previews automatically expire and are deleted after **7 days**. Aggregated daily per-app counts (`daily_app_stats`, containing only counts per package without message text) are pruned after **30 days**.
- **Cloud Backup Exclusion:** Both Android 12+ (`dataExtractionRules` in `backup_rules.xml`) and Android 8–11 (`fullBackupContent` in `full_backup_rules.xml`) explicitly **exclude the SQLite database (`notiglass.db`)** from Google Drive Cloud Backup and Device-to-Device transfer. Only non-sensitive user preferences (`notiglass_prefs.xml`, such as theme, sensitivity threshold, and UI language) are eligible for Android backup.
- **Privacy-Safe Diagnostics:** NotiGlass stores up to 40 local service lifecycle diagnostic events (such as `LISTENER_CONNECTED`, `RECOVERY_REBIND`, and OS exit reason codes) to help diagnose Android background disconnection. Diagnostic logs **never** store notification titles, bodies, or third-party app contents.

---

## 5. Data Sharing and Third-Party SDKs

- **Zero Data Sharing:** NotiGlass never transmits or shares user data with the developer, advertisers, data brokers, or any third parties.
- **Zero Tracking SDKs:** The app uses only official Android Jetpack, Material 3, and Kotlin standard libraries. No ad networks, analytics SDKs, or remote logging tools are bundled.

---

## 6. Your Choices and Data Deletion Controls

Because NotiGlass creates no user accounts and stores all data locally on your device, you have immediate, full control over your data:

- **Clear Activity History:** Removes all cached notification previews and daily statistics inside *AI & Settings > Clear Activity History*.
- **Reset AI Memory:** Erases all locally learned feature weights inside *AI & Settings > Reset AI Memory*.
- **Delete Custom Rules:** Edit or delete any keyword rule or per-app policy in the *Rules* tab.
- **Pause or Revoke Access:** Toggle the master shield off in *Overview*, revoke Notification Access at any time in Android Settings, or uninstall the app to remove all local app data permanently.

---

## 7. Children's Privacy

NotiGlass is a general productivity utility not directed at children under 13 (or the applicable minimum age in your jurisdiction), and collects no personal information from any user.

---

## 8. Changes to This Policy

If a future version changes how data is processed locally or introduces any optional network feature, this Privacy Policy, the in-app disclosure, and Google Play's Data Safety section will be updated prior to release.

---

## 9. Contact

If you have questions about this Privacy Policy or NotiGlass security practices, please contact:  
`[DEVELOPER ACTION REQUIRED: insert contact email and/or GitHub Issues URL]`
