# IsoProfiles — تطبيق واحد: إعدادات + متصفح مدمج

وحدة Gradle واحدة (`:app`). تعدّل في التطبيق إعدادات كل ملف تعريف (وكيل، وضع الجلسة، تدوير البصمة، اللغة، بلد الخروج، WebRTC، الصفحة الأولى)، ثم تشغّله في متصفح WebView معزول مدمج.

## الحالة (مهم)
- **الكود لم يُترجَم ولم يُجرَّب على جهاز.** كُتب بدون Android SDK. توقّع أخطاء ترجمة صغيرة عند أول بناء.
- إصدارات المكتبات في `build.gradle.kts` أمثلة معروفة، حدّثها لأحدث مستقر.
- ما علّمته بـ «تحقق» في التعليقات يجب فحصه: أسماء فئات `UserAgentMetadata`، دعم `socks5://` في `ProxyController`، `ProfileStore.deleteProfile`، سلوك مصادقة وكيل HTTP في `onReceivedHttpAuthRequest`، واسم حزمة SQLCipher.

## البناء
1. افتح المجلد في Android Studio وانتظر المزامنة (يولّد wrapper تلقائيًا).
2. `Build > Build APK(s)` أو شغّل على جهاز. الحد الأدنى API 26 (يلزم WebView حديث لميزة تعدد الملفات).

## التثبيت داخل Work Profile
- **Shelter/Island:** ثبّت التطبيق في الملف الرئيسي ثم «Clone to Work Profile».
- **ADB:** `adb shell pm list users` ثم `adb install --user <id> app-debug.apk` أو `adb shell pm install-existing --user <id> app.isoprofiles`.
- يظهر في التطبيق شريط يوضح هل يعمل داخل Work Profile (Android 11 فما فوق).

## ما فيه
| المسار | الوظيفة |
|---|---|
| `ui/` | القائمة، تعديل الملف، المتصفح، الإعدادات، قفل بيومتري، عربي/إنجليزي، ليلي |
| `browser/` | WebViewEngine (ملف WebView لكل ملف تعريف) + SessionController (فشل مغلق) |
| `fingerprint/` | لقطة العتاد، المولّد، المدقق، سكربت الحقن |
| `net/` | اختبار الوكيل، تطبيقه على WebView |
| `data/` | Room + SQLCipher + مفتاح Keystore، سجل التدقيق |
| `assets/diag.html` | صفحة تشخيص محلية بلا شبكة |

## الفروق عن وثيقة التصميم
- أُدمجت الوحدات في وحدة واحدة، والوكيل صار جزءًا من الملف (بلا جدول proxies/sessions).
- **نقطة echo اختيارية:** بدونها يُفحص وصول الوكيل فقط، ويُدخل بلد/منطقة الخروج يدويًا (تحذير GEO_UNVERIFIED).
- **SOCKS5 بمصادقة غير منفذ** (يحتاج جسرًا محليًا) ويُمنع بوضوح بدل أن يعمل خطأً. HTTP بمصادقة وSOCKS5 بدون مصادقة مدعومان.
- لا محرك Chromium مخصص ولا وحدة Root في هذا الإصدار.

## حدود WebView (تظهر كتحذيرات)
Workers غير مغطاة بالحقن، المنطقة الزمنية جزئية، Accept-Language قد يتبع لغة النظام، وWebRTC يُحجب بالحقن. الحل الكامل في محرك Chromium مخصص لاحقًا.

## ضوابط ثابتة
لا أتمتة، ملف واحد في كل مرة، لا تصدير لبيانات المواقع، لا تليمتري، HTTPS فقط، العتاد حقيقي دائمًا، وفشل الوكيل = لا تحميل. استخدمه للخصوصية والاختبار على أجهزتك ووفق شروط الخدمة والقوانين.

## البناء بدون Android Studio
**الأسهل (بلا تثبيت أي شيء):** أنشئ مستودعًا على GitHub وارفع محتويات هذا المجلد (يجب أن يكون `settings.gradle.kts` في جذر المستودع). ثم Actions > Build APK > Run workflow، وحمّل `app-debug.apk` من Artifacts.

**من سطر الأوامر:** JDK 17 + Android command-line tools + Gradle 8.9:
```bash
sdkmanager "platforms;android-35" "build-tools;35.0.0"
gradle wrapper --gradle-version 8.9
./gradlew assembleDebug        # الناتج: app/build/outputs/apk/debug/app-debug.apk
adb install --user <id> app/build/outputs/apk/debug/app-debug.apk
```
بعد الحصول على الـ APK يمكنك تثبيته داخل Work Profile من واجهة Shelter/Island على الهاتف مباشرة.
