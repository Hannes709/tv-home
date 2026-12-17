package de.hannes.tvhome.immich

import android.content.Context
import android.graphics.Bitmap
import de.hannes.tvhome.images.ImageLoader
import de.hannes.tvhome.net.Http
import de.hannes.tvhome.net.HttpException
import de.hannes.tvhome.secure.TokenVault
import de.hannes.tvhome.settings.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class ImmichAlbum(val id: String, val name: String, val count: Int)
data class ImmichAsset(val id: String, val name: String, val date: String)

/** Pure sync decisions (unit tested). */
object ImmichPlan {
    private val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    /** Ids become file names, so nothing but a UUID is accepted from the server. */
    fun validId(id: String) = uuid.matches(id)

    /** Every picture once, newest first, at most [limit]. */
    fun wanted(albums: Collection<List<ImmichAsset>>, limit: Int): List<ImmichAsset> =
        albums.flatten().filter { validId(it.id) }.distinctBy { it.id }.sortedByDescending { it.date }.take(limit)

    /** Size that still fills a [w]×[h] screen; never enlarged, panoramas limited to twice the screen. */
    fun targetSize(iw: Int, ih: Int, w: Int, h: Int): Pair<Int, Int> {
        val cover = maxOf(w.toFloat() / iw, h.toFloat() / ih)
        val s = minOf(cover, 2f * w / iw, 2f * h / ih, 1f)
        return maxOf(1, Math.round(iw * s)) to maxOf(1, Math.round(ih * s))
    }
}

/**
 * Pictures from selected Immich albums as wallpapers (official REST API with an API key).
 *
 * The launcher only ever shows local copies, scaled to the screen, from the app's private storage.
 * The server may be off most of the time: a sync is tried while the home screen is visible and
 * simply continues next time. Local pictures are only deleted after the server has confirmed the
 * new contents of their album.
 */
class Immich(private val ctx: Context, private val prefs: Prefs, private val vault: TokenVault, private val scope: CoroutineScope) {
    private val dir = File(ctx.filesDir, "immich")
    private val indexFile = File(dir, "index.json")
    private var job: Job? = null

    /** Album id -> its pictures as of the last successful listing. */
    private var index: Map<String, List<ImmichAsset>> = emptyMap()
    private var indexLoaded = false

    var status = ""
        private set
    val syncing get() = job?.isActive == true
    /** Settings screen: progress. Home screen: the set of local pictures changed. */
    var onProgress: (() -> Unit)? = null
    var onChanged: (() -> Unit)? = null

    // ---- configuration ------------------------------------------------------------------------
    var server: String
        get() = prefs.str("immich.server", "")
        set(v) {
            val t = v.trim().trimEnd('/').removeSuffix("/api")
            val url = if (t.isEmpty() || t.contains("://")) t else "http://$t"
            if (url != server) vault.put(KEY, null)   // never send the key to a different server
            prefs.setStr("immich.server", url)
        }
    val hasKey get() = vault.has(KEY)
    fun setKey(v: String) = vault.put(KEY, v.filterNot { it.isWhitespace() })
    fun isConfigured() = server.isNotEmpty() && hasKey

    /** Selected albums: id -> name. */
    var selected: Map<String, String>
        get() = runCatching { JSONObject(prefs.str("immich.albums", "{}")).let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }.getOrDefault(emptyMap())
        private set(v) = prefs.setStr("immich.albums", JSONObject(v).toString())
    var limit: Int
        get() = prefs.int("immich.limit", 500)
        set(v) { prefs.setInt("immich.limit", v); sync() }
    val lastSync get() = prefs.long("immich.lastSync", 0)

    /** Something changed or failed: ignore the age of the last sync until one completes. */
    private var pending: Boolean
        get() = prefs.bool("immich.pending", false)
        set(v) = prefs.setBool("immich.pending", v)

    fun select(album: ImmichAlbum, on: Boolean) {
        selected = if (on) selected + (album.id to album.name) else selected - album.id
        sync()
    }

    /** Removes address, key, selection and all local copies. */
    fun disconnect() {
        job?.cancel()
        vault.put(KEY, null)
        prefs.setStr("immich.server", ""); prefs.setStr("immich.albums", "{}"); prefs.setLong("immich.lastSync", 0)
        index = emptyMap(); indexLoaded = true; status = ""
        dir.deleteRecursively()
        onChanged?.invoke()
    }

    // ---- local pictures -----------------------------------------------------------------------
    fun file(id: String): File { require(ImmichPlan.validId(id)); return File(dir, "$id.jpg") }

    private fun loadIndex() {
        if (indexLoaded) return
        indexLoaded = true
        index = runCatching {
            val o = JSONObject(indexFile.readText())
            o.keys().asSequence().associateWith { k ->
                val a = o.getJSONArray(k)
                (0 until a.length()).map { i -> a.getJSONArray(i).let { ImmichAsset(it.getString(0), it.getString(1), it.getString(2)) } }
            }
        }.getOrDefault(emptyMap())
    }

    private fun saveIndex() {
        dir.mkdirs()
        val o = JSONObject()
        index.forEach { (k, v) -> o.put(k, JSONArray(v.map { JSONArray(listOf(it.id, it.name, it.date)) })) }
        val tmp = File(dir, "index.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(indexFile)) throw IOException("Index konnte nicht gespeichert werden")
    }

    private fun wanted(): List<ImmichAsset> { loadIndex(); val s = selected; return ImmichPlan.wanted(index.filterKeys { it in s }.values, limit) }

    /** Pictures available offline. */
    fun local(): List<ImmichAsset> {
        val have = dir.list()?.toHashSet() ?: return emptyList()
        return wanted().filter { "${it.id}.jpg" in have }
    }

    fun nameOf(id: String): String { loadIndex(); return index.values.firstNotNullOfOrNull { l -> l.firstOrNull { it.id == id }?.name } ?: id }
    fun sizeBytes() = dir.listFiles()?.sumOf { it.length() } ?: 0L

    // ---- server -------------------------------------------------------------------------------
    private fun headers() = mapOf("x-api-key" to (vault.get(KEY) ?: throw IllegalStateException("Kein API-Schlüssel eingetragen")))
    private suspend fun get(path: String) = Http.request("$server/api/$path", headers = headers(), timeoutMs = TIMEOUT_MS)

    suspend fun albums(): List<ImmichAlbum> {
        fun parse(s: String) = JSONArray(s).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .map { ImmichAlbum(it.getString("id"), it.optString("albumName").ifEmpty { "Ohne Namen" }, it.optInt("assetCount")) }
        val own = parse(get("albums"))
        // Older servers list albums shared with you separately, newer ones include them (and may reject the parameter).
        val shared = try { parse(get("albums?shared=true")) } catch (e: HttpException) { emptyList() }
        return (own + shared).distinctBy { it.id }.filter { ImmichPlan.validId(it.id) }.sortedBy { it.name.lowercase() }
    }

    private suspend fun assets(album: String): List<ImmichAsset> {
        val detail = JSONObject(get("albums/$album"))
        fun pick(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }
            .filter { it.optString("type") == "IMAGE" && !it.optBoolean("isTrashed") }
            .map { ImmichAsset(it.getString("id"), it.optString("originalFileName").substringBeforeLast('.').ifEmpty { "Bild" }, it.optString("fileCreatedAt")) }
        detail.optJSONArray("assets")?.let { if (it.length() > 0 || detail.optInt("assetCount") == 0) return pick(it) }
        // Newer servers no longer include the pictures in the album itself.
        val count = detail.optInt("assetCount")
        val out = mutableListOf<ImmichAsset>()
        var page = 1
        while (true) {
            val body = JSONObject().put("albumIds", JSONArray(listOf(album))).put("type", "IMAGE").put("page", page).put("size", 1000)
            val r = JSONObject(Http.request("$server/api/search/metadata", "POST", headers(), body.toString(), timeoutMs = 20_000)).getJSONObject("assets")
            out += pick(r.getJSONArray("items"))
            // A server that ignored the album filter would return the whole library.
            if (out.size > count) throw IOException("Album-Abfrage wird von dieser Immich-Version nicht unterstützt")
            page = r.optString("nextPage").toIntOrNull()?.takeIf { it > page } ?: break
        }
        return out
    }

    // ---- sync ---------------------------------------------------------------------------------
    /** Called while the home screen is visible; does nothing if a recent sync or attempt exists. */
    fun syncIfDue() {
        if (!isConfigured() || selected.isEmpty() || syncing) return
        val now = System.currentTimeMillis()
        val last = prefs.long("immich.lastTry", 0)
        // A completed sync is good for hours; an unreachable server is tried again after a few minutes.
        val complete = !pending && now - lastSync in 0 until SYNC_EVERY_MS
        if (complete || now - last in 0 until RETRY_MS) return
        sync()
    }

    fun sync() {
        pending = true
        val previous = job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            prefs.setLong("immich.lastTry", System.currentTimeMillis())
            val before = withContext(Dispatchers.IO) { local().map { it.id } }
            try {
                report("Wird abgeglichen …")
                if (isConfigured()) run() else withContext(Dispatchers.IO) { prune() }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { report("${errorText(e)}. Vorhandene Bilder bleiben, der Abgleich wird später fortgesetzt.") }
            finally { if (local().map { it.id } != before) onChanged?.invoke() }
        }
    }

    private suspend fun run() {
        val sel = selected
        loadIndex()
        index = index.filterKeys { it in sel }
        val missing = mutableListOf<String>()
        for ((id, name) in sel) {
            try { index = index + (id to assets(id)) }
            catch (e: HttpException) { if (e.code == 400 || e.code == 404) missing += name else throw e }   // keep the local copies
        }
        val failed = withContext(Dispatchers.IO) {
            saveIndex()
            prune()
            val todo = wanted().filter { !file(it.id).exists() }
            var failed = 0
            for ((i, asset) in todo.withIndex()) {
                ensureActive()
                if (dir.usableSpace < MIN_FREE) throw IOException("Zu wenig freier Speicher auf der Box")
                withContext(Dispatchers.Main) { report("Bild ${i + 1} von ${todo.size} wird geladen …") }
                try { fetch(asset.id) } catch (e: HttpException) { if (e.code == 401 || e.code == 403) throw e else failed++ }
                if (i == 0) withContext(Dispatchers.Main) { onChanged?.invoke() }
            }
            failed
        }
        if (failed == 0) { pending = false; prefs.setLong("immich.lastSync", System.currentTimeMillis()) }
        report(when {
            missing.isNotEmpty() -> "Album nicht gefunden: ${missing.joinToString()}. Seine Bilder bleiben, bis du es abwählst."
            failed > 0 -> "$failed Bilder konnten nicht geladen werden, neuer Versuch später"
            else -> "Aktuell"
        })
    }

    /** Deletes local files that no selected album contains any more. */
    private fun prune() {
        val keep = wanted().map { "${it.id}.jpg" }.toHashSet() + indexFile.name
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    private suspend fun fetch(id: String) {
        val raw = File(dir, "$id.part"); val tmp = File(dir, "$id.tmp")
        try {
            Http.download("$server/api/assets/$id/thumbnail?size=preview", headers(), raw)
            val m = ctx.resources.displayMetrics
            val bm = ImageLoader.decode({ raw.inputStream() }, m.widthPixels, m.heightPixels, rgb565 = false) ?: throw HttpException(415, "Kein lesbares Bild")
            val (w, h) = ImmichPlan.targetSize(bm.width, bm.height, m.widthPixels, m.heightPixels)
            val scaled = if (w == bm.width && h == bm.height) bm else Bitmap.createScaledBitmap(bm, w, h, true)
            tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            if (scaled !== bm) scaled.recycle()
            bm.recycle()
            if (!tmp.renameTo(file(id))) throw IOException("Bild konnte nicht gespeichert werden")
        } finally { raw.delete(); tmp.delete() }
    }

    private fun report(s: String) { status = s; onProgress?.invoke() }

    fun errorText(e: Exception): String = when (e) {
        is HttpException -> when (e.code) {
            401 -> "API-Schlüssel ungültig"
            403 -> "Dem API-Schlüssel fehlt eine Berechtigung (album.read, asset.read, asset.view)"
            404 -> "Immich unter dieser Adresse nicht gefunden"
            else -> "Serverfehler ${e.code}"
        }
        is java.net.SocketTimeoutException, is java.net.ConnectException, is java.net.NoRouteToHostException, is java.net.SocketException -> "Server nicht erreichbar"
        is java.net.UnknownHostException -> "Adresse nicht gefunden"
        is javax.net.ssl.SSLException -> "Zertifikat nicht gültig"
        is org.json.JSONException -> "Unerwartete Antwort, Adresse prüfen"
        else -> e.message?.take(120) ?: "Fehler"
    }

    private companion object {
        const val KEY = "immich.key"
        const val TIMEOUT_MS = 8_000
        const val SYNC_EVERY_MS = 6 * 3_600_000L
        const val RETRY_MS = 10 * 60_000L
        const val MIN_FREE = 500L * 1024 * 1024
    }
}
