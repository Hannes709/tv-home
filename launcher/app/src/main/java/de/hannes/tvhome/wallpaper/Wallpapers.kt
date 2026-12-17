package de.hannes.tvhome.wallpaper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.FrameLayout
import android.widget.ImageView
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.images.ImageLoader
import de.hannes.tvhome.settings.Prefs
import de.hannes.tvhome.ui.Anim
import de.hannes.tvhome.ui.MATCH
import de.hannes.tvhome.ui.Theme
import de.hannes.tvhome.ui.blend
import de.hannes.tvhome.ui.lp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Where wallpapers come from. No videos: Aerial Views stays the (separate) screensaver. */
object WallpaperSources {
    const val IMMICH = "immich:"
    val sources = listOf(
        "landscape" to "Landschaften",
        "aerial" to "Luftaufnahmen (Aerial-Stil)",
        "own" to "Eigene Bilder",
        "immich" to "Immich-Alben",
    )

    /** The aerial set is optional (see assets/wallpapers/README.md) and only offered if it is included. */
    fun available(c: Context) = sources.filter { it.first != "aerial" || assets(c, "aerial").isNotEmpty() }
    val ownDir: File get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "TvHome")

    fun ownPermission() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    fun hasOwnPermission(c: Context) = c.checkSelfPermission(ownPermission()) == PackageManager.PERMISSION_GRANTED

    private fun assets(c: Context, dir: String) =
        (c.assets.list("wallpapers/$dir") ?: emptyArray()).filter { it.endsWith(".jpg") || it.endsWith(".webp") }.sorted()
            .map { "asset:wallpapers/$dir/$it" }

    private fun own(c: Context): List<String> {
        if (!hasOwnPermission(c)) return emptyList()
        return (ownDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
            .sortedBy { it.name }.map { "file:${it.absolutePath}" }
    }

    private fun immich(c: Context) = TvHomeApp.of(c).immich.local().map { IMMICH + it.id }

    /** All images of one source, including excluded ones. */
    fun of(c: Context, source: String): List<String> = when (source) {
        "aerial", "landscape" -> assets(c, source)
        "own" -> own(c)
        "immich" -> immich(c)
        else -> emptyList()
    }

    /** All images of the selected sources, including excluded ones (for the picker). */
    fun all(c: Context, p: Prefs): List<String> = p.wallpaperSources.let { sel -> sources.filter { it.first in sel }.flatMap { of(c, it.first) } }

    fun active(c: Context, p: Prefs): List<String> {
        if (p.wallpaperSources.isEmpty()) return emptyList()
        val ex = p.wallpaperExcluded
        // Selected sources without any picture yet (e.g. nothing synced): built-in pictures meanwhile.
        return all(c, p).ifEmpty { assets(c, "landscape") }.filter { it !in ex }
    }

    fun displayName(c: Context, id: String) = if (id.startsWith(IMMICH)) TvHomeApp.of(c).immich.nameOf(id.removePrefix(IMMICH)) else id.substringAfterLast('/').substringBeforeLast('.')

    fun open(c: Context, id: String) = when {
        id.startsWith("asset:") -> c.assets.open(id.removePrefix("asset:"))
        id.startsWith("file:") -> File(id.removePrefix("file:")).inputStream()
        id.startsWith(IMMICH) -> TvHomeApp.of(c).immich.file(id.removePrefix(IMMICH)).inputStream()
        else -> throw IllegalArgumentException(id)
    }
}

/**
 * Two stacked ImageViews that cross-fade. Decoding happens off the main thread at screen size in
 * RGB_565 (≈ 4 MB per image). The timer only runs while the home screen is visible.
 */
class WallpaperController(private val context: Context, private val prefs: Prefs, container: FrameLayout,
                          private val scope: CoroutineScope, private val onAccent: (Int?) -> Unit) {
    private val a = ImageView(context)
    private val b = ImageView(context)
    private var front = a
    private val handler = Handler(Looper.getMainLooper())
    private var job: Job? = null
    private var running = false
    private val tick = Runnable { next() }
    private val w = context.resources.displayMetrics.widthPixels
    private val h = context.resources.displayMetrics.heightPixels

    init {
        for (v in listOf(a, b)) { container.addView(v, lp(MATCH, MATCH)); v.alpha = 0f }
        a.alpha = 1f
    }

    fun start() {
        running = true
        show(prefs.wallpaperCurrent.takeIf { it.isNotEmpty() && it in WallpaperSources.active(context, prefs) } ?: pick(), fade = false)
    }

    fun stop() { running = false; handler.removeCallbacks(tick) }

    /** Settings changed: re-apply everything. */
    fun reload() { if (running) show(pick(sameIfValid = true), fade = false) }

    fun next() { show(pick(), fade = true) }

    private fun pick(sameIfValid: Boolean = false): String? {
        val list = WallpaperSources.active(context, prefs)
        if (list.isEmpty()) return null
        val cur = prefs.wallpaperCurrent
        if (sameIfValid && cur in list) return cur
        val i = list.indexOf(cur)
        return list[(i + 1).mod(list.size)]
    }

    private fun show(id: String?, fade: Boolean) {
        handler.removeCallbacks(tick)
        job?.cancel()
        val fit = if (prefs.wallpaperFit == "fit") ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        if (id == null) {
            a.setImageDrawable(null); b.setImageDrawable(null)
            (a.parent as FrameLayout).setBackgroundColor(prefs.fixedBgColor)
            onAccent(null)
            return
        }
        (a.parent as FrameLayout).setBackgroundColor(Color.BLACK)
        job = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bm = ImageLoader.decode({ WallpaperSources.open(context, id) }, w, h) ?: return@runCatching null
                    bm to accentOf(bm)
                }.getOrNull()
            } ?: return@launch
            prefs.wallpaperCurrent = id
            val back = if (front === a) b else a
            back.scaleType = fit
            back.colorFilter = brightness(prefs.wallpaperBrightness)
            back.setImageBitmap(result.first)
            onAccent(result.second)
            val d = if (fade) Anim.duration(prefs, 900, Anim.Kind.SECTION) else 0
            val old = front
            front = back
            back.animate().cancel(); old.animate().cancel()
            if (d == 0L) { back.alpha = 1f; old.alpha = 0f; old.setImageDrawable(null) }
            else {
                back.alpha = 0f
                back.bringToFront()
                back.animate().alpha(1f).setDuration(d).withEndAction { old.alpha = 0f; old.setImageDrawable(null) }.start()
            }
            if (running && prefs.wallpaperAuto) handler.postDelayed(tick, prefs.wallpaperIntervalMin.coerceAtLeast(1) * 60_000L)
        }
    }

    private fun brightness(pct: Int): ColorMatrixColorFilter? {
        if (pct >= 100) return null
        val s = pct / 100f
        return ColorMatrixColorFilter(ColorMatrix().apply { setScale(s, s, s, 1f) })
    }

    /** A saturated colour from the image, lightened so it works as focus border on dark UI. */
    private fun accentOf(bm: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(bm, 48, 27, true)
        var best = Color.WHITE; var score = -1f
        val hsv = FloatArray(3)
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val c = small.getPixel(x, y)
            Color.colorToHSV(c, hsv)
            val s = hsv[1] * (0.4f + hsv[2])
            if (s > score && hsv[2] > 0.25f) { score = s; best = c }
        }
        small.recycle()
        Color.colorToHSV(best, hsv)
        hsv[1] = hsv[1].coerceIn(0.35f, 0.7f); hsv[2] = 0.95f
        return blend(Color.HSVToColor(hsv), Color.WHITE, 0.15f)
    }
}

fun applyDynamicAccent(prefs: Prefs, color: Int?) { Theme.dynamicAccent = if (prefs.colorMode == "dynamic") color else null }
