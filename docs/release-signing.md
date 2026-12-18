# إصدار مشهد هوم للموقع

حزمة اللانشر: `shop.mashhad.home`. بصمة شهادة الإصدار العلنية SHA-256 ثابتة في `scripts/release-apk.ps1`. البصمة ليست المفتاح ولا تصلح للتوقيع وحدها.

## التوقيع على كمبيوتر ويندوز المصرّح له

يتطلب Java وAndroid SDK Build Tools 35.0.0 وPowerShell 7، وملفات المفتاح وكلمة مروره المشفرة بحساب ويندوز في `%LOCALAPPDATA%\MashhadHomeSigning`. لا تنسخ أيّاً منها إلى المستودع أو GitHub Actions، ولا تضع كلمة السر في سطر الأوامر.

```powershell
.\gradlew.bat :app:assembleRelease
if ($LASTEXITCODE -ne 0) { throw 'Release build failed' }
pwsh -NoProfile -File .\scripts\release-apk.ps1
```

يوقّع الأمر الثاني APK المحلي ويتحقق من الحزمة وبصمة الموقّع قبل كتابة `app/build/outputs/apk/release/mashhad-home-release.apk`. لا يرفع ولا ينشر شيئاً، ولا يستبدل ملفاً موجوداً. لكل إصلاح أو إصدار جديد جهّز بناءً برقم `versionCode` أعلى قبل توزيعه. لم يتغير رقم الإصدار في هذا التعديل.

للتحقق من APK موقّع من دون الوصول للمفتاح:

```powershell
pwsh -NoProfile -File .\scripts\release-apk.ps1 -VerifyApk .\path\to\release.apk
```

الانتقال من نسخة التجربة القديمة الموقّعة بمفتاح debug يتطلب إزالة **مشهد هوم فقط** مرة واحدة. بعد تثبيت النسخة الموقّعة بالمفتاح الرسمي، يُجرّب التحديث إلى بناء أعلى على التلفزيون قبل توزيع نسخة رسمية. هذا لا يمس تطبيق مشهد ماكس أو مفتاحه.

مرجع: [Android apksigner](https://developer.android.com/tools/apksigner).
