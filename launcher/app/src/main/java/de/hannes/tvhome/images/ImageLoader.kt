package de.hannes.tvhome.images

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView
import de.hannes.tvhome.net.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Small image loader for content thumbnails: memory LRU (bytes-bounded), disk cache in cacheDir
 * (pruned to 40 MB), downsampled RGB_565 decoding, at most 3 parallel downloads.
 */
class ImageLoader(context: Context) {
    private val diskDir = File(context.cacheDir, "img").apply { mkdirs() }
    private val memory = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 12).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val permits = Semaphore(3)

    fun load(url: String?, into: ImageView, w: Int, h: Int, onResult: ((Boolean) -> Unit)? = null) {
        (into.getTag(TAG) as? Job)?.cancel()
        into.setImageDrawable(null)
        if (url.isNullOrBlank()) { onResult?.invoke(false); return }
        val key = "$url@$w"
        memory.get(key)?.let { into.setImageBitmap(it); onResult?.invoke(true); return }
        val job = scope.launch {
            val bm = runCatching { permits.withPermit { fetch(url, w, h) } }.getOrNull()
            if (bm != null) {
                memory.put(key, bm)
                into.setImageBitmap(bm)
            }
            onResult?.invoke(bm != null)
        }
        into.setTag(TAG, job)
    }

    private suspend fun fetch(url: String, w: Int, h: Int): Bitmap? = withContext(Dispatchers.IO) {
        val f = File(diskDir, sha1(url))
        if (!f.exists() || f.length() == 0L) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 10000
            c.setRequestProperty("User-Agent", Http.USER_AGENT)
            try {
                if (c.responseCode !in 200..299) return@withContext null
                val tmp = File(diskDir, f.name + ".tmp")
                c.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                tmp.renameTo(f)
            } finally { c.disconnect() }
            prune()
        } else f.setLastModified(System.currentTimeMillis())
        decode({ f.inputStream() }, w, h)
    }

    private fun prune() {
        val files = diskDir.listFiles() ?: return
        var total = files.sumOf { it.length() }
        if (total < MAX_DISK) return
        for (f in files.sortedBy { it.lastModified() }) {
            total -= f.length(); f.delete()
            if (total < MAX_DISK * 3 / 4) break
        }
    }

    fun trim(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) memory.evictAll()
        else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) memory.trimToSize(memory.maxSize() / 2)
    }

    companion object {
        private val TAG = "imgjob".hashCode()
        private const val MAX_DISK = 40L * 1024 * 1024

        /** Decode with inSampleSize so the result is at least w×h but not much larger. */
        fun decode(open: () -> InputStream, w: Int, h: Int, rgb565: Boolean = true): Bitmap? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, o) }
            if (o.outWidth <= 0) return null
            var s = 1
            while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2
            val d = BitmapFactory.Options().apply {
                inSampleSize = s
                inPreferredConfig = if (rgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            return open().use { BitmapFactory.decodeStream(it, null, d) }
        }

        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
