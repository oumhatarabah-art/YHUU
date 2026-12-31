# بناء CyberAgent AI عبر GitHub Actions

## رفع المشروع
ارفع **محتويات هذا المجلد مباشرة** إلى جذر مستودع GitHub، ولا ترفع مجلد المشروع الخارجي نفسه.
تأكد من ظهور الملفات التالية في جذر المستودع:
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle.properties`
- مجلد `app`
- مجلد `.github/workflows`

## تشغيل البناء
1. افتح تبويب Actions.
2. اختر Build Android APK.
3. اضغط Run workflow ثم Run workflow مرة أخرى.
4. عند نجاح التشغيل، افتح صفحة التشغيل وانزل إلى Artifacts.
5. حمّل CyberAgentAI-debug-apk وافتح ZIP لتحصل على `app-debug.apk`.

## ملاحظة
هذا المشروع يستخدم Android Gradle Plugin 8.7.3 وKotlin 2.0.21 وGradle 8.9 وJava 17 وAndroid SDK 35.
ملف APK لم يُبنَ أو يُختبر على جهاز حقيقي ضمن هذه الحزمة. نجاح البناء يعتمد على تشغيل GitHub Actions والتحقق من السجل.
لا تضع مفاتيح API أو كلمات المرور في مستودع GitHub.
