package com.nova.browser.remote

/**
 * The small page a phone opens after scanning the TV's QR. It is served raw from the LAN
 * server, so it carries its own mobile-first styling instead of any Android resource.
 */
object PairingPage {

    private const val STYLE = """
        :root{color-scheme:dark}
        *{box-sizing:border-box}
        body{margin:0;min-height:100vh;background:#0D0D10;color:#F4F4F6;
             font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif;
             display:flex;align-items:center;justify-content:center;padding:20px}
        main{width:100%;max-width:520px;background:#18181D;border:1px solid #2A2A32;
             border-radius:20px;padding:24px}
        h1{margin:0 0 8px;font-size:24px;line-height:1.3}
        p{margin:0 0 18px;color:#9CA3AF;font-size:15px;line-height:1.6}
        form{margin:0}
        input[type=url]{width:100%;min-height:54px;padding:14px 16px;border-radius:14px;
             border:2px solid #2A2A32;background:#0D0D10;color:#F4F4F6;font-size:17px;
             outline:none}
        input[type=url]:focus{border-color:#FF5A36;background:#111115}
        button{display:block;width:100%;min-height:54px;margin-top:14px;padding:0 20px;
             border:0;border-radius:14px;background:#FF5A36;color:#0D0D10;
             font-size:18px;font-weight:700;cursor:pointer}
        button:active{background:#E04826}
        .note{margin:16px 0 0;font-size:14px;color:#9CA3AF;line-height:1.6}
        h2{margin:26px 0 12px;font-size:16px;color:#9CA3AF;font-weight:600}
        .favs{display:grid;gap:10px}
        .favs form{margin:0}
        .favs button{margin:0;min-height:50px;background:#222229;color:#F4F4F6;
             border:1px solid #2A2A32;font-size:16px;font-weight:500;text-align:start;
             overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
        .favs button:active{background:#2A2A32}
        footer{margin-top:24px;color:#9CA3AF;font-size:13px;text-align:center;
             direction:ltr;unicode-bidi:plaintext}
        a{display:flex;align-items:center;justify-content:center;min-height:54px;
          margin-top:16px;border-radius:14px;background:#222229;color:#F4F4F6;
          font-size:17px;text-decoration:none}
        .sent{margin:0 0 4px;font-size:30px;line-height:1.3;color:#F4F4F6}
        .failed{color:#FF5A36}
    """

    fun page(address: String, favorites: List<Pair<String, String>>): String {
        val favs = if (favorites.isEmpty()) "" else buildString {
            append("<h2>مواقعك المحفوظة</h2><div class=\"favs\">")
            favorites.forEach { (title, url) ->
                append("<form method=\"post\" action=\"/send\">")
                append("<input type=\"hidden\" name=\"url\" value=\"").append(esc(url)).append("\">")
                append("<button type=\"submit\">").append(esc(title.ifBlank { url })).append("</button>")
                append("</form>")
            }
            append("</div>")
        }
        return pageShell(
            title = "NOVA — أرسل رابطًا إلى التلفاز",
            body = """
                <h1>أرسل رابطًا إلى التلفاز</h1>
                <p>افتح أي موقع أو فيديو على الشاشة الكبيرة.</p>
                <form method="post" action="/send" novalidate>
                    <input type="url" name="url" inputmode="url" autofocus
                           placeholder="ألصق الرابط هنا" autocomplete="off"
                           autocapitalize="off" spellcheck="false">
                    <button type="submit">افتح على التلفاز</button>
                </form>
                <p class="note">روابط الفيديو والبث تُشغَّل في المشغّل مباشرة.</p>
                $favs
                <footer>يعمل على ${esc(address)}</footer>
            """
        )
    }

    fun sent(ok: Boolean): String = pageShell(
        title = if (ok) "تم الإرسال" else "لم يتم الإرسال",
        body = """
            <p class="sent${if (ok) "" else " failed"}">${
                if (ok) "تم الإرسال ✓" else "تعذّر إرسال الرابط"
            }</p>
            <a href="/">إرسال رابط آخر</a>
        """
    )

    private fun pageShell(title: String, body: String): String = """
        <!doctype html>
        <html lang="ar" dir="rtl">
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <meta name="theme-color" content="#0D0D10">
            <title>${esc(title)}</title>
            <style>$STYLE</style>
        </head>
        <body><main>$body</main></body>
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
}
