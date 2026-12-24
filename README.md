# کیان‌کوییز

اپلیکیشن اندروید آفلاین و فارسی‌محور برای مدیریت بانک سوال، مطالعه و آزمون آزمایشی. کیان‌کوییز با Kotlin و Jetpack Compose ساخته شده و بدون اینترنت کار می‌کند.

> **تشکر:** ایده و پروتوتایپ اولیهٔ این پروژه (قالب آزمون آفلاین HTML) توسط **دکتر کیان باقرنژاد** ساخته شده است. کیان‌کوییز نسخهٔ بومی اندروید همان ایده است.

## امکانات

- **پروفایل‌های مستقل محلی:** هر پروفایل بانک سوال، تاریخچهٔ مرور، یادداشت‌ها، نشانه‌ها، حذف گزینه‌ها، پیش‌نویس آزمون و تنظیمات جداگانهٔ خودش را دارد. بدون ثبت‌نام.
- **ایمپورت فایل JSON:** انتخاب یک یا چند فایل از انتخاب‌گر سیستم اندروید، پیش‌نمایش و افزودن به بانک. نیازی به چسباندن متن یا دسترسی به کل حافظه نیست.
- **مدیریت بانک:** تغییر نام بانک، حذف مبحث، پاک‌کردن بانک و بازگردانی آخرین تغییر (Undo).
- **حالت مطالعه:** چندین دور مرور، فیلتر مبحث (لیست اسکرول‌پذیر با ترتیب خودکار بر اساس زمان اضافه‌شدن یا ترتیب دستی)، منبع، وضعیت، جست‌وجو، مرتب‌سازی هوشمند/تصادفی/اصلی، ادامهٔ آخرین سوال، یادداشت شخصی و گزینه‌های خط‌خورده.
- **آزمون کور زمان‌دار:** محدودهٔ آزمون هنگام شروع قفل می‌شود، تایمر ماندگار است، پاسخ‌ها همان لحظه ذخیره می‌شوند و تصحیح با نمرهٔ خام و نمرهٔ منفی منفی انجام می‌شود.
- **خروجی و چاپ:** چاپ A4 یا ذخیره به‌صورت PDF، پشتیبان‌گیری کامل، بازیابی پیشرفت از بکاپ قدیمی مرورگر و خروجی HTML مستقل.
- **حریم خصوصی:** برنامه هیچ مجوز اینترنت یا حافظهٔ گسترده‌ای نمی‌خواهد و همهٔ داده‌ها در دیتابیس خصوصی خود برنامه (Room) ذخیره می‌شود.
- **قالب:** راست‌به‌چپ، اعداد فارسی، تم روشن/تاریک.

## وضعیت نسخه و محدودیت‌ها

- بستهٔ برنامه: `com.kianquiz.app` — حداقل نسخهٔ اندروید: 8.0 (API 26) — هدف: API 36.
- تست‌های واحد JVM (`:app:testDebugUnitTest`) و lint در محیط توسعه سبز هستند.
- **تست روی دستگاه واقعی انجام نشده است** (هیچ دستگاه یا امولاتوری متصل نبود): نصب/اجرا، آزمون‌های ابزاردقیق (`connectedDebugAndroidTest`)، خروجی چاپ PDF و بررسی مرورگر برای HTML صادرشده هنوز تأیید نشده‌اند. جزئیات در [`docs/progress.md`](docs/progress.md) آمده است.
- حذف برنامه یا پاک‌کردن داده‌های آن، اطلاعات محلی را پاک می‌کند؛ برای نگهداری نسخهٔ پشتیبان، از پشتیبان‌گیری کامل در بخش تنظیمات استفاده کنید.

## ساخت با GitHub Actions (دستی + نسخهٔ دلخواه)

بیلد اصلی به‌صورت **دستی** اجرا می‌شود تا شمارهٔ نسخه را هر بار خودتان تعیین کنید:

1. در صفحهٔ GitHub مخزن، به تب **Actions** بروید.
2. ورک‌فلو **Build Android APK** را انتخاب کنید.
3. روی **Run workflow** بزنید و ورودی‌ها را پر کنید:
   - `version_name`: نام نسخهٔ نمایشی، مثل `1.2.0` (پیشنهاد: `major.minor.patch`).
   - `version_code`: عدد صحیح مثبت و **یکتا**؛ برای نصب روی نسخهٔ قبلی باید از بیلد قبلی بزرگ‌تر باشد (مثلاً `1`، `2`، `10203`).
   - `build_type`: `release` (امضاشده با کلید شما) یا `debug`.
   - `run_tests`: اجرای تست‌های JVM و lint قبل از بیلد (پیش‌فرض: روشن).
   - `create_release`: ساخت GitHub Release با برچسب `v<version_name>` و پیوست APK (پیش‌فرض: خاموش). اگر این برچسب از قبل وجود داشته باشد، بیلد با خطا متوقف می‌شود.
4. پس از پایان، APK هم در بخش **Artifacts** همان اجرا (تا ۳۰ روز) و هم در صورت انتخاب، در بخش **Releases** در دسترس است.

همین کار با GitHub CLI:

```sh
gh workflow run android-release.yml \
  -f version_name=1.0.0 -f version_code=1 \
  -f build_type=release -f run_tests=true -f create_release=false
```

ورک‌فلوی `CI` هم به‌صورت خودکار روی push به شاخهٔ `main` و pull requestها تست‌ها، lint و ساخت APK دیباگ را اجرا می‌کند و نسخه‌ای منتشر نمی‌کند.

نسخه‌ها از پارامترهای Gradle خوانده می‌شوند و در بیلد محلی هم قابل استفاده‌اند:

```sh
./gradlew :app:assembleRelease -PappVersionName=1.2.0 -PappVersionCode=102
```

## آماده‌سازی کلید امضا برای بیلد release

بیلد `release` فقط وقتی امضا می‌شود که چهار Secret زیر در مخزن تنظیم شده باشند
(**Settings → Secrets and variables → Actions → New repository secret**). اگر تنظیم نشده باشند، ورک‌فلو با پیام روشن متوقف می‌شود؛ برای امتحان بدون کلید، `build_type` را `debug` بگذارید.

| نام Secret | مقدار |
| --- | --- |
| `KEYSTORE_BASE64` | محتوای فایل keystore به‌صورت Base64 (یک خط) |
| `KEYSTORE_PASSWORD` | رمز keystore |
| `KEY_ALIAS` | نام مستعار کلید داخل keystore |
| `KEY_PASSWORD` | رمز کلید (در keystoreهای جدید معمولاً برابر رمز keystore است) |

### ۱) ساخت keystore (یک‌بار برای همیشه)

روی همان دستگاه Termux یا هر رایانه‌ای که `keytool` دارد (به‌همراه JDK نصب است):

```sh
keytool -genkeypair -v -keystore kianquiz-release.jks \
  -alias kianquiz -keyalg RSA -keysize 2048 -validity 10000
```

رمزها را می‌پرسد؛ `KEY_ALIAS` همان `kianquiz` است. **از این فایل و رمزهایش نسخهٔ پشتیبان امن نگه دارید.** اگر کلید گم شود، دیگر نمی‌توانید نسخهٔ جدید را روی نصب قبلی به‌روزرسانی کنید (برنامه باید حذف و دوباره نصب شود).

### ۲) تبدیل به Base64 و ثبت Secretها

در لینوکس/Termux:

```sh
base64 -w0 kianquiz-release.jks > keystore.b64
```

در macOS:

```sh
base64 -i kianquiz-release.jks | tr -d '\n' > keystore.b64
```

سپس با GitHub CLI (یا از طریق همان صفحهٔ Settings به‌صورت دستی):

```sh
gh secret set KEYSTORE_BASE64 < keystore.b64
gh secret set KEYSTORE_PASSWORD
gh secret set KEY_ALIAS
gh secret set KEY_PASSWORD
```

سه دستور آخر مقدار را از ورودی می‌خوانند؛ می‌توانید مقدار را مستقیم هم بدهید، مثلاً `gh secret set KEY_ALIAS --body kianquiz`.

نکته‌ها:
- فایل `kianquiz-release.jks`، `keystore.b64` و هر فایل `*.keystore`/`*.jks` در `.gitignore` هستند و هرگز commit نمی‌شوند.
- در ورک‌فلو، keystore فقط در حافظهٔ موقت runner بازگشایی می‌شود و در پایان اجرا از بین می‌رود.
- امضای برنامه با کلید **دیباگ محلی خودتان** فرق دارد؛ APKهای release را همیشه با همین کلید بسازید تا قابل به‌روزرسانی باشند.

## ساخت محلی (اختیاری)

پیش‌نیازها: JDK 17 یا 21، Android SDK با `platforms;android-36` و `build-tools;36.0.0` (مسیر SDK را در `local.properties` بگذارید؛ این فایل commit نمی‌شود).

```sh
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
# بیلد release امضاشده با متغیرهای محیطی:
KIANQUIZ_KEYSTORE_PATH=/path/to/kianquiz-release.jks \
KIANQUIZ_KEYSTORE_PASSWORD=... KIANQUIZ_KEY_ALIAS=kianquiz KIANQUIZ_KEY_PASSWORD=... \
./gradlew :app:assembleRelease -PappVersionName=1.0.0 -PappVersionCode=1
```

خروجی‌ها: `app/build/outputs/apk/debug/app-debug.apk` و `app/build/outputs/apk/release/app-release.apk`.
اگر متغیرهای امضا تنظیم نشده باشند، خروجی release بدون امضا ساخته می‌شود (هرگز به‌صورت خودکار با کلید دیباگ امضا نمی‌شود).

نسخه‌های کتابخانه‌ها: Gradle 8.13، AGP 8.8.0، Kotlin 2.0.21، KSP 2.0.21-1.0.28، Room 2.6.1، Compose BOM 2024.12.01، JVM target 17.

## قالب فایل JSON سوالات

یک آرایهٔ JSON با کدگذاری UTF-8 (BOM اختیاری). Markdown fence و JavaScript پذیرفته نمی‌شود. نمونه در [`samples/questions.json`](samples/questions.json) است.

```json
[
  {
    "id": 1,
    "topic": "قلب",
    "source": "دستیاری",
    "question": "متن سوال",
    "options": ["گزینه اول", "گزینه دوم"],
    "correctIndex": 0,
    "explanation": "توضیح اختیاری",
    "correctionNote": "اصلاحیه اختیاری"
  }
]
```

- **الزامی:** `question` (رشتهٔ غیرخالی)، `options` (حداقل دو رشتهٔ غیرخالی)، `correctIndex` (عدد صحیح از صفر و در محدودهٔ گزینه‌ها؛ رشتهٔ عددی قدیمی هم پذیرفته می‌شود).
- **اختیاری:** `id`، `topic`، `source`، `explanation`، `correctionNote`. فیلدهای ناشناخته نادیده گرفته می‌شوند.
- اگر `topic` خالی باشد، مبحث پیش‌فرض (پیش‌فرض: «عمومی») استفاده می‌شود.
- سقف هر ایمپورت: ۲۰ مگابایت یا ۲۰٬۰۰۰ سوال (برای انتخاب چندفایلی، مجموع ۴۰ مگابایت و ۲۰٬۰۰۰ سوال). ایمپورت به بانک فعلی **اضافه** می‌شود و اگر یکی از فایل‌های انتخابی نامعتبر باشد، هیچ سوالی اضافه نمی‌شود.

## داده‌ها و پشتیبان‌گیری

همه‌چیز به‌صورت خودکار در دیتابیس خصوصی Room ذخیره می‌شود. پشتیبان کامل یک فایل JSON خوانا (شامل یادداشت‌های شخصی) است و بازیابی آن پروفایل‌ها را به‌صورت کپی‌های مستقل اضافه می‌کند و پروفایل فعال را تغییر نمی‌دهد. بکاپ پیشرفت قدیمی مرورگر فقط وضعیت مرور را بازیابی می‌کند (با تطبیق شمارهٔ نمایشی سوال) و بانک سوال را در خود ندارد.

## ساختار پروژه

```
app/src/main/java/com/kianquiz/app/
  domain/          قواعد خالص: فیلتر، مرتب‌سازی، نمره‌دهی، تایمر، مرتب‌سازی مباحث
  data/local/      Room (Entities، DAOs، دیتابیس و Migration)
  data/repository/ مخازن داده
  data/transfer/   کدک‌های JSON، بکاپ، ایمپورت و خروجی HTML
  ui/              صفحات Compose (profiles، bank، study، exam، settings، print)
app/src/main/assets/quiz-export-template.html   قالب خروجی HTML مستقل
app/schemas/       شمای صادرشدهٔ Room (نسخه‌های ۱ و ۲)
samples/           فایل JSON نمونه
docs/              مستندات پیشرفت و خروجی HTML
.github/workflows/ ورک‌فلوهای CI و بیلد دستی
```

## ساخت مخزن GitHub

```sh
git init -b main
git add .
git commit -m "Initial commit: Kian Quiz Android app"
gh repo create kianquiz --public --source=. --remote=origin --push
```

پوشهٔ `skills/`، فایل `plan.md` و قالب مرجع HTML (`Quiz_qb_master_fixed.html`) در `.gitignore` هستند و در مخزن منتشر نمی‌شوند.
