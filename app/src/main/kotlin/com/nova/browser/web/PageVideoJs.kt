package com.nova.browser.web

/**
 * The page-player half of the on-screen controls. Each builder returns one self-contained IIFE
 * that finds the page's active `video` (the first one actually playing, else the largest on
 * screen), so it also works when the site's player is a hidden/ad background video.
 *
 * The scripts are idempotent and never throw: a page with no video, or a DOM that disappears
 * between the call and its callback, answers `"none"` instead of leaving the UI stuck.
 */
object PageVideoJs {

    private val PICK = """
        function __novaPickVideo() {
          try {
            var videos = document.getElementsByTagName('video');
            var i;
            for (i = 0; i < videos.length; i++) {
              var playing = videos[i];
              if (playing && !playing.paused && (playing.currentSrc || playing.src)) return playing;
            }
            var best = null;
            var bestArea = -1;
            for (i = 0; i < videos.length; i++) {
              var video = videos[i];
              if (!video) continue;
              var rect = video.getBoundingClientRect ? video.getBoundingClientRect() : null;
              var area = rect ? Math.max(0, rect.width) * Math.max(0, rect.height) : 0;
              if (area > bestArea) {
                best = video;
                bestArea = area;
              }
            }
            return best;
          } catch (e) {
            return null;
          }
        }
    """.trimIndent()

    /** Toggles the active video; the callback gets "playing", "paused" or "none". */
    fun toggle(): String = wrap(
        """
        try {
          var video = __novaPickVideo();
          if (!video) return 'none';
          if (video.paused) {
            var playing = video.play();
            if (playing && playing.catch) playing.catch(function () {});
            return 'playing';
          }
          video.pause();
          return 'paused';
        } catch (e) {
          return 'none';
        }
        """
    )

    /** Moves the active video by [seconds] (negative seeks back), clamped to the media bounds. */
    fun seekBy(seconds: Int): String = wrap(
        """
        try {
          var video = __novaPickVideo();
          if (!video) return 'none';
          var time = Number(video.currentTime) || 0;
          var next = time + ($seconds);
          var end = Number(video.duration);
          if (next < 0) next = 0;
          if (isFinite(end) && end > 0 && next > end) next = end;
          video.currentTime = next;
          return 'ok';
        } catch (e) {
          return 'none';
        }
        """
    )

    /** The active video's play state; the callback gets "playing", "paused" or "none". */
    fun state(): String = wrap(
        """
        try {
          var video = __novaPickVideo();
          if (!video) return 'none';
          return video.paused ? 'paused' : 'playing';
        } catch (e) {
          return 'none';
        }
        """
    )

    private fun wrap(body: String): String = "(function () {\n$PICK\n$body\n})()"
}
