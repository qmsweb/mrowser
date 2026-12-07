# قناة «نيللي وشريهان» — بثّ حلقات من كيو دراما

قناة في قسم القنوات تعرض الحلقات الثلاثين بالترتيب، بثًّا متواصلًا بلا تحكّم (مثل بقية القنوات).

- الملف: `catalog/channels/nelly.json` — 30 حلقة متتالية من `00:00:00`، الدورة الكلية 12:28:56،
  تتكرر بلا نهاية: الجدول دورة متصلة لا يوم ثابت، و`ChannelLive` يحسب الموضع من مجموع الأطوال.
- السطر في `catalog/channels.json`: المعرّف `nelly`. شعار المشغّل هو **الغلاف نفسه**
  (`catalog/covers/nelly.png`) — بطاقة JASSIM والكلمة معًا — كي يطابق ما يراه المشاهد في
  بطاقة القناة خارج المشغّل؛ في أعلى اليمين، عرض 160dp. الكلمة المفردة ما زالت في
  `catalog/logos/nelly.png` إن أُريد الرجوع إليها.
- **الرابط في الملف صفحة مشغّل لا بثّ**: `https://liiivideo.com/embed-<code>.html`، وهو المشغّل
  الذي يضعه كيو دراما في صفحة كل حلقة (`hd.q-drama.com/watch.php?vid=<vid>` ←
  `embed.php?vid=<vid>` ← إطار liiivideo). الروابط الموقّعة تنتهي صلاحيتها، فلا تصلح أن تُكتب
  في ملف.

## من أين جاءت الروابط (لإعادة توليدها)

أي صفحة حلقة من المسلسل تحمل قائمة `watch.php?vid=…` لكل الحلقات بالترتيب. لكل `vid`: يُقرأ
`embed.php?vid=<vid>` فيُستخرج منه رابط liiivideo، ثم تُقرأ صفحة liiivideo.

| الحلقة | vid في كيو دراما | embed في liiivideo |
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

## كيف يُشغَّل رابط صفحة مشغّل

`LiiiLink` (stream/) يقرأ HTML الصفحة: إعداد المشغّل موضوع في كتلة مضغوطة
`eval(function(p,a,c,k,e,d){…})` والرابط فيها مقطّع إلى كلمات قاموس (`a://1j.1i.1h/…`)، فلا بد
من فكّها أولًا (`LiiiLink.unpack`)، ثم يُؤخذ `hls2:` وإن غاب `file:`.

`ChannelActivity` يجلبه في الخلفية عبر `ChannelFetcher` (ترويسة `NOVA-Browser` كافية — الصفحة لا
تشترط Referer ولا User-Agent لمتصفح)، ويشغّل الـ manifest، ثم يعيد قراءة موضع البث من الساعة لأن
الجلب استغرق ثانية. الرابط الموقّع يُحفظ لكل حلقة في الجلسة، ويُمسح عند خطأ المشغّل.

- **الرمز يُصدر مع كل تحميل صفحة**: `?t=<hash>&s=<issue>&e=43200&…`. المسار وحده بلا استعلام
  يردّ `403`، وحذف `s/e/v/i/sp` يردّ `403` أيضًا — أي أن الرمز يوقّع الاستعلام كله. لهذا لا
  يُخزَّن الرابط، وتُقرأ الصفحة عند كل تشغيل.
- الملفات على مضيف متغيّر (`storeN…visitmycityfor365days.cc`): لا يشترط Referer، فالترويسات التي
  يرسلها `LiiiLink.requestHeaders()` تُضاف فقط حين جاء البثّ من صفحة مشغّل.
- عند رفض الـ manifest تُعاد قراءة الصفحة مرة واحدة (`reResolved`)، ثم ينتقل المشغّل إلى `pageMode`
  ويعرض الإطار نفسه في WebView.

## المسار الثاني: الصفحة تلعب بنفسها

`2004` و`3002` (رفض أو ردّ ليس manifest) تعني أن الرابط مات في الطريق. عندها `pageMode`: يفتح
الإطار داخل WebView فوق صورة القناة، بصوت، ويحرّك `<video>` إلى موضع البثّ عبر JavaScript كل
ثانيتين حتى يستقر. عيوبه: قد تظهر إعلانات liiivideo، والانتقال بين الحلقات يعيد تحميل الصفحة.

الصفحة تحاول أحيانًا فتح تطبيق (`intent://`, `market://`) عبر إعلان، فيظهر منتقي «فتح باستخدام»
فوق القناة. لذلك كل `WebView` داخل القناة ترفض أي انتقال بغير http/https، وتمنع النوافذ الثانوية.

## ملاحظة تحقّق

من VPS (سنغافورة) نجح جلب صفحات liiivideo وكل الـ manifests الثلاثين (`200` و`#EXTM3U`) وجلب مقطع
`.ts`، فلا حجب IP كما عند دايلي موشن. التشغيل الفعلي على التلفاز يبقى ما يُختبر بالنظر.
