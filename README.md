# يونس فلو (Younis Flow) — v1.0 Signed APK

## 1. استخراج ملف الـ APK الموقع (في دقيقتين بدون Android Studio)
1. أنشئ مستودعاً خاصاً (**Private Repo**) على GitHub (مثلاً باسم `younis-flow`).
2. ارفع كل الملفات والمجلدات الموجودة في هذا المشروع (بما فيها `app/younis-flow.keystore` و `.github/workflows/build-apk.yml`).
3. افتح تبويب **Actions** ← سيبدأ بناء `Build Younis Flow Signed APK` تلقائياً.
4. بعد دقيقتين، حمّل ملف `YounisFlow-Signed-APK` من قسم **Artifacts** وثبّت `YounisFlow-Signed.apk`.

## 2. كيف تُرسل تحديثاً جديداً لكل المستخدمين بدون مسح بياناتهم؟
لأن التطبيق يعتمد على مفتاح توقيع ثابت (`app/younis-flow.keystore`) ومعرف ثابت (`com.younis.flow`):
1. عدّل رقم الإصدار في `app/build.gradle` (مثلاً `versionCode 2` و `versionName "1.1"`).
2. ارفع التعديل على GitHub ليتم بناء الـ APK الجديد.
3. عدّل ملف `version.json` في المستودع بنفس الرقم الجديد ورابط تحميل الـ APK الجديد.
4. أي شخص يفتح التطبيق سيظهر له إشعار **"تحديث جديد متاح"** مع زر تحميل مباشر، وعند التثبيت سيتحدث فوق النسخة القديمة مع الاحتفاظ بجميع بياناته ومصاريفه!
