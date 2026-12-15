# مترجم التلفزيون المفتوح — Open Translator TV

بديل مفتوح المصدر (Clean-Room) بنفس **الفكرة** العامة لبرامج ترجمة القنوات على رسيفرات أندرويد 14، بدون نسخ كود أو أصول البرنامج الأصلي.

## الفكرة
1. **التقاط صوت القناة**: عبر `MediaProjection + AudioPlaybackCapture` (Android 10+) على رسيفر أندرويد 14.
2. **تحويل الصوت لنص (STT)**:
   - أوفلاين: Vosk أو Sherpa-ONNX (تحمل الموديل مرة واحدة).
   - أونلاين (اختياري): Web Speech / أي API تحبه.
3. **ترجمة النص**:
   - أوفلاين: Google ML Kit Translate (يحمل حزم اللغات على الجهاز).
   - أونلاين: LibreTranslate أو MyMemory (مجاني، بدون مفتاح أو بمفتاح).
4. **عرض الترجمة**: Overlay فوق الفيديو (`SYSTEM_ALERT_WINDOW`) + دعم ملفات SRT خارجية متزامنة.
5. **دليل القنوات EPG**: XMLTV مفتوح (iptv-epg.org كمثال، وتقدر تضيف مصدرك).

## حزم اللغات (15 لغة)
- الإنجليزية الخفيفة (`vosk-model-small-en-us-0.15` — 40MB) تُحمّل **أول تشغيل تلقائيًا** ثم تعمل **أوفلاين**.
- 14 لغة إضافية متاحة من شاشة **حزم اللغات** للتحميل أونلاين عند الحاجة وتُحفظ على الجهاز:
  العربية (318MB) + الفرنسية + الألمانية + الإسبانية + الإيطالية + البرتغالية +
  الهولندية + الروسية + التركية + الصينية + اليابانية + الهندية + الكورية + الفيتنامية.
- مصدر كل الموديلات: `https://alphacephei.com/vosk/models/` (رخص Apache 2.0 لمعظمها).
- الترجمة النصية تدعم نفس اللغات عبر ML Kit أوفلاين + Libre/MyMemory أونلاين.

## مصدر Mora (Archive.org)
- الفهرس: `https://archive.org/download/mora.25r` (آلاف ملفات SRT).
- التحميل يتم **مرة واحدة فقط** عند أول طلب، ثم يُحفظ في `cacheDir/mora_*.srt` ويعمل **أوفلاين**.
- البحث باسم الفيلم من واجهة التصفح (BrowseActivity)، والمزامنة تلقائية بخوارزمية offset.
- **تنبيه حقوق:** الملفات ملك أصحابها على Archive.org — التطبيق مجرد عميل تحميل مثل المتصفح، ولا يعيد توزيعها.

## بناء APK على رسيفر أندرويد 14
1. افتح المشروع في Android Studio (Koala+) مع JDK 17 و Android SDK 34.
2. (اختياري Vosk) أضف في `app/build.gradle`:
   `implementation("com.alphacephei:vosk-android:0.3.47")`
   وحمّل موديل اللغة إلى `filesDir/vosk-model/` (مثال: vosk-model-small-en-us-0.15).
3. Build:
   `./gradlew :app:assembleDebug`
   الناتج: `app/build/outputs/apk/debug/app-debug.apk` — ثبته على الرسيفر.
4. امنح الأذونات: `عرض فوق التطبيقات + تسجيل الصوت + التقاط الشاشة` ثم اضغط **تشغيل الترجمة**.

> أول تشغيل يحتاج نت مرة واحدة (تحميل حزم ML Kit + فهرس Mora + ملف SRT المطلوب)، وبعدها يشتغل أوفلاين.

> ملحوظة: أول تشغيل أوفلاين يحتاج إنترنت مرة واحدة لتحميل حزم ML Kit وموديل الصوت، بعدها يشتغل بدون نت.

## الإعدادات المهمة
- `TranslateEngine.kt`: بدل رابط `libreUrl` بالسيرفر الخاص بيك لو عندك.
- `EpgManager.kt`: ضيف روابط XMLTV الخاصة بيك في `DEFAULT_EPG_URLS`.
- اللغات الافتراضية: المصدر إنجليزي → الهدف عربي. تتغير من الواجهة.

## الملفات
- `ui/MainActivity.kt`: واجهة Android TV (Leanback) — اختيار القناة/اللغة/المحرك.
- `service/TranslatorService.kt`: الخدمة الأمامية التي تربط الصوت ← نص ← ترجمة ← عرض.
- `audio/AudioCapture.kt`: التقاط صوت النظام.
- `stt/SpeechManager.kt`: واجهة موحدة Vosk (أوفلاين) + Online.
- `translate/TranslateEngine.kt`: واجهة موحدة ML Kit (أوفلاين) + Libre/MyMemory (أونلاين).
- `epg/EpgManager.kt`: تحميل XMLTV وعرض برنامج الآن/التالي.
- `subtitle/SubtitleOverlay.kt`: نافذة الترجمة العائمة + مزامنة SRT.


## الربط الكامل (v1.1)
- **الصوت**: `MainActivity` تطلب صلاحية `MediaProjection` ثم تمرّر النتيجة للخدمة، والخدمة تبني
  `AudioPlaybackCaptureConfiguration` + `AudioRecord` في حلقة قراءة وتُغذّي Vosk مباشرة.
- **الإعدادات**: شاشة `ui/SettingsActivity.kt` جديدة، و**حزم اللغات الـ15 داخلها**
  (تحميل/حذف/حالة/المساحة المستخدمة) — لم تعد شاشة منفصلة.
- **الإعدادات المحفوظة**: `data/Prefs.kt` (لغة الصوت، لغة الترجمة، الوضع، رابط LibreTranslate).
- **صلاحيات**: عرض فوق التطبيقات + ميكروفون + إشعارات (طلب تلقائي عند التشغيل).

### مسار التشغيل
```
تفعيل الترجمة ← فحص Overlay ← إذن الميكروفون ← MediaProjection
      → TranslatorService (Foreground, type=mediaProjection|microphone)
      → AudioRecord(AudioPlaybackCapture 16kHz mono) → Vosk → ML Kit/Libre → Overlay
```

## رخصة
MIT — كود أصلي 100%، لا يحتوي أي كود أو مفتاح من أي برنامج مغلق.
