# RFP: NotiGlass

<!-- Submit at https://gitlab.com/fdroid/rfp/-/issues/new using the "App inclusion" template.
     Fill the template fields; the text below maps onto them. -->

## App name
NotiGlass

## Source code URL
https://github.com/erfan-esteki/NotiGlass

## License
MIT (LICENSE file in repo root; GitHub detects it as MIT)

## Description
NotiGlass is a smart on-device Android notification filter. It combines user-defined
Keep/Clean rules with an offline bilingual (English + Persian) classifier to dismiss
promotional notifications while protecting OTP codes, bank alerts and personal messages.

- 100% on-device: no INTERNET permission, no analytics, no ads, no tracking
- Kotlin + Jetpack Compose (Material 3), minSdk 26, targetSdk 36
- Bilingual EN/FA UI with full RTL support
- Reliable NotificationListenerService with self-recovery (boot/update/rebind) and a
  truthful status dashboard
- Only two manifest permissions: POST_NOTIFICATIONS and RECEIVE_BOOT_COMPLETED
  (notification access itself is granted by the user in system settings)

## Why it fits F-Droid inclusion policy
- Fully free/open source (MIT), all dependencies are free software:
  AndroidX (Apache-2.0), Kotlin/kotlinx-coroutines (Apache-2.0), JUnit (test only).
  No Google Play Services, Firebase, proprietary SDKs, trackers or non-free assets.
- Builds from source with the included Gradle wrapper (Gradle 8.8, AGP 8.5.2,
  Kotlin 2.0.21); no prebuilt binaries in the repo.
- No network access at runtime; no non-free network services.
- Fastlane metadata (en-US + fa-IR: title, short/full description, icon,
  feature graphic, changelogs for versionCodes 200 and 201) is included in the repo at
  fastlane/metadata/android/.
- Release v2.0.1 is tagged in the repo; versionName 2.0.1 / versionCode 201.
  It fixes a startup crash in v2.0.0 (adaptive icon loaded with painterResource
  on the onboarding screen), so v2.0.1 is the version to build and ship.
  Future releases will keep the same tagging scheme for UpdateCheckMode: Tags.

## Prepared metadata file
A ready fdroiddata metadata file is included in the repo at
fdroid/com.notiglass.app.yml and can be copied to metadata/com.notiglass.app.yml
in a merge request to fdroiddata.

## Notes for reviewers
- The app needs the user to grant Notification Access in Android settings; it shows
  a prominent in-app disclosure before directing the user there.
- Screenshots: to be added from a real device under
  fastlane/metadata/android/en-US/images/phoneScreenshots/ before/at submission.
