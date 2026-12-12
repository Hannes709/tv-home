package de.hannes.tvhome.content

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.secure.TokenVault
import de.hannes.tvhome.settings.Prefs
import de.hannes.tvhome.settings.SourceConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** How to open an item. Stored as JSON in the row cache. */
data class LaunchSpec(
    val action: String? = Intent.ACTION_VIEW,
    val data: String? = null,
    val pkg: String? = null,
    val component: String? = null,
    val extras: Map<String, String> = emptyMap(),
    /** App to open if nothing handles the intent. */
    val fallbackPkg: String? = null,
) {
    fun toIntent(): Intent {
        val i = Intent(action ?: Intent.ACTION_MAIN)
        data?.let { i.data = Uri.parse(it) }
        if (component != null) i.component = ComponentName.unflattenFromString(component) else if (pkg != null) i.setPackage(pkg)
        for ((k, v) in extras) i.putExtra(k, v)
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun toJson() = JSONObject().put("action", action).put("data", data).put("pkg", pkg)
        .put("component", component).put("fallback", fallbackPkg).put("extras", JSONObject(extras))

    companion object {
        fun fromJson(o: JSONObject) = LaunchSpec(
            o.optString("action").ifEmpty { null }, o.optString("data").ifEmpty { null },
            o.optString("pkg").ifEmpty { null }, o.optString("component").ifEmpty { null },
            o.optJSONObject("extras")?.let { e -> e.keys().asSequence().associateWith { e.getString(it) } } ?: emptyMap(),
            o.optString("fallback").ifEmpty { null },
        )

        fun app(pkg: String) = LaunchSpec(action = null, pkg = pkg)
    }
}

data class ContentItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val image: String? = null,
    /** 0..1, or <0 for none. */
    val progress: Float = -1f,
    val live: Boolean = false,
    val launch: LaunchSpec,
) {
    fun toJson() = JSONObject().put("id", id).put("title", title).put("subtitle", subtitle).put("image", image)
        .put("progress", progress.toDouble()).put("live", live).put("launch", launch.toJson())

    companion object {
        fun fromJson(o: JSONObject) = ContentItem(
            o.getString("id"), o.getString("title"), o.optString("subtitle"),
            o.optString("image").ifEmpty { null }, o.optDouble("progress", -1.0).toFloat(), o.optBoolean("live"),
            LaunchSpec.fromJson(o.getJSONObject("launch")),
        )
    }
}

data class ContentRow(val key: String, val title: String, val items: List<ContentItem>) {
    fun toJson() = JSONObject().put("key", key).put("title", title)
        .put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject) = ContentRow(o.getString("key"), o.getString("title"),
            o.getJSONArray("items").let { a -> (0 until a.length()).map { ContentItem.fromJson(a.getJSONObject(it)) } })
    }
}

data class SourceState(
    val rows: List<ContentRow> = emptyList(),
    val error: String? = null,
    val fetchedAt: Long = 0,
    val loading: Boolean = false,
)

/** [addedLater]: the row came with an update; switch it on for existing setups too if [defaultOn]. */
data class SubRow(val key: String, val label: String, val defaultOn: Boolean = true, val addedLater: Boolean = false)

/** One provider. Implementations only use official APIs and intents (see docs/CONTENT-SOURCES.md). */
abstract class ContentSource(protected val ctx: Context, protected val prefs: Prefs, protected val vault: TokenVault) {
    abstract val id: String
    abstract val name: String
    /** App that plays the content (shown if not installed). */
    abstract val appPackage: String?
    open val subRows: List<SubRow> = emptyList()
    open val defaultInterval = 30
    open val defaultEnabled = false

    val defaults get() = SourceConfig(enabled = defaultEnabled, intervalMin = defaultInterval,
        rows = subRows.filter { it.defaultOn }.map { it.key }.toSet())
    val config: SourceConfig get() {
        val c = prefs.sourceConfig(id, defaults)
        // Sub-rows added in a later version start with their default instead of "off".
        val seenKey = "source.$id.rowsSeen"
        val known = prefs.str(seenKey, "").split(',').filter { it.isNotEmpty() }.toSet()
        val all = subRows.map { it.key }
        if (known.containsAll(all)) return c
        val added = subRows.filter { it.key !in known && it.defaultOn && (known.isNotEmpty() || it.addedLater) }.map { it.key }
        prefs.setStr(seenKey, all.joinToString(","))
        if (added.isEmpty() || prefs.str("source.$id", "").isEmpty()) return c   // nothing new, or never configured: defaults apply
        return c.copy(rows = c.rows + added).also { prefs.setSourceConfig(id, it) }
    }

    /** Has everything it needs to fetch (server, sign-in, client id …). */
    abstract fun isConfigured(): Boolean
    /** Short status line for the settings screen. */
    abstract fun status(): String
    abstract suspend fun fetch(cfg: SourceConfig): List<ContentRow>
    open fun signOut() { vault.removePrefix("$id.") }
}

/**
 * Loads rows on demand (only while the home screen is visible), caches them on disk so the rows
 * appear instantly and offline, and never runs in the background.
 */
class ContentManager(private val ctx: Context, private val prefs: Prefs, private val vault: TokenVault) {
    val sources: List<ContentSource> = listOf(
        JellyfinSource(ctx, prefs, vault), YouTubeSource(ctx, prefs, vault), TwitchSource(ctx, prefs, vault),
        PlexSource(ctx, prefs, vault), PrimeSource(ctx, prefs, vault),
    )
    private val states = HashMap<String, SourceState>()
    private val jobs = HashMap<String, Job>()
    private val listeners = mutableSetOf<() -> Unit>()
    private val cacheDir = File(ctx.filesDir, "content").apply { mkdirs() }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun notifyChanged() = listeners.toList().forEach { it() }

    fun source(id: String) = sources.first { it.id == id }

    fun ordered(): List<ContentSource> {
        val order = prefs.sourceOrder
        return sources.sortedBy { s -> order.indexOf(s.id).let { if (it < 0) 100 + sources.indexOf(s) else it } }
    }

    fun move(id: String, delta: Int) {
        val ids = ordered().map { it.id }.toMutableList()
        val i = ids.indexOf(id)
        val j = (i + delta).coerceIn(0, ids.lastIndex)
        if (i == j) return
        ids.removeAt(i); ids.add(j, id)
        prefs.sourceOrder = ids
        notifyChanged()
    }

    fun state(id: String): SourceState = states.getOrPut(id) { readCache(id) }

    /** Rows to show, in the configured order. */
    fun visibleRows(): List<Pair<ContentSource, SourceState>> = ordered()
        .filter { it.config.enabled && it.config.visible && it.isConfigured() }
        .map { it to state(it.id) }

    /** Fetch every source whose data is older than its interval. Call from onResume only. */
    fun refreshStale(force: Boolean = false) {
        val scope = TvHomeApp.of(ctx).appScope
        for (s in sources) {
            val cfg = s.config
            if (!cfg.enabled || !cfg.visible || !s.isConfigured()) continue
            val st = state(s.id)
            val stale = System.currentTimeMillis() - st.fetchedAt > cfg.intervalMin * 60_000L
            if (!(force || stale) || jobs[s.id]?.isActive == true) continue
            states[s.id] = st.copy(loading = true)
            jobs[s.id] = scope.launch {
                val next = try {
                    val rows = withTimeout(20_000) { s.fetch(cfg) }
                    SourceState(rows = rows.map { r -> r.copy(items = r.items.take(cfg.limit)) }, fetchedAt = System.currentTimeMillis())
                } catch (e: Exception) {
                    Log.w("TvHome", "content ${s.id} failed", e)
                    // keep the cached rows, remember the error, retry after 5 minutes
                    state(s.id).copy(error = friendly(e), loading = false,
                        fetchedAt = System.currentTimeMillis() - cfg.intervalMin * 60_000L + 5 * 60_000L)
                }
                states[s.id] = next
                writeCache(s.id, next)
                notifyChanged()
            }
        }
        notifyChanged()
    }

    fun clear(id: String) {
        jobs[id]?.cancel()
        states[id] = SourceState()
        File(cacheDir, "$id.json").delete()
        notifyChanged()
    }

    private fun friendly(e: Exception): String = when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> "nicht erreichbar"
        is java.net.SocketTimeoutException, is kotlinx.coroutines.TimeoutCancellationException -> "Zeitüberschreitung"
        is de.hannes.tvhome.net.HttpException -> if (e.code == 401 || e.code == 403) "Anmeldung abgelaufen" else "Serverfehler ${e.code}"
        else -> e.message?.take(60) ?: "Fehler"
    }

    /** When TV Home was last installed/updated: caches from before may hold outdated launch links. */
    private val appUpdatedAt = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    private fun readCache(id: String): SourceState = runCatching {
        val o = JSONObject(File(cacheDir, "$id.json").readText())
        val at = o.getLong("at")
        SourceState(o.getJSONArray("rows").let { a -> (0 until a.length()).map { ContentRow.fromJson(a.getJSONObject(it)) } },
            o.optString("error").ifEmpty { null }, if (at < appUpdatedAt) 0L else at)   // 0 = refresh now
    }.getOrDefault(SourceState())

    private fun writeCache(id: String, s: SourceState) = runCatching {
        File(cacheDir, "$id.json").writeText(JSONObject().put("at", s.fetchedAt).put("error", s.error ?: "")
            .put("rows", JSONArray().apply { s.rows.forEach { put(it.toJson()) } }).toString())
    }
}
