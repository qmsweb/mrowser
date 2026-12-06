package com.nova.browser.stream

/**
 * The JavaScript half of stream detection. A page can fetch its manifest from script
 * (`hls.js`, `dash.js`, `fetch`) or hide the extension behind a query string, so the WebView's
 * resource requests alone are not enough.
 *
 * The script is self-contained and guarded by `window.__novaProbe`, so injecting it again on the
 * same document is a no-op. It reports only http(s) URLs (a `blob:`/`data:` URL is the page's own
 * memory, which the player cannot fetch) to [MediaBridge] under [BRIDGE], deduplicating inside the
 * page so a busy player does not flood the bridge. A page that feeds a `MediaSource` — hls.js,
 * dash.js, an encrypted embed like Mega — is reported as an `mse:` hint (see
 * [MediaMimeType.MSE_PREFIX]) instead, so "plays in the page" is a state the app can name rather
 * than a silent failure. Everything is wrapped in try/catch: a broken page script must never
 * break the page.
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

            function reportBlob(value) {
              try {
                if (value && /^blob:/i.test(String(value))) report(location.href, 'mse:blob');
              } catch (e) {}
            }

            // MediaSource (MSE): hls.js/dash.js/mpegts.js, and every player that decodes in
            // memory (a Mega embed, an encrypted blob), append through addSourceBuffer. The data
            // then never exists as a URL the native player could fetch, so the page is reported
            // as MSE: a clear "this one plays in the page" instead of a silent "no stream".
            try {
              var MS = window.MediaSource || window.WebKitMediaSource;
              if (MS && MS.prototype && typeof MS.prototype.addSourceBuffer === 'function') {
                var nativeAddSourceBuffer = MS.prototype.addSourceBuffer;
                MS.prototype.addSourceBuffer = function (mime) {
                  try { report(location.href, 'mse:' + mime); } catch (e) {}
                  return nativeAddSourceBuffer.apply(this, arguments);
                };
              }
            } catch (e) {}

            function reportVideo(video) {
              try {
                if (!video) return;
                // A blob: source is the page's own buffer (MSE), not a fetchable file: mark the
                // page as an in-page player rather than letting the URL filter drop it silently.
                reportBlob(video.currentSrc);
                reportBlob(video.src);
                report(video.currentSrc, ELEMENT_HINT);
                report(video.src, ELEMENT_HINT);
                var sources = video.getElementsByTagName ? video.getElementsByTagName('source') : null;
                if (sources) {
                  for (var i = 0; i < sources.length; i++) {
                    try { reportBlob(sources[i].src); } catch (e) {}
                    try { report(sources[i].src, ELEMENT_HINT); } catch (e) {}
                  }
                }
              } catch (e) {}
            }

            // Some players never put their <video> in the document — it is created, given a src
            // and played. play()/load() are then the only moments the element is reachable, and
            // catching them costs nothing when the element was already scanned.
            try {
              var mediaProto = window.HTMLMediaElement && window.HTMLMediaElement.prototype;
              if (mediaProto) {
                var nativePlay = mediaProto.play;
                if (typeof nativePlay === 'function') {
                  mediaProto.play = function () {
                    try { reportVideo(this); } catch (e) {}
                    return nativePlay.apply(this, arguments);
                  };
                }
                var nativeLoad = mediaProto.load;
                if (typeof nativeLoad === 'function') {
                  mediaProto.load = function () {
                    try { reportVideo(this); } catch (e) {}
                    return nativeLoad.apply(this, arguments);
                  };
                }
              }
            } catch (e) {}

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
              // Open shadow roots: a player component can keep its <video> in one, where
              // getElementsByTagName on the document never reaches it. Depth-limited so a page
              // cannot make the probe walk forever.
              try {
                if (!doc || typeof doc.querySelectorAll !== 'function') return;
                scanShadowRoots(doc, 0);
              } catch (e) {}
            }

            function scanShadowRoots(root, depth) {
              try {
                if (!root || depth > 4 || typeof root.querySelectorAll !== 'function') return;
                var hosts = root.querySelectorAll('*');
                for (var i = 0; i < hosts.length; i++) {
                  var shadow = null;
                  try { shadow = hosts[i].shadowRoot; } catch (e) { shadow = null; }
                  if (!shadow) continue;
                  try {
                    var videos = shadow.querySelectorAll('video');
                    for (var j = 0; j < videos.length; j++) reportVideo(videos[j]);
                  } catch (e) {}
                  scanShadowRoots(shadow, depth + 1);
                }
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

            // The page's own data: server-rendered JSON, inline player configs, and one embed per
            // server. Reading it is how a site with several sources is understood with no per-site
            // rule at all — media URL shapes are the whole vocabulary. Each script's text is
            // scanned (a player list usually sits in one), and every iframe/embed source is handed
            // to the app, which fetches it and reads the page behind it.
            var HARVEST_TOKEN = /(?:https?:)?\/\/[^\s"'`<>(){}|\\]{2,600}?\.(?:m3u8|mpd|mp4|m4v|webm|mkv|flv|mov|avi|wmv|m2ts|ts|m4s)(?:[?#][^\s"'`<>(){}|\\]*)?|\/[^\s"'`<>(){}|\\]{2,600}?\.(?:m3u8|mpd|mp4|m4v|webm|mkv|flv|mov|avi|wmv|m2ts|ts|m4s)(?:[?#][^\s"'`<>(){}|\\]*)?/gi;

            function absoluteUrl(value) {
              try {
                var u = String(value);
                if (/^\/\//.test(u)) u = location.protocol + u;
                return new URL(u, location.href).href;
              } catch (e) {
                return null;
              }
            }

            function harvestText(text) {
              try {
                if (!text || text.length > 400000) return;
                var clean = String(text).replace(/\\\//g, '/').replace(/&amp;/g, '&');
                var found = 0;
                var m;
                HARVEST_TOKEN.lastIndex = 0;
                while ((m = HARVEST_TOKEN.exec(clean)) !== null && found < 20) {
                  var url = absoluteUrl(m[0]);
                  if (url) { found++; report(url, null); }
                }
              } catch (e) {}
            }

            function harvestEmbeds(root) {
              try {
                if (!root || typeof root.querySelectorAll !== 'function') return;
                var nodes = root.querySelectorAll('iframe[src], embed[src], object[data]');
                for (var i = 0; i < nodes.length && i < 12; i++) {
                  var raw = nodes[i].getAttribute('src') || nodes[i].getAttribute('data');
                  var url = absoluteUrl(raw);
                  if (!url || !/^https?:/i.test(url)) continue;
                  try {
                    if (window.NovaMedia && typeof window.NovaMedia.embed === 'function') {
                      window.NovaMedia.embed(url);
                    }
                  } catch (e) {}
                }
              } catch (e) {}
            }

            function harvest() {
              try {
                var scripts = document.getElementsByTagName('script');
                for (var i = 0; i < scripts.length && i < 40; i++) {
                  try { harvestText(scripts[i].textContent); } catch (e) {}
                }
              } catch (e) {}
              harvestEmbeds(document);
              // Same-origin frames only, as elsewhere: another origin throws and is skipped.
              try {
                var frames = window.frames;
                for (var f = 0; f < (frames ? frames.length : 0); f++) {
                  try { harvestEmbeds(frames[f].document); } catch (e) {}
                }
              } catch (e) {}
            }

            window.__novaHarvest = harvest;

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
            // Players that build themselves after the load event, beyond the late re-injection
            // MainActivity does: a few cheap sweeps make sure their <video>/manifest is seen even
            // when no DOM mutation announces it.
            try {
              var sweeps = [1200, 3000, 6000, 10000];
              for (var s = 0; s < sweeps.length; s++) {
                setTimeout(function () { scan(); harvest(); }, sweeps[s]);
              }
            } catch (e) {}
          } catch (e) {}
        })();
    """.trimIndent()
}
