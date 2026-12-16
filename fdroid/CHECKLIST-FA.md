# چک‌لیست ثبت NotiGlass در F-Droid

## بررسی شرایط (انجام شد)
- [x] متن‌باز با لایسنس MIT (فایل LICENSE در ریشه ریپو)
- [x] بدون وابستگی اختصاصی: فقط AndroidX و Kotlin/kotlinx (Apache-2.0)؛ بدون Google Play Services، Firebase، تبلیغ یا ردیاب
- [x] بدون مجوز INTERNET و بدون سرویس شبکه‌ای غیرآزاد
- [x] بیلد از سورس با Gradle wrapper داخل ریپو (Gradle 8.8، AGP 8.5.2، Kotlin 2.0.21)، بدون باینری آماده
- [x] متادیتای fastlane انگلیسی و فارسی (عنوان، توضیح کوتاه/بلند، آیکون، گرافیک، changelog نسخه 200)
- [x] فایل متادیتای fdroiddata آماده: fdroid/com.notiglass.app.yml
- [x] متن درخواست RFP آماده: fdroid/RFP.md

## قبل از ارسال (دستی)
- [ ] اسکرین‌شات واقعی از گوشی بگیر و در fastlane/metadata/android/en-US/images/phoneScreenshots/ بگذار (1.png، 2.png و...)؛ برای فارسی هم در fa-IR
- [ ] مطمئن شو تگ v2.0.0 روی گیت‌هاب هست و versionCode=200 / versionName=2.0.0 با آن یکی است
- [ ] این فایل‌های جدید (fastlane/ و fdroid/) را در ریپو کامیت و پوش کن

## ارسال (انجام نشده، طبق دستور)
1. در https://gitlab.com/fdroid/rfp یک Issue با قالب App inclusion بساز و متن fdroid/RFP.md را در فیلدهایش بگذار.
2. یا مستقیم در fdroiddata مرج ریکوئست بده: فایل fdroid/com.notiglass.app.yml را به metadata/com.notiglass.app.yml کپی کن.

## نکته‌ها
- compileSdk/targetSdk=36 است؛ اگر سرور بیلد F-Droid هنوز SDK 36 نداشته باشد، ممکن است بیلد تا آماده شدنش عقب بیفتد یا لازم شود موقتاً compileSdk پایین‌تر بیاید.
- امضای F-Droid با کلید خودش است؛ نصب نسخه F-Droid روی نسخه گیت‌هاب ممکن نیست و باید اول نسخه قبلی حذف شود.
- برای آپدیت خودکار، هر ریلیز جدید را با تگ vX.Y.Z و versionCode بالاتر منتشر کن.
