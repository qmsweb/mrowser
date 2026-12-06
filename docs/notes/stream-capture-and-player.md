# Nova Browser — التقاط الروابط والمشغل: مذكرات وتحسينات

> ملاحظات فنية من جلسة نقاش. المشروع شخصي (Nova Browser = mrowser معدّل، `com.nova.browser`) للاستخدام المنزلي على Android TV، ولا يُنشر خارج المنزل.
> تاريخ التحرير: 2026-12-06 — الحالة المرجعية للكود: v2.7.0 (`~/mrowser`).

---

## 1. الخلاصة التنفيذية

- التقاط الروابط في Nova يعمل جيدًا في الحالة الشائعة: `<video>` أو `hls.js`/`dash.js` على رابط بامتداد أو بـ Content-Type صريح.
- ما يفوته اليوم ثلاث حالات: (أ) بث داخل `MediaSource`/blob (مثل مشغل Mega) لا يمكن تسليمه للمشغل، (ب) روابط بلا امتداد لا يراها السكربت ولا الوصف، (ج) صفحات تعتمد على منطق يبني الرابط قبل أن يُركَّب السكربت.
- المشغل مبني بإعدادات Media3 الافتراضية تقريبًا: لا `setEnableDecoderFallback`، ولا `LoadControl` مضبوط، ولا سلسلة سقوط بين المرشحات، ولا محرك احتياطي للتنسيقات القديمة (AVI/WMV/RMVB/VOB).
- الترتيب المقترح للعمل: إعدادات المشغل (ساعتان) ← مسبار HTTP للروابط الصامتة (يوم) ← رصد MSE (نصف يوم) ← سلسلة السقوط (يوم) ← محرك احتياطي (يومان).

---

## 2. ما تحقّق فعليًا عن المواقع المستهدفة (مثال: spacepowerfan)

فحص عملي، لا تخمين:

### بنية الموقع
- WordPress. صفحة المسلسل تسرد الحلقات كروابط:
  `https://spacepowerfan.com/watch/<الاسم>-مدبلج-الحلقة-5/`
- صفحة الحلقة تحمل كتلة JSON جاهزة:
```html
<script type="application/json" data-player-sources>
[{"id":1,"name":"Mega","links":[{"url":"https://mega.nz/embed/D1RgmKwA!KcZN...","src":"embed"}]},
 {"id":2,"name":"4shared","links":[{"url":"https://www.4shared.com/web/embed/file/4fKgao86ku","src":"embed"}]}]
</script>
```
- **لا Cloudflare على صفحات HTML**: `curl` بـ UA متصفح يعيد 200.
- **WP REST API يعمل بشرط UA متصفح** (بدونه 403 من WAF):
  `GET /wp-json/wp/v2/episode?search=<عنوان>&per_page=100&_fields=id,slug,link,title`
  ← فهرس حلقات منظم بلا كشط DOM. هذا أرخص وأثبت من regex على HTML.

### لماذا لا يوجد "رابط MP4 نظيف" في هذا الموقع
- **Mega**: الملف مشفّر AES-CTR وليس رابطًا صالحًا للمشغل. تحقّق من الـ API:
  `POST https://g.api.mega.co.nz/cs` بـ `{"a":"g","g":1,"p":"<handle>"}` يعيد:
  - `s` = 528,954,931 بايت (~505 ميغا)
  - `g` = رابط إلى **بايتات مشفّرة** على `gfs*.userstorage.mega.co.nz`
  - `ip` = عنوان الطالب ⇒ **الرابط موقّع ومربوط بـ IP**؛ لا يصلح حلّه على VPS ثم تشغيله في البيت.
  - اللاعب في المتصفح يفك التشفير بـ JS داخل `MediaSource` ⇒ لا يمكن التقاط رابط صالح.
- **4shared**: صفحة الـ embed تعطي `preview.mp4` فقط (مقطع معاينة موقّع قصير)؛ الملف الكامل يحتاج حسابًا/اشتراكًا.

### الاستنتاج المعماري
الحالات ثلاث، ويجب أن يتعامل معها Nova صراحةً:
1. بث قابل للتسليم (m3u8/mpd/mp4) ← مشغل Media3 الأصلي.
2. بث MSE/blob (مشفّر أو مجزّأ في ذاكرة الصفحة) ← التشغيل يبقى داخل WebView بشاشة كاملة + مؤشر D-Pad.
3. لا شيء ← عرض المرشحات يدويًا مع خيار الفتح في المتصفح.

---

## 3. طبقة الالتقاط: الحالة الحالية والفجوات

### الموجود فعلًا في v2.7.0
| المكوّن | الدور |
|---|---|
| `stream/SniffingWebViewClient.kt` | `shouldInterceptRequest` ← يمرر كل طلب إلى `StreamSniffer`؛ لا يعرف Content-Type من الرد |
| `stream/MediaUrlClassifier.kt` | تصنيف بالمسار: m3u8، mpd، mp4/mkv/webm، مقاطع (`init`, `seg12`, أرقام خالصة)، مضيفو إعلانات |
| `stream/StreamCandidateSelector.kt` | ترجيح: HLS master الأحدث ← HLS الأقدم ← DASH ← ملف مباشر |
| `stream/PlaybackHeaders.kt` | إعادة بناء Referer/Origin الحقيقيين من الطلب المُلتَقط + UA (تصميم صحيح) |
| `stream/MediaProbe.kt` + `MediaBridge.kt` | سكربت JS يعترض `fetch`/`XHR`/`ResourceTiming`/`<video>.src` ويبلّغ عبر `NovaMedia.report(url, mime)` |
| `stream/MediaMimeType.kt` | يقرأ الـ mime من التلميح، ويتعامل مع `application/octet-stream` |
| `player/PlayerActivity.kt` | Media3 + `DefaultHttpDataSource` بـ Referer/Origin + Cookie يُحلّ لكل مضيف عبر `ResolvingDataSource` |

### الفجوة أ — حقن السكربت متأخر (سباق)
`MainActivity.kt:~1756` يحقن `MediaProbe.script()` عبر `evaluateJavascript` بعد التحميل. الصفحات التي تركّب مشغّلها مبكرًا قد تسبق الحقن.

**الحل (أنظف وأسرع):** `androidx.webkit`
```kotlin
if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
    WebViewCompat.addDocumentStartJavaScript(webView, MediaProbe.script(), setOf("*"))
}
```
يعمل قبل سكربتات الصفحة، ويتجاوز CSP، ولا يحتاج إعادة كتابة HTML. يبقى `evaluateJavascript` كخطة بديلة للأجهزة القديمة.

### الفجوة ب — لا رصد لـ MSE/blob
لا يوجد أي اعتراض لـ `MediaSource.addSourceBuffer` (تحقّق: صفر نتائج). النتيجة: صفحة Mega تبدو "بلا بث" وتعطي فشلًا صامتًا بدل رسالة مفهومة.

```javascript
// داخل MediaProbe.script()
try {
  var add = MediaSource.prototype.addSourceBuffer;
  MediaSource.prototype.addSourceBuffer = function(m) {
    try { report(location.href, 'mse:' + m); } catch (e) {}
    return add.apply(this, arguments);
  };
} catch (e) {}
```
ثم في Kotlin: تلميح `mse:` ⇒ `MediaKind.MSE` ⇒ لا تسليم للمشغل، وإظهار "التشغيل داخل المتصفح" تلقائيًا.

### الفجوة ج — لا مسبار HTTP للروابط الصامتة
المرشح الذي لا امتداد له ولا تلميح JS يبقى `OTHER` ويضيع، وهو شائع في CDN الحديثة (`/stream/abc123`).

```kotlin
// MediaHttpProbe: يُستعمل فقط للمرشحات المشتبه بها (بلا امتداد)، بعد استبعاد الإعلانات والمقاطع
suspend fun probe(url: String, headers: Map<String, String>, cookie: String?): Head? =
    withContext(Dispatchers.IO) {
        fun call(method: String, extra: Map<String, String> = emptyMap()): HttpURLConnection? =
            (URL(url).openConnection() as? HttpURLConnection)?.apply {
                requestMethod = method
                connectTimeout = 6000; readTimeout = 6000
                setRequestProperty("Accept", "*/*")
                if (!cookie.isNullOrEmpty()) setRequestProperty("Cookie", cookie)
                (headers + extra).forEach { (k, v) -> setRequestProperty(k, v) }
            }
        var c = call("HEAD")
        if (c == null || c.responseCode !in 200..299 || c.contentType == null) {
            c = call("GET", mapOf("Range" to "bytes=0-1"))   // كثير من CDN يرفض HEAD
        }
        val type = c?.contentType?.substringBefore(';')
        val len  = c?.getHeaderField("Content-Length")?.toLongOrNull()
        c?.disconnect()
        if (type == null) null else Head(type, len)
    }
```
قواعد التصنيف من النوع: `application/vnd.apple.mpegurl`/`x-mpegurl` ← HLS، `application/dash+xml` ← DASH، `video/*` ← ملف، `application/octet-stream` ← افحص البايتات الأولى: `#EXTM3U` ⇒ HLS.
حدود: 4–6 مسابر كحد أقصى لكل صفحة، بالتوازي، ولا تفحص ما أبلغ عنه JS.

### الفجوة د — قائمة السقوط
`PlaybackRequest` يحمل `url` واحدة، و`PlayerActivity` فيه محاولة احتياط واحدة لهيدرز فقط. الصفحات كثيرًا ما تعرض مصدرًا معطوبًا وأول مصدر عامل.

```kotlin
// PlaybackRequest: أضف حقولًا اختيارية (JSON متوافق للخلف)
val fallbacks: List<String> = emptyList()

// PlayerActivity: عند الفشل، انتقل للتالي من نفس الموضع
override fun onPlayerError(e: PlaybackException) {
    val next = fallbacks.firstOrNull { it != currentUrl }
    if (next != null) openAt(next, player.currentPosition) else openInWebView()
}
```

### أدوات جاهزة يمكن اللجوء إليها عند الحاجة
| الأداة | الاستخدام | الترخيص |
|---|---|---|
| [mrowser](https://github.com/m-salehi-v/mrowser) | المصدر الأصلي لمشروعك | MIT |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) | احتياط سيرفري/محلي لمضيفي الفيديو المعروفين | Unlicense |
| [rclone](https://github.com/rclone/rclone) | `serve http` على خلفية Mega ⇒ بث مفكوك التشفير مع Range | MIT |
| [curl_cffi](https://github.com/lexiforest/curl_cffi) | بصمة TLS لمتصفح حقيقي عند رفض WAF | MIT |
| [Aho–Corasick (pyahocorasick)](https://github.com/WojciechMula/pyahocorasick) | مطابقة أنماط متعددة بمرور واحد بدل عشرات regex | BSD |

**خلاصة الأداة:** لا تُدخل yt-dlp داخل تطبيق Android؛ في Nova مسار الالتقاط + مشغل Media3 يحققان نفس الغرض. الأداة السيرفرية مفيدة فقط للتجارب/التحقق، أو لحالة Mega عبر rclone على جهاز في الشبكة المحلية.

---

## 4. طبقة المشغل: الحالة الحالية والتحسينات

### الحالة الحالية
`ExoPlayer.Builder(this)` افتراضي في `PlayerActivity`:
- لا `RenderersFactory`، ومن ثم **لا `setEnableDecoderFallback(true)`**.
- `DefaultHttpDataSource` فيه مهلة اتصال فقط (`CONNECT_TIMEOUT_MS`) ولا مهلة قراءة ولا سياسة إعادة محاولة.
- لا `LoadControl` مضبوط، ولا محرك احتياطي (Media3 لا يشغّل AVI/WMV/RMVB/VOB/ISO).

### التحسينات المرتّبة
```kotlin
val renderers = DefaultRenderersFactory(this)
    .setEnableDecoderFallback(true)          // يجرّب codec آخر قبل إعلان الفشل — أعلى مكسب بأقل كود

val httpFactory = DefaultHttpDataSource.Factory()
    .setDefaultRequestProperties(baseHeaders)
    .setAllowCrossProtocolRedirects(true)
    .setConnectTimeoutMs(10_000)
    .setReadTimeoutMs(15_000)

val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
    .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(3))

val exo = ExoPlayer.Builder(this, renderers)
    .setTrackSelector(trackSelector)
    .setMediaSourceFactory(mediaSourceFactory)
    .setLoadControl(DefaultLoadControl.Builder()
        .setBufferDurationsMs(15_000, 60_000, 2_000, 4_000).build())
    .build()
```

**ما يدعمه Media3 أصلًا:** HLS، DASH، SmoothStreaming، RTSP، MP4/fMP4، MKV، WebM، MPEG-TS، FLV، Ogg، MP3/AAC/FLAC/AC3/EAC3/DTS.
**ما لا يدعمه:** AVI، WMV/ASF، RMVB، VOB/ISO، وبعض MOV القديمة.

**المحرك الاحتياطي (اختياري، بعد أن يثبت الحاجة):**
- libVLC: `org.videolan.android:libvlc-all` — رخصة LGPL-2.1 (استخدم المكتبة، لا تطبيق vlc-android ذا GPL-2.0).
- libmpv عبر [mpvKt](https://github.com/abdallahmehiz/mpvKt) (Apache-2.0 للغلاف) — الأفضل لترجمات ASS الكاملة (libass) وللأنمي.
- التصميم: واجهة `PlaybackEngine` واحدة + سقوط تلقائي عند `ERROR_CODE_DECODING_FORMAT_UNSUPPORTED` من نفس الموضع.

**نقطة تحقق:** Cookie يُحلّ حاليًا عبر `ResolvingDataSource` لكل مضيف — سلوك صحيح، لا تغيّره عند إضافة المحرك الاحتياطي.

### مراجع للأكواد
- [nextplayer](https://github.com/anilbeesetti/nextplayer) — بنية Media3 نظيفة.
- [moneytoo/Player](https://github.com/moneytoo/Player) — أبسط غلاف ExoPlayer مع دعم تنسيقات عملي.
- [mpvKt](https://github.com/abdallahmehiz/mpvKt) — TV + libmpv.

---

## 5. خطة العمل بالأولوية

| # | العمل | الجهد | الأثر | الحالة في v2.8.0 |
|---|---|---|---|---|
| 1 | `setEnableDecoderFallback` + مهلة القراءة + `LoadErrorHandlingPolicy(3)` + `LoadControl` | ساعتان | فوري على "تنسيق غير مدعوم"/"توقف بعد ثوانٍ" | ✅ منفَّذ |
| 2 | رصد MSE في `MediaProbe` + `MediaKind.MSE` + رسالة "يعمل داخل المتصفح" | نصف يوم | يزيل الفشل الصامت (حالة Mega) | ✅ منفَّذ |
| 3 | نقل الحقن إلى `addDocumentStartJavaScript` | نصف يوم | يزيل سباق التحميل | ✅ منفَّذ (يبقى `evaluateJavascript` بديلًا) |
| 4 | `MediaHttpProbe` (HEAD ثم Range) للروابط بلا امتداد | يوم | يغطي CDN الحديثة | ✅ منفَّذ |
| 5 | سلسلة السقوط في `PlaybackRequest`/`PlayerActivity` | يوم | يرفع نسبة النجاح على صفحات متعددة المصادر | ✅ منفَّذ (عبر `alternatives` لا حقل جديد) |
| 6 | محرك احتياطي (libVLC أو libmpv) | يومان | AVI/WMV/RMVB + ASS | ⏳ مؤجَّل |

---

## 6. الاختبار

المشروع مبني على كائنات نقية + fixtures — فابقِ كل ما سبق قابلًا للاختبار بلا Android:
- `MediaHttpProbe` بواجهة جلب قابلة للحقن: حالات 200/HEAD مرفوض/Range/octet-stream/#EXTM3U.
- `MediaUrlClassifier`: `mse:`، روابط بلا امتداد، أسماء مقاطع fMP4.
- `StreamCandidateSelector`: ترتيب السقوط، وعدم اختيار مصدر إعلاني، وتفضيل master.
- `PlaybackHeaders`: Referer من iframe مقابل صفحة أعلى، وعدم تسريب Cookie بين المضيفات.
- `PlaybackRequest`: توافق JSON للخلف بعد إضافة `fallbacks`.

---

## 7. ملاحظات سياق (للتذكير)

- النطاق: استخدام شخصي داخل المنزل؛ لا نشر ولا متجر. لذلك التركيز على ما يعمل لا على ما يُوزَّع.
- روابط الاستضافة (Mega/4shared) ليست MP4 نظيفًا؛ أي "استخراج" لها يعني فك تشفير أو تشغيل داخل المتصفح، لا رابطًا مباشرًا.
- الميزة الصوتية (سؤال بالعربية ⇒ تشغيل حلقة) مؤجلة بحسب طلب المستخدم، ولم تُنفَّذ.

---

## 8. ما نُفِّذ في v2.8.0 (2026-12-06)

### الالتقاط
- **`MediaProbe`**: خطّاف `MediaSource.prototype.addSourceBuffer` (و`WebKitMediaSource`) يبلّغ
  `mse:<mime>`، و`<video src="blob:">` يبلّغ `mse:blob`. لا تسليم لهذين، بل تلميح مفهوم.
- **`MediaMimeType.kindOf`**: `mse:` ⇒ `MediaKind.MSE` (نوع جديد في `MediaUrlClassifier`).
- **`MediaProbePolicy`** (نقي، مختبَر): ما يستحق مسبارًا — رابط بلا امتداد، GET، ليس إعلانًا ولا
  مقطعًا ولا أصلًا (`js`/`woff2`/`php`)؛ ترتيب المرشحين وحدّ 6 مسابر و24 مشتبهًا؛ وتحويل رد
  المسبار إلى نوع: Content-Type أولًا، ثم البايتات (`#EXTM3U` / `<MPD` / `ftyp` / EBML / FLV).
- **`MediaHttpProbe`** + `ProbeTransport` قابل للحقن: HEAD ثم Range GET (0–511). يُستعمل في
  `MainActivity.scheduleStreamProbe` بعد 3 ثوانٍ من انتهاء الصفحة، فقط إذا لم يُعثر على بث،
  وبحد 3 خيوط، ويُلغى عند تبديل الصفحة (`probeToken`). نتيجة إيجابية تدخل `StreamSniffer.onProbed`
  فتمرّ بنفس مسار الإعلان (chip + handoff التلقائي).
- **`addDocumentStartJavaScript`** عبر `androidx.webkit:webkit:1.15.0` (آخر إصدار مستقر قبل رفع
  minSdk إلى 24) مع فحص `DOCUMENT_START_SCRIPT`؛ يبقى الحقن المتأخر بديلًا.

### المشغل والتنسيقات
- `DefaultRenderersFactory.setEnableDecoderFallback(true)`.
- `DefaultLoadControl` (15s/60s، بدء 2s، إعادة تعبئة 4s) و`DefaultLoadErrorHandlingPolicy(3)`.
- **سلسلة السقوط**: عند فشل البث بعد محاولة الهيدرز الكاملة يُفتح المصدر التالي تلقائيًا من
  `alternatives` بنفس الموضع، وتنتهي السلسلة عند آخر مصدر بالحوار المعتاد.
- توسيع `PROGRESSIVE_EXTENSIONS` و`PROGRESSIVE_MIMES`: `avi/wmv/asf/mov/rmvb/rm/m2ts/mts/ogv/3gp/mpg`
  — تُكتشف وتُسلَّم، فإن لم يفكّها decoder الجهاز ظهر خطأ التنسيق بدل الصمت (فكّها الفعلي يحتاج
  المحرك الاحتياطي، البند 6).

### تحقّق
- `./gradlew testDebugUnitTest`: 837 اختبارًا، 0 فشل (جديد: `MediaProbePolicyTest`،
  `MediaHttpProbeTest`، وحالات MSE/المشتبهات في `StreamSnifferTest`).
- `./gradlew assembleRelease`: APK موقَّع 5.9MB.
- فحص سكربت `MediaProbe` في node بمحرّك DOM وهمي: الحاجز `__novaProbe`، والتقاط `addSourceBuffer`،
  و`blob:`، و`<video src=http>`، مع بقاء `play()` الأصلي يعمل.

### حدود معروفة
- المسبار لا يرى روابط تُبنى داخل service worker أو تُوقَّع بعد التحميل؛ وحدّه 6 لكل صفحة.
- `mse:` صامت في الصفحة يُظهر رسالة عند الضغط على زر التشغيل فقط، ولا يفتح وضعًا خاصًا.
- AVI/WMV/RMVB لا تزال بلا فكّ (libVLC/mpvKt)؛ MIME فقط يجعل الفشل مفهومًا.

### بحث المشاريع المفتوحة (خلاصة)
- **[VParser](https://github.com/yixia/VParser)** (2013): نفس الفكرة (حقن JS + اعتراض الردود)
  لكنه مهجور ولا يعرف MSE ولا HLS الحديث؛ أُخذت منه فكرة الحقن المبكر فقط.
- **[Android-WebCast](https://github.com/warren-bank/Android-WebCast)** (GPL-2.0، Java):
  مرجع لتصميم "التقاط ← عرض المصادر ← مشغل خارجي"، ولم يُقتبس كود (رخصته تختلف).
- **[media3 customization](https://developer.android.com/media/media3/exoplayer/customization)**
  و`DefaultRenderersFactory` — المصدر الرسمي لإعدادات المشغل أعلاه.
- **[androidx.webkit](https://developer.android.com/jetpack/androidx/releases/webkit)** — `1.15.0`
  آخر مستقر يدعم minSdk 23.
- **[libVLC](https://code.videolan.org/videolan/vlc-android)** (LGPL-2.1) و
  **[mpvKt](https://github.com/abdallahmehiz/mpvKt)** (Apache-2.0): خيارا المحرك الاحتياطي، مؤجَّلان.

### v2.8.2 — استخراج عام من بيانات الصفحة (لا قواعد لكل موقع)
- `MediaProbe.harvest` (يُستدعى عبر `window.__novaHarvest` وفي كل مسح دوري): يقرأ نص كل `<script>`
  (حتى 40) باحثًا عن روابط وسائط بأي شكل (`https`, `//`, `/`)، ويفكّ `\/` و`&amp;`، ويرفع كل
  `iframe/embed/object` إلى `MediaBridge.embed`.
- `PageMediaScan` (نقي): استخراج روابط الوسائط والإطارات من HTML أي صفحة، وتجاهل المقاطع والترجمات والإعلانات.
- `EmbedMediaScanner` + `HttpPageFetch`: يجلب حتى 4 صفحات مشغّل مدمجة بهيدرز الصفحة وكوكيز
  كل مضيف (حد 512KB، نص فقط؛ رد `video/*` يعني أنه البث نفسه)، ويتابع مستوى تداخل واحدًا،
  ويضيف النتيجة بـ Referer صفحة الإطار — لذلك يعمل «السيرفر الثاني» بلا نقر.
- حدّ التكلفة: يعمل فقط بعد انتهاء الصفحة و3 ثوانٍ، وفقط إذا لم يُعثر على بث.

### v2.8.1 — 5xx بلا جسم يُعاد تلقائيًا
- `AutoRetry.shouldRetryHttp`: 5xx تُعاد مرتين (500ms ثم 1500ms) قبل شاشة الخطأ، و4xx لا تُعاد.

### v2.8.13 — خفض الإضاءة، متابعة داخل الصفحة، ووقت المشغل
- **خفض الإضاءة:** `data/Settings.dimPercent` (0..90، يُقصّ عند القراءة) وطبقة `ui/DimOverlay`
  سوداء غير قابلة للتركيز أو اللمس فوق كل سطح: مشغل Media3، صفحة WebView أثناء تشغيل فيديو،
  وقناة البث. المشغل يعرض «الإضاءة» كأول صف في ترس الإعدادات عبر `ui/DimDialog` (SeekBar
  بخطوة 5 وأرقام لاتينية)، والصفحة لها زر مماثل في شريط تحكمها، والقناة صف في
  `ChannelOverlayPanel` محفوظ مع `OverlaySettings`/`OverlayPrefs`. مشغل الصفحة لا يُعتم إلا
  عندما يؤكد الاستطلاع أن فيديو الصفحة يعمل، وتختفي الطبقة فوق أي قائمة.
- **متابعة مشاهدة داخل الصفحة:** `PageVideoJs.progress()` يعيد حالة الفيديو المختار
  (`currentTime`/`duration`/العنوان)، و`PageVideoJs.seekTo(ms)` يحرّكه إلى موضع الحفظ. `MainActivity`
  يستطلع كل 5 ثوانٍ (كل ثانيتين أثناء التشغيل) ويسجّل `WatchEntry` بـ `page = true` بين 10
  ثوانٍ و30 ثانية قبل النهاية، ويحذفه عند النهاية/البث الحي/غياب المدة. صف الصفحة يُفتح في
  المتصفح أولًا ثم يُحقن `seekTo` بعد اكتمال التحميل (حتى 20 ثانية). القواعد النقية في
  `data/PageWatch` مع اختبارات.
- **وقت المشغل:** أخفى `PlayerActivity` عدّادي media3 (`exo_position`/`exo_duration`) ويرسم
  `timeLabel` في الوسط قرب الأسفل، `mm:ss / mm:ss` أو `h:mm:ss`، بأرقام غربية عبر
  `PlayerTimeLabel` (نقي ومختبَر). يتحدّث كل 500ms مع ظهور المتحكم، ويختفي معه ومع البث المباشر.
- `SettingsStore` أصبحت عملية واحدة مشتركة بين المتصفح والمشغل، فتغيير الإضاءة في المشغل يظهر
  في صفحة المتصفح فورًا دون إعادة تشغيل.
