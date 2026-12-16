# چک‌لیست ثبت NotiGlass در F-Droid

## بررسی شرایط (انجام شد)
- [x] متن‌باز با لایسنس MIT (فایل LICENSE در ریشه ریپو)
- [x] بدون وابستگی اختصاصی: فقط AndroidX و Kotlin/kotlinx (Apache-2.0)؛ بدون Google Play Services، Firebase، تبلیغ یا ردیاب
- [x] بدون مجوز INTERNET و بدون سرویس شبکه‌ای غیرآزاد
- [x] بیلد از سورس با Gradle wrapper داخل ریپو (Gradle 8.8، AGP 8.5.2، Kotlin 2.0.21)، بدون باینری آماده
- [x] متادیتای fastlane انگلیسی و فارسی (عنوان، توضیح کوتاه/بلند، آیکون، گرافیک، changelog نسخه‌های 200 و 201)
- [x] فایل متادیتای fdroiddata آماده: fdroid/com.notiglass.app.yml
- [x] متن درخواست RFP آماده: fdroid/RFP.md

## قبل از ارسال (دستی)
- [x] اسکرین‌شات واقعی از گوشی در fastlane/metadata/android/en-US/images/phoneScreenshots/ قرار گرفت (1.jpg تا 5.jpg، Overview اول)
- [ ] مطمئن شو تگ v2.0.1 روی گیت‌هاب هست و versionCode=201 / versionName=2.0.1 با آن یکی است؛ نسخه 2.0.0 هنگام باز شدن کرش می‌کرد و نباید ارسال شود
- [ ] این فایل‌های جدید (fastlane/ و fdroid/) را در ریپو کامیت و پوش کن

## ارسال (انجام نشده، طبق دستور)
1. در https://gitlab.com/fdroid/rfp یک Issue با قالب App inclusion بساز و متن fdroid/RFP.md را در فیلدهایش بگذار.
2. یا مستقیم در fdroiddata مرج ریکوئست بده: فایل fdroid/com.notiglass.app.yml را به metadata/com.notiglass.app.yml کپی کن.

## نکته‌ها
- compileSdk/targetSdk=36 است؛ اگر سرور بیلد F-Droid هنوز SDK 36 نداشته باشد، ممکن است بیلد تا آماده شدنش عقب بیفتد یا لازم شود موقتاً compileSdk پایین‌تر بیاید.
- امضای F-Droid با کلید خودش است؛ نصب نسخه F-Droid روی نسخه گیت‌هاب ممکن نیست و باید اول نسخه قبلی حذف شود.
- برای آپدیت خودکار، هر ریلیز جدید را با تگ vX.Y.Z و versionCode بالاتر منتشر کن.
