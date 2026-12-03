package com.ipvio.stream

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import coil.request.ImageRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * T-105: still pictures of live channels (the last picture seen), see [LiveStillLogic]. Taken while a channel plays in the
 * player (from its SurfaceView with PixelCopy) and from the muted preview of the home screen (from its TextureView).
 * Stored as small JPEG files in the cache folder; the home "Live TV" cards and the big preview show them, otherwise the logo.
 * Nothing is sent anywhere. Every step fails silently: a missing still only means the logo is shown.
 */
object LiveStills {
    /** Raised when a still was written (cards that show stills pick up the new picture). */
    var version by mutableIntStateOf(0)
        private set

    private val scope = CoroutineScope(SupervisorJob() + BgWork.io + BgWork.guard)
    /** File name → time written, read once from the folder. */
    private val index = ConcurrentHashMap<String, Long>()
    @Volatile private var dir: File? = null

    fun init(c: Context) {
        if (dir != null) return
        val d = File(c.applicationContext.cacheDir, LiveStillLogic.DIR)
        dir = d
        scope.launch {
            runCatching {
                d.mkdirs()
                d.listFiles()?.forEach { f -> index[f.name] = f.lastModified() }
                if (index.isNotEmpty()) version++
            }
        }
    }

    /** Image request for the still of [item], or null when there is none (then the caller shows the logo). */
    fun model(c: Context, item: Item): ImageRequest? {
        if (item.kind != Kind.LIVE) return null
        init(c)
        val name = LiveStillLogic.fileName(item.id)
        val at = index[name] ?: return null
        val f = File(dir ?: return null, name)
        // The time written is part of the cache key: a new still replaces the old one also in the image cache
        return ImageRequest.Builder(c).data(f).memoryCacheKey("${f.path}@$at").diskCacheKey("${f.path}@$at").build()
    }

    /** From the player: copies the current frame of [view] (no picture is copied from a protected/DRM surface). */
    fun captureSurface(c: Context, view: SurfaceView, itemId: String) {
        init(c)
        val holder = view.holder ?: return
        if (holder.surface?.isValid != true || view.width <= 0 || view.height <= 0) return
        val bmp = runCatching { Bitmap.createBitmap(LiveStillLogic.W, LiveStillLogic.H, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
        runCatching {
            PixelCopy.request(view, bmp, { result ->
                if (result == PixelCopy.SUCCESS) save(itemId, bmp) else bmp.recycle()
            }, Handler(Looper.getMainLooper()))
        }.onFailure { bmp.recycle() }
    }

    /** From the home preview: the TextureView gives its picture directly (scaled to the still size). */
    fun captureTexture(c: Context, view: TextureView, itemId: String) {
        init(c)
        if (!view.isAvailable) return
        val bmp = runCatching { view.getBitmap(LiveStillLogic.W, LiveStillLogic.H) }.getOrNull() ?: return
        save(itemId, bmp)
    }

    private fun save(itemId: String, bmp: Bitmap) {
        val d = dir ?: run { bmp.recycle(); return }
        scope.launch {
            try {
                // A sample of the pixels is enough to see a black or flat picture
                val px = IntArray(bmp.width * bmp.height)
                bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                val sample = IntArray(px.size / 16) { px[it * 16] }
                if (LiveStillLogic.isBlank(sample)) return@launch
                d.mkdirs()
                val name = LiveStillLogic.fileName(itemId)
                val tmp = File(d, "$name.tmp")
                tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, LiveStillLogic.JPEG_QUALITY, it) }
                val f = File(d, name)
                if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
                index[name] = f.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
                // Keep the folder small: the oldest pictures go first
                LiveStillLogic.toDelete(index.entries.map { it.key to it.value }).forEach { n ->
                    File(d, n).delete(); index.remove(n)
                }
                version++
            } catch (e: Exception) {
                // No still: the logo stays
            } finally {
                bmp.recycle()
            }
        }
    }
}
