# بناء APK على GitHub

1. أنشئ مستودعاً جديداً في GitHub.
2. ارفع كل محتويات هذا المجلد إلى جذر المستودع.
3. افتح Actions واسمح بتشغيل GitHub Actions إذا طُلب ذلك.
4. شغّل workflow المسمى **Build Android APK** أو ادفع commit إلى فرع `main`.
5. عند نجاح البناء، افتح تشغيل workflow ثم حمّل Artifact باسم `CyberAgentAI-2.0.0-debug-apk`.
6. فك ضغط Artifact لتحصل على `app-debug.apk` وثبّته على هاتف أندرويد.

إذا فشل البناء، افتح سجل خطوة **Build and verify APK** وأرسل الخطأ كاملاً لتصحيحه.

ملاحظة: هذا APK تجريبي Debug وليس إصداراً موقعاً للنشر على Google Play.
