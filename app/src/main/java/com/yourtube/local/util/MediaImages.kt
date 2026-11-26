package com.yourtube.local.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local-only image loading. YourTube never loads a remote image, so a tiny bitmap cache with
 * background decoding is all it needs.
 */
object MediaImages {

    private val cache = LruCache<String, Bitmap>(48)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun load(imageView: ImageView, path: String?) {
        if (path.isNullOrBlank() || !File(path).exists()) {
            imageView.tag = null
            imageView.setImageDrawable(null)
            return
        }
        cache.get(path)?.let { bitmap ->
            imageView.setImageBitmap(bitmap)
            return
        }
        imageView.tag = path
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { decode(path, 900) }
            if (bitmap != null && imageView.tag == path) {
                cache.put(path, bitmap)
                imageView.setImageBitmap(bitmap)
            }
        }
    }

    fun decode(path: String, maxWidth: Int): Bitmap? {
        if (!File(path).exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= maxWidth) {
            sampleSize *= 2
        }
        return runCatching {
            BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            )
        }.getOrNull()
    }

    /**
     * Extracts the dominant / vibrant colour from a local thumbnail for YouTube-style
     * ambient mode gradients.
     */
    suspend fun ambientColor(path: String?): Int? = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext null
        val bitmap = decode(path, 200) ?: return@withContext null
        runCatching {
            val palette = Palette.from(bitmap).clearFilters().generate()
            palette.vibrantSwatch?.rgb?.takeIf { it != 0 } ?: palette.getDominantColor(0)
        }.getOrNull()
    }

    fun clearCache() = cache.evictAll()
}
