# قناة «نيللي وشريهان» — بثّ حلقات من كيو دراما

قناة في قسم القنوات تعرض الحلقات الثلاثين بالترتيب، بثًّا متواصلًا بلا تحكّم (مثل بقية القنوات).

- الملف: `catalog/channels/nelly.json` — 30 حلقة متتالية من `00:00:00`، الدورة الكلية 12:28:56،
  تتكرر بلا نهاية: الجدول دورة متصلة لا يوم ثابت، و`ChannelLive` يحسب الموضع من مجموع الأطوال.
- السطر في `catalog/channels.json`: المعرّف `nelly`. شعار المشغّل هو **الغلاف نفسه**
  (`catalog/covers/nelly-2026-12.png`) — بطاقة JASSIM والكلمة معًا — كي يطابق ما يراه المشاهد في
  بطاقة القناة خارج المشغّل؛ في أعلى اليمين، عرض 96dp. الكلمة المفردة ما زالت في
  `catalog/logos/nelly-2026-12.png` إن أُريد الرجوع إليها.
- **الرابط في الملف صفحة التشغيل نفسها**: `https://hd.q-drama.com/play.php?vid=<vid>`.
  التطبيق يقرأ الصفحة في الخلفية، يأخذ منها قائمة السيرفرات البديلة، ويجرّبها بالترتيب حتى يجد
  رابط بثّ يعمل، ثم يشغّله في المشغّل الأصلي. المشاهد لا يرى الصفحة ولا إعلاناتها في هذا المسار.
  الروابط الموقّعة تنتهي صلاحيتها، فلا تصلح أن تُكتب في الملف.

## من أين جاءت الروابط (لإعادة توليدها)

أي صفحة حلقة من المسلسل تحمل قائمة `watch.php?vid=…` لكل الحلقات بالترتيب. لكل `vid`: تُقرأ
صفحة `play.php?vid=<vid>` أو `watch.php?vid=<vid>` نفسها، وفيها تُقرأ قائمة `servers` ومعها
`#server-btn-0` … `#server-btn-8`.

| الحلقة | vid في كيو دراما | embed liiivideo (السيرفر الأول، تاريخيًا) |
|---|---|---|
| 1 | b6c18d4 | embed-mx9hutwvqmjh.html |
| 2 | bfc19eb | embed-b6dno3ffx6i9.html |
| 3 | 1522311 | embed-t2k0fsrnr762.html |
| 4 | e2fc59c | embed-5vm77w1gl0fk.html |
| 5 | f4cccb7 | embed-ixemdel73wti.html |
| 6 | 123cb5d | embed-f8duw4nlycpe.html |
| 7 | 20d1d3f | embed-86778xxdf6du.html |
| 8 | 4c35e14 | embed-036qw2swysu8.html |
| 9 | f921fef | embed-qph98x6l5gxc.html |
| 10 | 3e677ec | embed-dcj31mez9vx2.html |
| 11 | efbdca9 | embed-s5kgn9i6vtvv.html |
| 12 | 3aa6a10 | embed-dbyil0odna05.html |
| 13 | 3ecb25f | embed-cqe7qyb7tsm4.html |
| 14 | 9fe7c1e | embed-mchpy6ip9pkz.html |
| 15 | 1f90590 | embed-hphm8fp3jzp9.html |
| 16 | a4c5a2e | embed-c9v5eox4h8ge.html |
| 17 | 6b5fb9b | embed-ngbs09p16wse.html |
| 18 | 49d72fa | embed-106xmc7qiwor.html |
| 19 | 61800a0 | embed-9hdm4zkup3gj.html |
| 20 | 074713b | embed-rz50dj1x9f4y.html |
| 21 | ffea7b4 | embed-f98lxeyt84ku.html |
| 22 | 2a6204e | embed-sqetll0hbulx.html |
| 23 | 0165682 | embed-n1ew4wzv2i8d.html |
| 24 | 5c4bbd2 | embed-cgyswscz7uo2.html |
| 25 | 7a0ca2d | embed-qh26ji4xo3w4.html |
| 26 | 9bd8190 | embed-u8xxctxjo3l8.html |
| 27 | eee2539 | embed-9v9meeu5zxb8.html |
| 28 | f7eea8b | embed-d28ptlzeijzs.html |
| 29 | 650cedb | embed-51w2tjn4lg33.html |
| 30 | 3aa4294 | embed-hjmac3yhf058.html |

أطوال الحلقات مأخوذة من `duration` في إعداد Playerjs داخل صفحة كل حلقة.

## كيف يستخرج التطبيق البثّ

`ServerPageLink` (stream/) يقرأ صفحة كيو دراما: قائمة السيرفرات مكتوبة في
`var servers = ["<iframe src=…>", …]`، أحيانًا بشرطات مهرّبة (`https:\/\/…`) وإطارات نسبية.
يفكّها كـ JSON أولًا ثم يعود إلى قراءة `src` نصيًا إن لم تكن JSON صالحة، ويحوّل كل مسار نسبي إلى
مطلق، ويزيل التكرار ويقبل http/https فقط. صفحة `watch.php` قد تحمل إطارات `<iframe src=…>`
مباشرة بلا مصفوفة، فتُقرأ كذلك.

`ChannelActivity` يجلب صفحة التشغيل في الخلفية عبر `ChannelFetcher.fetchPage` (User-Agent
لمتصفح سطح مكتب و`Referer: https://hd.q-drama.com/`)، ثم يجرّب كل سيرفر بالترتيب بمهلة قصيرة
(نحو 4 ثوانٍ): يجلب صفحته ويكلّف `LiiiLink`/`ServerPageLink` باستخراج رابط البثّ. أول رابط ينجح
يُشغَّل في المشغّل الأصلي، ويُحفظ لكل حلقة في الجلسة، ويُعاد قراءة موضع البثّ من الساعة بعد
الجلب. عند خطأ المشغّل يُمسح المحفوظ ويُعاد الاستخراج مرة واحدة (`reResolved`)، ثم ينتقل المشغّل
إلى `pageMode`.

الاستخراج النقي يعرف اليوم هذه المضيفين:

| المضيف | كيف يُستخرج البثّ |
|---|---|
| liiivideo.com | كتلة Playerjs مضغوطة، ثم `hls2:` أو `file:` |
| vidmoly.biz | إعداد JWPlayer عادي `sources: [{ file: …m3u8 }]` |
| anafast.org | إعداد JWPlayer عادي `file:` إلى m3u8 |
| mp4plus.org | إعداد JWPlayer عادي `file:` إلى mp4 |

وهذه تحتاج تشغيل JavaScript داخل الصفحة لصنع الرابط، فتبقى صفحة فقط (page-only) حتى يُضاف
استخراج لها: `abyssplayer.com`، و`vidspeeds.org`، و`vidoba.org`، و`uqload.vc`.

**مسار vidara (`vidara.to/e/<filecode>`)** أُضيف في 2.8.15: صفحته لا تكتب الرابط في HTML، بل
يرسل مشغّلها `POST https://vidara.to/api/stream` بجسم
`{"filecode":"<آخر مقطع في المسار>","device":"web","codecs":["h265","av1"]}` وترويسات
`Content-Type: application/json` و`Referer`/`Origin` لموقع vidara وUser-Agent سطح مكتب، فيردّ
JSON فيه `streaming_url` — master HLS موقّع برمز مربوط بعنوان IP للجهاز، فلا يُخزَّن أبدًا.
`VidaraLink` (stream/) نقي: يميّز صفحة المشغّل، ويأخذ الـfilecode، ويقرأ `streaming_url` إن كان
http(s) وmanifest (`.m3u8` في المسار أو الاستعلام)؛ و`ChannelFetcher.postJson` ينفّذ الطلب بمهلة
السيرفر القصيرة، وفشله يعني السيرفر التالي فقط. ولأن `liiivideo.com` محجوب على شبكة المشاهد
ويكلّف مهلة كاملة، تُؤخَّر مرشّحاته إلى آخر القائمة مع بقاء ترتيب الباقي كما في الصفحة.

- **الرمز يُصدر مع كل تحميل صفحة**: `?t=<hash>&s=<issue>&e=43200&…`. المسار وحده بلا استعلام
  يردّ `403`، وحذف `s/e/v/i/sp` يردّ `403` أيضًا — أي أن الرمز يوقّع الاستعلام كله. لهذا لا
  يُخزَّن الرابط، وتُقرأ الصفحة عند كل تشغيل.
- الملفات على مضيف متغيّر (`storeN…visitmycityfor365days.cc`): لا يشترط Referer دائمًا، لكن
  الترويسات التي يرسلها `LiiiLink.requestHeaders()` أو ترويسات صفحة السيرفر تُضاف حين جاء البثّ
  من صفحة مشغّل.
- **الشاشة تقول ما يجري**: أثناء الاستخراج يظهر سطر التحميل، وعند التشغيل من مصدر مستخرج يُذكر
  المضيف مرة واحدة (`المصدر: vidmoly.biz`). إن فشل كل شيء يبقى نصّ الخطأ وزر إعادة المحاولة.

## المسار الثاني: الصفحة تلعب بنفسها

`2004` و`3002` (رفض أو ردّ ليس manifest) تعني أن الرابط مات في الطريق. عندها `pageMode`: يفتح
صفحة التشغيل داخل WebView فوق صورة القناة، بصوت، ويحرّك `<video>` إلى موضع البثّ عبر JavaScript
كل ثانيتين حتى يستقر.

لأن أول سيرفر هو liiivideo المحجوب عند بعض الشبكات، يضغط السكربت على `#server-btn-1` ثم
`#server-btn-2` … حتى `#server-btn-8` (يتخطى `#server-btn-0`) بفاصل نحو 3.5 ثانية، ويتوقف بمجرد
وجود `<video>` بـ `readyState >= 2`. عيب هذا المسار أنه قد تظهر إعلانات المضيف، والانتقال بين
الحلقات يعيد تحميل الصفحة. والسكربت لا يستطيع رؤية `<video>` داخل iframe من نطاق آخر، لذا عند
الحجب قد يكمل السيرفرات حتى آخرها بدل أن يتوقف عند أول صورة تعمل.

الصفحة تحاول أحيانًا فتح تطبيق (`intent://`, `market://`) عبر إعلان، فيظهر منتقي «فتح باستخدام»
فوق القناة. لذلك كل `WebView` داخل القناة ترفض أي انتقال بغير http/https، وتمنع النوافذ الثانوية.

## ملاحظة تحقّق

من VPS (سنغافورة) نجح جلب صفحة `play.php` وقائمة السيرفرات التسعة، وجلب صفحات liiivideo وvidmoly
وanafast وmp4plus وكل الـ manifests (`200` و`#EXTM3U`) وجلب مقطع `.ts`. على شبكة المشاهد كان
`hd.q-drama.com` متاحًا و`liiivideo.com` محجوبًا، ولهذا توجد السيرفرات البديلة. التشغيل الفعلي
على التلفاز يبقى ما يُختبر بالنظر.
