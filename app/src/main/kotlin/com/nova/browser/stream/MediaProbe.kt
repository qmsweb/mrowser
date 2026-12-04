package com.nova.browser.stream

/**
 * The JavaScript half of stream detection. A page can fetch its manifest from script
 * (`hls.js`, `dash.js`, `fetch`) or hide the extension behind a query string, so the WebView's
 * resource requests alone are not enough.
 *
 * The script is self-contained and guarded by `window.__novaProbe`, so injecting it again on the
 * same document is a no-op. It reports only http(s) URLs (a `blob:`/`data:` URL is the page's own
 * memory, which the player cannot fetch) to [MediaBridge] under [BRIDGE], deduplicating inside the
 * page so a busy player does not flood the bridge. Everything is wrapped in try/catch: a broken
 * page script must never break the page.
 */
object MediaProbe {

    /** The name the bridge is installed under with `addJavascriptInterface`. */
    const val BRIDGE = "NovaMedia"

    fun script(): String = """
        (function () {
          try {
            if (window.__novaProbe) return;
            window.__novaProbe = true;

            var seen = {};
            // The marker MediaMimeType reads for a URL taken off the page's own <video>: the page
            // is playing it, so an extensionless one is a whole file, not a segment.
            var ELEMENT_HINT = 'video/x-nova-element';
            var MEDIA_URL = /\.(m3u8|mpd|mp4|m4v|webm|mkv)([?#/]|$)/i;
            var MEDIA_MIME = /(mpegurl|dash\+xml|video\/)/i;

            function report(url, mime) {
              try {
                if (!url) return;
                var u = String(url);
                if (!/^https?:\/\//i.test(u)) return;
                // Keyed by the URL *and* what it was reported as: a fetch that carried no
                // Content-Type must not shadow the later <video> report of the same URL.
                var key = u + '|' + (mime == null ? '' : String(mime));
                if (Object.prototype.hasOwnProperty.call(seen, key)) return;
                seen[key] = true;
                if (window.NovaMedia && typeof window.NovaMedia.report === 'function') {
                  window.NovaMedia.report(u, mime == null ? null : String(mime));
                }
              } catch (e) {}
            }

            function maybe(url, mime) {
              try {
                if (!url) return;
                var u = String(url);
                if (/^(blob:|data:)/i.test(u)) return;
                if (MEDIA_URL.test(u) || (mime && MEDIA_MIME.test(String(mime)))) report(u, mime);
              } catch (e) {}
            }

            // fetch: the response URL is the real one after redirects, and its Content-Type is
            // the only signal an extensionless manifest endpoint gives.
            var nativeFetch = window.fetch;
            if (typeof nativeFetch === 'function') {
              window.fetch = function (input, init) {
                var requestUrl = null;
                try {
                  requestUrl = typeof input === 'string' ? input : (input && input.url);
                } catch (e) {}
                var result = nativeFetch.apply(this, arguments);
                try {
                  result.then(function (response) {
                    try {
                      var ct = null;
                      if (response && response.headers && typeof response.headers.get === 'function') {
                        ct = response.headers.get('content-type');
                      }
                      maybe(response && response.url ? response.url : requestUrl, ct);
                    } catch (e) {}
                    return response;
                  }).catch(function () {});
                } catch (e) {}
                return result;
              };
            }

            // XMLHttpRequest: keep the URL passed to open(), read the header after load.
            try {
              var xhrOpen = XMLHttpRequest.prototype.open;
              XMLHttpRequest.prototype.open = function (method, url) {
                try { this.__novaUrl = url; } catch (e) {}
                return xhrOpen.apply(this, arguments);
              };
              var xhrSend = XMLHttpRequest.prototype.send;
              XMLHttpRequest.prototype.send = function () {
                try {
                  this.addEventListener('load', function () {
                    try {
                      maybe(this.responseURL || this.__novaUrl, this.getResponseHeader('content-type'));
                    } catch (e) {}
                  });
                } catch (e) {}
                return xhrSend.apply(this, arguments);
              };
            } catch (e) {}

            function reportVideo(video) {
              try {
                if (!video) return;
                report(video.currentSrc, ELEMENT_HINT);
                report(video.src, ELEMENT_HINT);
                var sources = video.getElementsByTagName ? video.getElementsByTagName('source') : null;
                if (sources) {
                  for (var i = 0; i < sources.length; i++) {
                    try { report(sources[i].src, ELEMENT_HINT); } catch (e) {}
                  }
                }
              } catch (e) {}
            }

            // performance entries: a manifest the page fetched while loading is already in the
            // past by the time this script runs, so the fetch/XHR hooks never saw it.
            function sweepTimeline(win) {
              try {
                var w = win || window;
                var perf = w.performance;
                if (!perf || typeof perf.getEntriesByType !== 'function') return;
                var entries = perf.getEntriesByType('resource');
                if (!entries) return;
                for (var i = 0; i < entries.length; i++) {
                  try { maybe(entries[i] && entries[i].name, null); } catch (e) {}
                }
              } catch (e) {}
            }

            function scanDocument(doc) {
              try {
                if (!doc || typeof doc.getElementsByTagName !== 'function') return;
                var videos = doc.getElementsByTagName('video');
                for (var i = 0; i < videos.length; i++) reportVideo(videos[i]);
              } catch (e) {}
            }

            // Same-origin iframes only: a cross-origin access throws and is skipped silently.
            // The child window's fetch/XHR are left alone and it gets no __novaProbe marker —
            // the marker belongs to this document, and the dedupe map is shared.
            function scanFrames() {
              try {
                var frames = window.frames;
                if (!frames) return;
                var count = 0;
                try { count = frames.length; } catch (e) { return; }
                for (var i = 0; i < count; i++) {
                  try {
                    var child = frames[i];
                    if (!child) continue;
                    try { sweepTimeline(child); } catch (e) {}
                    try { scanDocument(child.document); } catch (e) {}
                  } catch (e) {}
                }
              } catch (e) {}
            }

            function scan() {
              scanDocument(document);
              scanFrames();
              sweepTimeline();
            }

            try {
              var events = ['play', 'loadstart', 'loadedmetadata', 'durationchange'];
              for (var i = 0; i < events.length; i++) {
                document.addEventListener(events[i], function (event) {
                  try {
                    var target = event.target;
                    if (target && target.tagName === 'VIDEO') reportVideo(target);
                  } catch (e) {}
                }, true);
              }
            } catch (e) {}

            try {
              if (window.MutationObserver && document.documentElement) {
                new MutationObserver(function () { scan(); }).observe(document.documentElement, {
                  childList: true,
                  subtree: true,
                  attributes: true,
                  attributeFilter: ['src']
                });
              }
            } catch (e) {}

            sweepTimeline();
            scan();
          } catch (e) {}
        })();
    """.trimIndent()
}
