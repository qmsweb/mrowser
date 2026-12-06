package com.nova.browser.channels

/**
 * The JavaScript half of [HiddenStreamBrowser].
 *
 * A page that keeps its manifest inside its own data — a JSON blob, a player configuration, a
 * `<video>` attribute — never puts it on the network, so request sniffing alone finds nothing. This
 * reads what the page already knows: the resources it has fetched, and any manifest or file URL
 * sitting in its markup. Hits go back through the `NovaStream` bridge.
 *
 * Written without regular expressions on purpose: the only way to keep the escaping honest in a
 * Kotlin raw string is not to need any.
 */
object StreamHarvest {

    val SCRIPT: String = """
        (function () {
          try {
            var out = [];
            try {
              performance.getEntriesByType('resource').forEach(function (e) {
                var n = e && e.name ? String(e.name) : '';
                if (n.indexOf('.m3u8') > -1 || n.indexOf('.mp4') > -1) out.push(n);
              });
            } catch (e) {}
            try {
              var html = document.documentElement.innerHTML || '';
              var stops = ' "\'<>()\n\t,;';
              ['.m3u8', '.mp4'].forEach(function (key) {
                var i = -1;
                while ((i = html.indexOf(key, i + 1)) !== -1 && out.length < 20) {
                  var start = i;
                  while (start > 0 && stops.indexOf(html.charAt(start - 1)) === -1) start--;
                  var end = i + key.length;
                  while (end < html.length && stops.indexOf(html.charAt(end)) === -1) end++;
                  var u = html.slice(start, end).split('\\u0026').join('&');
                  if (u.indexOf('http') === 0) out.push(u);
                }
              });
            } catch (e) {}
            out.slice(0, 12).forEach(function (u) {
              try { window.NovaStream.report(u); } catch (e) {}
            });
          } catch (e) {}
        })()
    """.trimIndent()
}
