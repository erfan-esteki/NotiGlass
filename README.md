<div align="center">

# 🔮 NotiGlass

### فیلتر هوشمند نوتیفیکیشن اندروید با هوش مصنوعی آفلاین

**نوتیفیکیشن‌های تبلیغاتی و اضافی را پاک می‌کند؛ مهم‌ها را نگه می‌دارد؛ از بازخورد شما یاد می‌گیرد.**

[![Build](https://github.com/erfan-esteki/NotiGlass/actions/workflows/build-apk.yml/badge.svg)](https://github.com/erfan-esteki/NotiGlass/actions/workflows/build-apk.yml)
[![Release](https://img.shields.io/github/v/release/erfan-esteki/NotiGlass?color=7c3aed)](https://github.com/erfan-esteki/NotiGlass/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-3DDC84?logo=android&logoColor=white)](https://www.android.com)

[**⬇️ دانلود آخرین نسخه**](https://github.com/erfan-esteki/NotiGlass/releases/latest) · [گزارش مشکل](https://github.com/erfan-esteki/NotiGlass/issues)

</div>

---

# NotiGlass — فیلتر هوشمند نوتیفیکیشن اندروید با AI داخلی

**NotiGlass** یک اپلیکیشن سبک اندرویدی (Kotlin + Jetpack Compose) با طراحی **دارک نئون و شیشه‌ای سبک اپل (Glassmorphism / Sileo)** است که در پس‌زمینه فعال می‌ماند، نوتیفیکیشن‌های تبلیغاتی و اضافی را بدون مسدود کردن کل اپلیکیشن پاک می‌کند، یک گزارش کامپکت بالا سر گوشی نگه می‌دارد و با بازخورد شما روزبه‌روز دقیق‌تر می‌شود.

## ویژگی‌های کلیدی
- **اجرای پایدار در پس‌زمینه**: استفاده از `NotificationListenerService` به همراه Foreground Service واقعی (`specialUse`)، `BootReceiver` و راهنمای حذف محدودیت باتری.
- **بافر چرخشی فوق‌سبک (۱۰+۱۰)**: در حافظه هر بخش (پاک‌شده و مهم‌ها) حداکثر ۱۰ نوتیفیکیشن اخیر نگهداری می‌شود و قدیمی‌ترها به صورت خودکار از پایین حذف می‌شوند، در حالی که حافظه یادگیری AI و آمار روزانه کاملاً حفظ می‌ماند.
- **حذف تکرار سه‌لایه**: جلوگیری از ثبت تکراری آپدیت‌های پشت سر هم یک نوتیفیکیشن در RAM و SQLite با اثرانگشت ۶۴بیتی محتوا.
- **تفکیک هوشمند داخل یک اپلیکیشن**: هرگز کل یک اپ را مسدود نمی‌کند؛ ویژگی‌ها را در سطح «متن + عبارات دوکلمه‌ای + کانال نوتیفیکیشن + ترکیب (اپ و کلمه)» تحلیل می‌کند.
- **هوش مصنوعی کاملاً آفلاین و بدون اشباع**: مدل ترکیبی Logistic / Naive-Bayes با یادگیری مبتنی بر خطا، سقف نرم `tanh` و کش حافظه RAM در SQLite با حالت WAL (`notiglass.db`).
- **گزارش کامپکت بالا سر گوشی**: یک تک‌نوتیفیکیشن بی‌صدا و سبک نشان می‌دهد چند نوتیفیکیشن از چند اپ پاک شده و با لمس آن مستقیماً لیست پاک‌شده‌ها باز می‌شود.
- **آموزش یک‌لمسی به AI**:
  - در تب **پاک‌شده**: اگر اشتباهاً نوتیف مهمی پاک شد، با لمس «اشتباه بود — مهمه» فوراً یاد می‌گیرد.
  - در تب **مهم‌ها**: روی نوتیفیکیشن‌های نگه‌داشته‌شده می‌توانید بزنید «اوکی بود» یا «آشغاله (پاک کن)».
- **آزمایشگاه زنده AI**: داخل تب هوش مصنوعی می‌توانید دو نوتیفیکیشن متفاوت از یک اپ را تست کنید و تصمیم لحظه‌ای مدل را ببینید.

## راهنمای ساخت و نصب روی گوشی
1. پروژه را در **Android Studio** (نسخه Ladybug / Jellyfish یا جدیدتر با JDK 17) باز کنید.
2. صبر کنید Gradle Sync کامل شود.
3. گوشی اندرویدی خود را با USB (با فعال بودن USB Debugging) وصل کنید و دکمه **Run (▶)** را بزنید؛ یا از منوی `Build > Build Bundle(s) / APK(s) > Build APK(s)` فایل APK بسازید و روی گوشی نصب کنید.
4. پس از اولین اجرا:
   - دکمه **باز کردن تنظیمات** را بزنید و تیک **NotiGlass** را فعال کنید.
   - برای پایداری ۲۴ ساعته در پس‌زمینه، گزینه **پایداری ۲۴ ساعته** (معافیت باتری) را تایید کنید.

