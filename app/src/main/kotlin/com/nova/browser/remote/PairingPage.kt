package com.nova.browser.remote

/**
 * The small page a phone opens after scanning the TV's QR. It is served raw from the LAN
 * server, so it carries its own mobile-first styling instead of any Android resource; its font
 * and logo come from the APK's `assets/pairing/` through [RemoteServer]'s `/a/` route.
 *
 * The phone only sends the address; the TV does the work. A page link is opened in the WebView,
 * where [com.nova.browser.stream.StreamSniffer] extracts the stream on its own and the player
 * takes over, so the page promises extraction rather than a second step on the phone. The
 * "recent" chips live in the phone's localStorage and are built by the page's own script.
 */
object PairingPage {

    private const val STYLE = """
        @font-face{font-family:NovaText;font-style:normal;font-weight:400;font-display:swap;
          src:url(/a/ar-400.woff2) format('woff2');
          unicode-range:U+0600-06FF,U+0750-077F,U+0870-0891,U+0897-08E1,U+08E3-08FF,U+200C-200E,U+2010-2011,U+204F,U+2E41,U+FB50-FDFF,U+FE70-FE74,U+FE76-FEFC}
        @font-face{font-family:NovaText;font-style:normal;font-weight:400;font-display:swap;
          src:url(/a/lat-400.woff2) format('woff2');
          unicode-range:U+0000-00FF,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+2000-206F,U+20AC,U+2122,U+2191,U+2193,U+2212,U+2215,U+FEFF,U+FFFD}
        @font-face{font-family:NovaText;font-style:normal;font-weight:600;font-display:swap;
          src:url(/a/ar-600.woff2) format('woff2');
          unicode-range:U+0600-06FF,U+0750-077F,U+0870-0891,U+0897-08E1,U+08E3-08FF,U+200C-200E,U+2010-2011,U+204F,U+2E41,U+FB50-FDFF,U+FE70-FE74,U+FE76-FEFC}
        @font-face{font-family:NovaText;font-style:normal;font-weight:600;font-display:swap;
          src:url(/a/lat-600.woff2) format('woff2');
          unicode-range:U+0000-00FF,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+2000-206F,U+20AC,U+2122,U+2191,U+2193,U+2212,U+2215,U+FEFF,U+FFFD}

        :root{
          --bg:#0B0B0E;--card:#17171C;--line:#292930;--fill:#212127;
          --text:#F4F4F6;--dim:#9AA1AB;--mute:#6E7580;
          --accent:#FF5A36;--accent-press:#E04826;
        }
        *{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
        [hidden]{display:none!important}
        html,body{margin:0}
        body{
          min-height:100vh;min-height:100dvh;background:var(--bg);color:var(--text);
          font-family:NovaText,-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Arial,sans-serif;
          font-size:16px;line-height:1.6;
          padding:calc(env(safe-area-inset-top) + 20px) calc(env(safe-area-inset-right) + 16px)
                  calc(env(safe-area-inset-bottom) + 24px) calc(env(safe-area-inset-left) + 16px);
        }
        body::before{
          content:"";position:fixed;inset:0;pointer-events:none;z-index:0;
          background:radial-gradient(120% 55% at 50% -8%,rgba(255,90,54,.17),rgba(255,90,54,0) 62%);
        }
        main{position:relative;z-index:1;width:100%;max-width:520px;margin:0 auto}
        .top{display:flex;align-items:center;justify-content:space-between;margin:0 0 24px}
        .logo{height:19px;width:auto;display:block;font-weight:600;font-size:18px;letter-spacing:.14em}
        .top span{font-size:11.5px;color:var(--mute)}
        h1{margin:0 0 10px;font-size:clamp(22px,6.4vw,29px);line-height:1.32;font-weight:600}
        .lead{margin:0 0 18px;color:var(--dim);font-size:14.5px;line-height:1.65}
        .lead em{font-style:normal;color:var(--text);font-weight:600}
        .steps{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin:0 0 20px}
        .step{background:var(--card);border:1px solid var(--line);border-radius:14px;
              padding:11px 8px 12px;text-align:center}
        .step i{display:grid;place-items:center;width:22px;height:22px;margin:0 auto 7px;
                border-radius:50%;background:rgba(255,90,54,.16);color:var(--accent);
                font-style:normal;font-size:12px;font-weight:600}
        .step b{display:block;font-size:12.5px;font-weight:600;line-height:1.35}
        .step s{display:block;margin-top:2px;font-size:11px;color:var(--mute);
                text-decoration:none;line-height:1.35}
        .card{background:var(--card);border:1px solid var(--line);border-radius:20px;padding:14px}
        .field{position:relative}
        .field .link{position:absolute;inset-inline-start:15px;top:50%;transform:translateY(-50%);
                     color:var(--mute);display:grid;place-items:center;pointer-events:none}
        .field input{
          width:100%;min-height:56px;padding:15px 44px;border-radius:14px;
          border:1.5px solid var(--line);background:#0B0B0E;color:var(--text);
          font-family:inherit;font-size:16px;line-height:1.4;outline:none;
          transition:border-color .15s,background .15s;-webkit-appearance:none;appearance:none;
        }
        .field input::placeholder{color:#5F656F}
        .field input:focus{border-color:var(--accent);background:#101014}
        .clear{
          position:absolute;inset-inline-end:7px;top:50%;transform:translateY(-50%);
          width:36px;height:36px;border:0;border-radius:50%;background:transparent;color:var(--dim);
          font-size:19px;line-height:1;display:none;place-items:center;cursor:pointer;
        }
        .field[data-filled="1"] .clear{display:grid}
        .clear:active{background:var(--fill);color:var(--text)}
        button.primary{
          display:flex;align-items:center;justify-content:center;gap:9px;
          width:100%;min-height:56px;margin-top:10px;padding:0 20px;border:0;border-radius:14px;
          background:var(--accent);color:#0B0B0E;font-family:inherit;font-size:17px;font-weight:600;
          cursor:pointer;transition:transform .08s,background .15s;
        }
        button.primary:active{background:var(--accent-press);transform:scale(.99)}
        button.primary[disabled]{background:#7A2E1D;cursor:default}
        .spinner{width:17px;height:17px;border-radius:50%;border:2.5px solid rgba(11,11,14,.35);
                 border-top-color:#0B0B0E;animation:spin .7s linear infinite;display:none}
        button.primary[disabled] .spinner{display:block}
        @keyframes spin{to{transform:rotate(360deg)}}
        .hint{margin:11px 3px 0;font-size:12.5px;color:var(--mute);line-height:1.6}
        .hint.bad{color:#FFB9A3}
        h2{display:flex;align-items:baseline;gap:8px;margin:26px 3px 11px;
           font-size:13px;font-weight:600;color:var(--dim)}
        h2 small{font-weight:400;font-size:11.5px;color:var(--mute)}
        .chips{display:flex;flex-wrap:wrap;gap:8px}
        .chips form{margin:0;min-width:0;max-width:100%}
        .chip{max-width:100%;min-height:44px;padding:0 15px;border-radius:12px;border:1px solid var(--line);
              background:var(--fill);color:var(--text);font-family:inherit;font-size:14px;cursor:pointer;
              white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
        .chip:active{background:var(--line)}
        .rows{display:grid;gap:8px}
        .rows form{margin:0}
        .row{display:flex;align-items:center;gap:12px;width:100%;min-height:62px;padding:10px 14px;
             border-radius:15px;border:1px solid var(--line);background:var(--card);
             color:var(--text);font-family:inherit;text-align:start;cursor:pointer}
        .row:active{background:var(--fill)}
        .row .ico{width:36px;height:36px;border-radius:11px;background:#0B0B0E;border:1px solid var(--line);
                  display:grid;place-items:center;flex:0 0 auto;color:var(--dim)}
        .row .txt{min-width:0;flex:1}
        .row .t{display:block;font-size:15px;font-weight:600;overflow:hidden;
                text-overflow:ellipsis;white-space:nowrap}
        .row .u{display:block;margin-top:1px;font-size:11.5px;color:var(--mute);direction:ltr;
                text-align:start;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
        .row .go{color:var(--mute);flex:0 0 auto;display:grid;place-items:center}
        footer{margin:26px 0 0;text-align:center;color:var(--mute);font-size:11.5px;line-height:1.9}
        footer code{font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:11.5px;
                    color:var(--dim);direction:ltr;display:inline-block;unicode-bidi:isolate}
        .sent-wrap{min-height:calc(100vh - 140px);min-height:calc(100dvh - 140px);
                   display:flex;flex-direction:column;justify-content:center;padding-bottom:10px}
        .done{text-align:center;padding:6px 4px}
        .badge{width:76px;height:76px;margin:0 auto 20px;border-radius:50%;display:grid;place-items:center;
               background:rgba(255,90,54,.12);border:1px solid rgba(255,90,54,.34);color:var(--accent)}
        .badge svg{width:36px;height:36px}
        .done h1{font-size:25px;margin:0 0 9px}
        .done p{margin:0;color:var(--dim);font-size:14.5px;line-height:1.7}
        .done p b{color:var(--text);font-weight:600}
        .done .src{margin:16px 0 0;font-size:12.5px;color:var(--mute);direction:ltr;
                   display:inline-block;unicode-bidi:isolate}
        a.again{display:flex;align-items:center;justify-content:center;min-height:56px;margin-top:22px;
                border-radius:14px;background:var(--fill);border:1px solid var(--line);
                color:var(--text);font-size:16px;font-weight:600;text-decoration:none}
        a.again:active{background:var(--line)}
        @media (max-width:356px){
          .steps{grid-template-columns:1fr;gap:6px}
          .step{display:flex;align-items:center;gap:10px;padding:9px 12px;text-align:start}
          .step i{margin:0;flex:0 0 auto}
          .step b{font-size:13px}
          .step s{margin:0 0 0 auto;flex:0 0 auto;font-size:11px}
        }
    """

    /**
     * Progressive enhancement only: submitting works without it. It remembers the last six links
     * on the phone, offers them as chips and swaps the button for a busy state so one tap cannot
     * post twice. Every step is guarded — a locked-down browser must not break the form.
     */
    private const val SCRIPT = """
        (function () {
          try {
            var KEY = 'nova.recent';
            var form = document.getElementById('send');
            var input = document.getElementById('url');
            var field = document.getElementById('field');
            var go = document.getElementById('go');
            var label = document.getElementById('goLabel');
            var hint = document.getElementById('hint');
            var clear = document.getElementById('clear');
            var recent = document.getElementById('recent');
            var recentWrap = document.getElementById('recentWrap');
            if (!form || !input) return;

            function read() {
              try {
                var raw = localStorage.getItem(KEY);
                var list = raw ? JSON.parse(raw) : [];
                return list && list.length ? list : [];
              } catch (e) { return []; }
            }
            function write(list) {
              try { localStorage.setItem(KEY, JSON.stringify(list.slice(0, 6))); } catch (e) {}
            }
            function name(url) {
              try {
                var host = url.replace(/^https?:\/\//i, '').split(/[\/?#]/)[0];
                return host.replace(/^www\./i, '') || url;
              } catch (e) { return url; }
            }
            function chip(url) {
              var wrap = document.createElement('form');
              wrap.method = 'post';
              wrap.action = '/send';
              var hidden = document.createElement('input');
              hidden.type = 'hidden';
              hidden.name = 'url';
              hidden.value = url;
              wrap.appendChild(hidden);
              var button = document.createElement('button');
              button.type = 'submit';
              button.className = 'chip';
              button.textContent = name(url);
              wrap.appendChild(button);
              return wrap;
            }
            function render() {
              if (!recent || !recentWrap) return;
              var list = read();
              while (recent.firstChild) recent.removeChild(recent.firstChild);
              for (var i = 0; i < list.length; i++) {
                try { recent.appendChild(chip(String(list[i]))); } catch (e) {}
              }
              recentWrap.hidden = recent.childNodes.length === 0;
            }
            function filled() { field.setAttribute('data-filled', input.value ? '1' : '0'); }
            input.addEventListener('input', filled);
            if (clear) {
              clear.addEventListener('click', function () {
                input.value = '';
                filled();
                try { input.focus(); } catch (e) {}
              });
            }
            form.addEventListener('submit', function (event) {
              var value = input.value.trim();
              if (!value) {
                event.preventDefault();
                if (hint) {
                  hint.textContent = 'ألصق رابط الصفحة أو الفيديو أولًا.';
                  hint.className = 'hint bad';
                }
                try { input.focus(); } catch (e) {}
                return;
              }
              try {
                var list = read().filter(function (u) { return String(u) !== value; });
                list.unshift(value);
                write(list);
              } catch (e) {}
              // The answer is a redirect, so the button only has to stay busy until it lands.
              go.disabled = true;
              if (label) label.textContent = 'جارٍ الإرسال…';
            });
            render();
            filled();
          } catch (e) {}
        })();
    """

    /** The phone's landing page: what happens, one field, the recent chips and the saved sites. */
    fun page(address: String, favorites: List<Pair<String, String>>): String {
        val favs = if (favorites.isEmpty()) "" else buildString {
            append("<h2>مواقعك المحفوظة</h2><div class=\"rows\">")
            favorites.forEach { (title, url) ->
                append("<form method=\"post\" action=\"/send\">")
                append("<input type=\"hidden\" name=\"url\" value=\"").append(esc(url)).append("\">")
                append("<button class=\"row\" type=\"submit\">")
                append("<span class=\"ico\">").append(GLOBE).append("</span>")
                append("<span class=\"txt\"><span class=\"t\">")
                append(esc(title.ifBlank { url }))
                append("</span><span class=\"u\">").append(esc(url)).append("</span></span>")
                append("<span class=\"go\">").append(CHEVRON).append("</span>")
                append("</button></form>")
            }
            append("</div>")
        }
        return pageShell(
            title = "NOVA — أرسل رابطًا إلى التلفاز",
            body = """
                <div class="top">$LOGO<span>من الهاتف إلى التلفاز</span></div>
                <h1>ألصق الرابط، ويعمل الفيديو على التلفاز</h1>
                <p class="lead">روابط صفحات المشاهدة أو ملفات الفيديو أو البث —
                    <em>يستخرج NOVA الفيديو من الصفحة تلقائيًا</em> ويفتحه في المشغّل.</p>
                <div class="steps">
                    <div class="step"><i>١</i><b>الصق الرابط</b><s>من أي تطبيق</s></div>
                    <div class="step"><i>٢</i><b>نستخرج الفيديو</b><s>HLS · DASH · MP4</s></div>
                    <div class="step"><i>٣</i><b>يعمل على التلفاز</b><s>خلال ثوانٍ</s></div>
                </div>
                <div class="card">
                    <form id="send" method="post" action="/send" novalidate>
                        <div class="field" id="field" data-filled="0">
                            <span class="link">$LINK</span>
                            <input id="url" type="url" name="url" inputmode="url" enterkeyhint="go"
                                   dir="auto" placeholder="https://…" autocomplete="off"
                                   autocapitalize="off" spellcheck="false"
                                   aria-label="رابط الصفحة أو الفيديو">
                            <button class="clear" type="button" id="clear" aria-label="مسح الرابط">&#10005;</button>
                        </div>
                        <button class="primary" type="submit" id="go">
                            <span class="spinner" aria-hidden="true"></span>
                            <span id="goLabel">افتح على التلفاز</span>
                        </button>
                    </form>
                    <p class="hint" id="hint">إن كانت الصفحة تحتاج تسجيل دخول، سجّله من التلفاز أولًا.</p>
                </div>
                <div id="recentWrap" hidden>
                    <h2>الأخيرة <small>محفوظة في هذا الهاتف</small></h2>
                    <div class="chips" id="recent"></div>
                </div>
                $favs
                <footer>الهاتف والتلفاز على الشبكة نفسها<br><code>${esc(address)}</code></footer>
            """
        )
    }

    /**
     * The confirmation. [direct] is a link that was already a media URL, so nothing has to be
     * extracted; otherwise the TV is still working the page out. [host] is what was sent.
     */
    fun sent(ok: Boolean, host: String? = null, direct: Boolean = false): String {
        val text = when {
            !ok -> "تعذّر إرسال الرابط — تأكد أنه رابط صفحة أو فيديو صحيح."
            direct -> "يفتح المشغّل الفيديو على التلفاز الآن."
            else -> "يستخرج NOVA الفيديو من الصفحة الآن، <b>ويفتحه على التلفاز خلال ثوانٍ</b>."
        }
        val src = if (ok && !host.isNullOrBlank()) "<p class=\"src\">${esc(host)}</p>" else ""
        return pageShell(
            title = if (ok) "تم الإرسال" else "لم يتم الإرسال",
            body = """
                <div class="top">$LOGO<span>من الهاتف إلى التلفاز</span></div>
                <div class="sent-wrap">
                    <div class="done">
                        <div class="badge">${if (ok) CHECK else CROSS}</div>
                        <h1>${if (ok) "تم الإرسال" else "لم يتم الإرسال"}</h1>
                        <p>$text</p>
                        $src
                    </div>
                    <a class="again" href="/">إرسال رابط آخر</a>
                    <p class="hint" style="text-align:center">لم يظهر شيء على الشاشة؟ قد تحتاج الصفحة
                        إلى تسجيل دخول أو نقر إضافي — افتحها من متصفح التلفاز.</p>
                </div>
            """
        )
    }

    private fun pageShell(title: String, body: String): String = """
        <!doctype html>
        <html lang="ar" dir="rtl">
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
            <meta name="theme-color" content="#0B0B0E">
            <title>${esc(title)}</title>
            <style>$STYLE</style>
        </head>
        <body><main>$body</main><script>$SCRIPT</script></body>
        </html>
    """.trimIndent()

    /** Everything interpolated is phone-supplied (favorites, the address), so it is escaped. */
    private fun esc(value: String): String = buildString(value.length) {
        value.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    /** The brand: `assets/pairing/logo.png`, with the word as alt text if it cannot load. */
    private const val LOGO = "<img class=\"logo\" src=\"/a/logo.png\" alt=\"NOVA\">"

    private const val LINK = "<svg width=\"17\" height=\"17\" viewBox=\"0 0 24 24\" fill=\"none\" " +
        "stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\">" +
        "<path d=\"M10 13a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-1.5 1.5\"/>" +
        "<path d=\"M14 11a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l1.5-1.5\"/></svg>"

    private const val CHEVRON = "<svg width=\"16\" height=\"16\" viewBox=\"0 0 24 24\" fill=\"none\" " +
        "stroke=\"currentColor\" stroke-width=\"2.2\" stroke-linecap=\"round\" stroke-linejoin=\"round\">" +
        "<path d=\"M15 19l-7-7 7-7\"/></svg>"

    private const val GLOBE = "<svg width=\"18\" height=\"18\" viewBox=\"0 0 24 24\" fill=\"none\" " +
        "stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\">" +
        "<circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M3 12h18M12 3c2.5 2.7 2.5 15.3 0 18" +
        "M12 3c-2.5 2.7-2.5 15.3 0 18\"/></svg>"

    private const val CHECK = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" " +
        "stroke-width=\"2.4\" stroke-linecap=\"round\" stroke-linejoin=\"round\">" +
        "<path d=\"M4 12.5l5.2 5.2L20 6.8\"/></svg>"

    private const val CROSS = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" " +
        "stroke-width=\"2.4\" stroke-linecap=\"round\" stroke-linejoin=\"round\">" +
        "<path d=\"M6 6l12 12M18 6L6 18\"/></svg>"
}
