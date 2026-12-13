package de.hannes.tvhome.content

import android.content.Context
import android.os.Build
import de.hannes.tvhome.net.Http
import de.hannes.tvhome.net.HttpException
import de.hannes.tvhome.secure.TokenVault
import de.hannes.tvhome.settings.Prefs
import de.hannes.tvhome.settings.SourceConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** What the sign-in screen shows: open [url] on a phone and enter [code]. */
data class AuthPrompt(val code: String, val url: String, val hint: String, val intervalSec: Int, val expiresAt: Long, val handle: String)

/** Sign-in without typing a password on the TV (device code, PIN or Quick Connect). */
interface DeviceAuth {
    /** null if something is missing; the message says what. */
    fun authBlocker(): String?
    suspend fun startAuth(): AuthPrompt
    /** true once signed in; false while pending; throws on failure. */
    suspend fun pollAuth(handle: String): Boolean
}

private fun installed(ctx: Context, pkg: String) = runCatching { ctx.packageManager.getApplicationInfo(pkg, 0); true }.getOrDefault(false)

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

/** ISO-8601 duration as used by the YouTube API ("PT1H2M3S", "P1DT2H") in seconds, null if unparsable. */
internal fun isoDurationSeconds(d: String): Long? {
    val m = Regex("""^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""").matchEntire(d) ?: return null
    val (days, h, min, sec) = m.destructured
    return listOf(days to 86400L, h to 3600L, min to 60L, sec to 1L).sumOf { (v, f) -> (v.toLongOrNull() ?: 0L) * f }
}

// ================================================================ Jellyfin ===================
/**
 * Jellyfin REST API (official, documented at api.jellyfin.org). Sign-in with Quick Connect.
 * Items open in the Jellyfin Android TV app via its StartupActivity "ItemId" extra.
 */
class JellyfinSource(ctx: Context, prefs: Prefs, vault: TokenVault) : ContentSource(ctx, prefs, vault), DeviceAuth {
    override val id = "jellyfin"
    override val name = "Jellyfin"
    override val appPackage = "org.jellyfin.androidtv"
    override val defaultEnabled = true
    override val defaultInterval = 15
    override val subRows = listOf(
        SubRow("resume", "Weiterschauen"), SubRow("nextup", "Nächste Folgen"),
        SubRow("latest", "Zuletzt hinzugefügt"), SubRow("suggestions", "Empfehlungen"))

    var server: String
        get() = prefs.str("jellyfin.server", "")
        set(v) = prefs.setStr("jellyfin.server", v.trim().trimEnd('/').let { if (it.isEmpty() || "://" in it) it else "http://$it" })
    private val userId get() = prefs.str("jellyfin.userId", "")
    private val token get() = vault.get("jellyfin.token")
    private val deviceId: String get() = prefs.str("jellyfin.deviceId", "").ifEmpty {
        UUID.randomUUID().toString().also { prefs.setStr("jellyfin.deviceId", it) }
    }

    override fun isConfigured() = server.isNotEmpty() && userId.isNotEmpty() && token != null
    override fun status() = when {
        server.isEmpty() -> "Kein Server eingetragen"
        !isConfigured() -> "Nicht angemeldet"
        else -> "Angemeldet als ${prefs.str("jellyfin.userName", "?")}"
    }

    private fun auth(tok: String? = token): Map<String, String> {
        val base = "MediaBrowser Client=\"TV Home\", Device=\"${Build.MODEL}\", DeviceId=\"$deviceId\", Version=\"1.0.0\""
        return mapOf("Authorization" to if (tok != null) "$base, Token=\"$tok\"" else base)
    }

    override fun authBlocker() = if (server.isEmpty()) "Zuerst die Server-Adresse eintragen." else null

    override suspend fun startAuth(): AuthPrompt {
        Http.json("$server/System/Info/Public")      // fails early with a clear error if the URL is wrong
        val o = try { Http.json("$server/QuickConnect/Initiate", "POST", auth(null), "") }
        catch (e: HttpException) { throw IllegalStateException("Quick Connect ist auf dem Server deaktiviert (Dashboard > Allgemein).") }
        return AuthPrompt(o.getString("Code"), "Jellyfin-App oder Web: Profil > Quick Connect",
            "Den Code in einer angemeldeten Jellyfin-App unter Profil > Quick Connect eingeben.",
            3, System.currentTimeMillis() + 10 * 60_000, o.getString("Secret"))
    }

    override suspend fun pollAuth(handle: String): Boolean {
        val st = Http.json("$server/QuickConnect/Connect?secret=${Http.enc(handle)}", headers = auth(null))
        if (!st.optBoolean("Authenticated")) return false
        val r = Http.json("$server/Users/AuthenticateWithQuickConnect", "POST", auth(null), JSONObject().put("Secret", handle).toString())
        vault.put("jellyfin.token", r.getString("AccessToken"))
        prefs.setStr("jellyfin.userId", r.getJSONObject("User").getString("Id"))
        prefs.setStr("jellyfin.userName", r.getJSONObject("User").optString("Name"))
        return true
    }

    override fun signOut() {
        super.signOut()
        prefs.remove("jellyfin.userId"); prefs.remove("jellyfin.userName")
    }

    /** Newer servers (10.9+) use /UserItems and /Items, older ones /Users/{id}/…; try both. */
    private suspend fun get(path: String, legacy: String): JSONObject = try {
        Http.json("$server$path", headers = auth())
    } catch (e: HttpException) {
        if (e.code != 404) throw e
        val t = Http.request("$server$legacy", headers = auth())
        if (t.trimStart().startsWith("[")) JSONObject().put("Items", JSONArray(t)) else JSONObject(t)
    }

    private suspend fun items(path: String, legacy: String): List<JSONObject> {
        val o = get(path, legacy)
        return o.optJSONArray("Items")?.objects() ?: emptyList()
    }

    override suspend fun fetch(cfg: SourceConfig): List<ContentRow> {
        val u = userId
        val n = cfg.limit
        val f = "&fields=PrimaryImageAspectRatio,ParentId&enableImageTypes=Primary,Backdrop,Thumb&imageTypeLimit=1"
        val rows = mutableListOf<ContentRow>()
        if ("resume" in cfg.rows) rows += row("resume", "Jellyfin · Weiterschauen",
            items("/UserItems/Resume?userId=$u&limit=$n&mediaTypes=Video$f", "/Users/$u/Items/Resume?limit=$n&mediaTypes=Video$f"))
        if ("nextup" in cfg.rows) rows += row("nextup", "Jellyfin · Nächste Folgen",
            items("/Shows/NextUp?userId=$u&limit=$n$f", "/Shows/NextUp?userId=$u&limit=$n$f"))
        if ("latest" in cfg.rows) {
            val t = Http.request("$server/Items/Latest?userId=$u&limit=$n&groupItems=true$f", headers = auth())
            rows += row("latest", "Jellyfin · Zuletzt hinzugefügt", JSONArray(t).objects())
        }
        if ("suggestions" in cfg.rows) rows += row("suggestions", "Jellyfin · Empfehlungen",
            items("/Items/Suggestions?userId=$u&limit=$n&mediaType=Video&type=Movie,Series", "/Users/$u/Suggestions?limit=$n&mediaType=Video&type=Movie,Series"))
        return rows.filter { it.items.isNotEmpty() }
    }

    private fun row(key: String, title: String, items: List<JSONObject>) = ContentRow("jellyfin:$key", title, items.map { toItem(it) })

    private fun toItem(o: JSONObject): ContentItem {
        val id = o.getString("Id")
        val type = o.optString("Type")
        val title = if (type == "Episode") o.optString("SeriesName", o.optString("Name")) else o.optString("Name")
        val sub = when (type) {
            "Episode" -> "S${o.optInt("ParentIndexNumber")}:E${o.optInt("IndexNumber")} · ${o.optString("Name")}"
            "Movie" -> o.optInt("ProductionYear").takeIf { it > 0 }?.toString() ?: "Film"
            "Series" -> "Serie"
            else -> type
        }
        val tags = o.optJSONObject("ImageTags")
        val img = when {
            tags?.has("Thumb") == true -> "$server/Items/$id/Images/Thumb?fillWidth=440&quality=80&tag=${tags.getString("Thumb")}"
            (o.optJSONArray("BackdropImageTags")?.length() ?: 0) > 0 -> "$server/Items/$id/Images/Backdrop/0?fillWidth=440&quality=80"
            o.has("ParentThumbItemId") -> "$server/Items/${o.getString("ParentThumbItemId")}/Images/Thumb?fillWidth=440&quality=80"
            o.has("ParentBackdropItemId") -> "$server/Items/${o.getString("ParentBackdropItemId")}/Images/Backdrop/0?fillWidth=440&quality=80"
            tags?.has("Primary") == true -> "$server/Items/$id/Images/Primary?fillHeight=250&quality=80"
            else -> null
        }
        val pct = o.optJSONObject("UserData")?.optDouble("PlayedPercentage", -1.0) ?: -1.0
        return ContentItem(id, title, sub, img, if (pct > 0) (pct / 100).toFloat() else -1f, launch = LaunchSpec(
            action = "android.intent.action.MAIN",
            component = "org.jellyfin.androidtv/org.jellyfin.androidtv.ui.startup.StartupActivity",
            extras = mapOf("ItemId" to id), fallbackPkg = appPackage))
    }
}

// ================================================================ Twitch =====================
/**
 * Twitch Helix API (dev.twitch.tv/docs/api). Needs your own (free) application Client-ID of type
 * "Public" and the Device Code Grant Flow. Streams open via twitch://stream/<login> in the Twitch app.
 */
class TwitchSource(ctx: Context, prefs: Prefs, vault: TokenVault) : ContentSource(ctx, prefs, vault), DeviceAuth {
    override val id = "twitch"
    override val name = "Twitch"
    override val appPackage = "tv.twitch.android.app"
    override val defaultInterval = 5
    override val subRows = listOf(SubRow("followed", "Gefolgt & live"), SubRow("top", "Beliebt (live)", defaultOn = false))
    private val scopes = "user:read:follows"

    var clientId: String
        get() = prefs.str("twitch.clientId", "")
        set(v) = prefs.setStr("twitch.clientId", v.trim())
    var language: String
        get() = prefs.str("twitch.language", "de")
        set(v) = prefs.setStr("twitch.language", v.trim())

    override fun isConfigured() = clientId.isNotEmpty() && vault.get("twitch.access") != null
    override fun status() = when {
        clientId.isEmpty() -> "Keine Client-ID eingetragen"
        !isConfigured() -> "Nicht angemeldet"
        else -> "Angemeldet als ${prefs.str("twitch.login", "?")}"
    }
    override fun authBlocker() = if (clientId.isEmpty()) "Zuerst die Twitch-Client-ID eintragen (siehe Anleitung)." else null

    override suspend fun startAuth(): AuthPrompt {
        val o = Http.json("https://id.twitch.tv/oauth2/device", "POST", body = Http.form("client_id" to clientId, "scopes" to scopes),
            contentType = "application/x-www-form-urlencoded")
        return AuthPrompt(o.getString("user_code"), o.getString("verification_uri"), "Auf dem Handy öffnen und den Code bestätigen.",
            o.optInt("interval", 5), System.currentTimeMillis() + o.optLong("expires_in", 1800) * 1000, o.getString("device_code"))
    }

    override suspend fun pollAuth(handle: String): Boolean {
        val o = try {
            Http.json("https://id.twitch.tv/oauth2/token", "POST", body = Http.form("client_id" to clientId, "scopes" to scopes,
                "device_code" to handle, "grant_type" to "urn:ietf:params:oauth:grant-type:device_code"),
                contentType = "application/x-www-form-urlencoded")
        } catch (e: HttpException) {
            if (e.message?.contains("authorization_pending") == true || e.message?.contains("slow_down") == true) return false
            throw e
        }
        saveTokens(o)
        val me = api("https://api.twitch.tv/helix/users").getJSONArray("data").getJSONObject(0)
        prefs.setStr("twitch.userId", me.getString("id"))
        prefs.setStr("twitch.login", me.getString("login"))
        return true
    }

    private fun saveTokens(o: JSONObject) {
        vault.put("twitch.access", o.getString("access_token"))
        o.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { vault.put("twitch.refresh", it) }
    }

    private suspend fun api(url: String, retry: Boolean = true): JSONObject = try {
        Http.json(url, headers = mapOf("Client-Id" to clientId, "Authorization" to "Bearer ${vault.get("twitch.access")}"))
    } catch (e: HttpException) {
        val refresh = vault.get("twitch.refresh")
        if (e.code != 401 || !retry || refresh == null) throw e
        saveTokens(Http.json("https://id.twitch.tv/oauth2/token", "POST", body = Http.form("client_id" to clientId,
            "grant_type" to "refresh_token", "refresh_token" to refresh), contentType = "application/x-www-form-urlencoded"))
        api(url, retry = false)
    }

    override fun signOut() { super.signOut(); prefs.remove("twitch.userId"); prefs.remove("twitch.login") }

    override suspend fun fetch(cfg: SourceConfig): List<ContentRow> {
        val rows = mutableListOf<ContentRow>()
        if ("followed" in cfg.rows) rows += ContentRow("twitch:followed", "Twitch · Gefolgt & live",
            api("https://api.twitch.tv/helix/streams/followed?user_id=${prefs.str("twitch.userId", "")}&first=${cfg.limit}")
                .getJSONArray("data").objects().map(::toItem))
        if ("top" in cfg.rows) {
            val lang = language.takeIf { it.isNotEmpty() }?.let { "&language=$it" } ?: ""
            rows += ContentRow("twitch:top", "Twitch · Beliebt",
                api("https://api.twitch.tv/helix/streams?first=${cfg.limit}$lang").getJSONArray("data").objects().map(::toItem))
        }
        return rows.filter { it.items.isNotEmpty() }
    }

    private fun toItem(o: JSONObject): ContentItem {
        val login = o.getString("user_login")
        val streamer = o.optString("user_name", login)
        val title = o.optString("title").trim().ifEmpty { streamer }
        // Title line: what the stream is about; second line: who, what game, how many watch.
        return ContentItem(o.getString("id"), title,
            listOf(streamer, o.optString("game_name"), "${o.optInt("viewer_count")} Zuschauer").filter { it.isNotEmpty() }.joinToString(" · "),
            o.optString("thumbnail_url").replace("{width}", "440").replace("{height}", "248"),
            live = true, launch = streamLaunch(login))
    }

    /**
     * The Android TV Twitch app (tv.twitch.android.app 13.x) only handles twitch:// links, not
     * https://www.twitch.tv/…, so use twitch://stream/<login> when it is installed; otherwise give
     * the web link to whatever can open it.
     */
    private fun streamLaunch(login: String): LaunchSpec =
        if (installed(ctx, appPackage)) LaunchSpec(data = "twitch://stream/$login", pkg = appPackage, fallbackPkg = appPackage)
        else LaunchSpec(data = "https://www.twitch.tv/$login")
}

// ================================================================ YouTube ====================
/**
 * YouTube Data API v3 with OAuth for TVs and limited-input devices (scope youtube.readonly).
 * The API offers no personal home feed and no watch history. What it does offer, and what is used:
 *  - uploads of your subscriptions, split by videos.list's liveBroadcastContent into "live now" and
 *    "new videos" (upcoming premieres/streams are left out),
 *  - "Empfohlen": the regional most-popular chart in the categories your subscriptions post in,
 *    without channels you already follow (an approximation, labelled as such in the settings),
 *  - the regional most-popular chart.
 * Videos open in SmartTube (falls back to YouTube).
 */
class YouTubeSource(ctx: Context, prefs: Prefs, vault: TokenVault) : ContentSource(ctx, prefs, vault), DeviceAuth {
    override val id = "youtube"
    override val name = "YouTube / SmartTube"
    override val appPackage = "org.smarttube.stable"
    override val defaultInterval = 60
    override val subRows = listOf(
        SubRow("live", "Live von deinen Abos", addedLater = true),
        SubRow("subs", "Neue Videos deiner Abos"),
        SubRow("recommended", "Empfohlen: Videos (Beliebtes in deinen Themen, ohne deine Abos)", addedLater = true),
        SubRow("recshorts", "Empfohlen: Shorts", addedLater = true),
        SubRow("popular", "Beliebt in Deutschland", defaultOn = false),
    )
    private val scope = "https://www.googleapis.com/auth/youtube.readonly"

    var clientId: String
        get() = prefs.str("youtube.clientId", "")
        set(v) = prefs.setStr("youtube.clientId", v.trim())
    var clientSecret: String
        get() = vault.get("youtube.clientSecret") ?: ""
        set(v) = vault.put("youtube.clientSecret", v.trim())
    var region: String
        get() = prefs.str("youtube.region", "DE")
        set(v) = prefs.setStr("youtube.region", v.trim().uppercase())

    override fun isConfigured() = clientId.isNotEmpty() && vault.get("youtube.refresh") != null
    override fun status() = when {
        clientId.isEmpty() || clientSecret.isEmpty() -> "Kein OAuth-Client eingetragen"
        !isConfigured() -> "Nicht angemeldet"
        else -> "Angemeldet"
    }
    override fun authBlocker() = if (clientId.isEmpty() || clientSecret.isEmpty()) "Zuerst Client-ID und Client-Secret eintragen (siehe Anleitung)." else null

    override suspend fun startAuth(): AuthPrompt {
        val o = Http.json("https://oauth2.googleapis.com/device/code", "POST", body = Http.form("client_id" to clientId, "scope" to scope),
            contentType = "application/x-www-form-urlencoded")
        return AuthPrompt(o.getString("user_code"), o.getString("verification_url"), "Auf dem Handy öffnen, Code eingeben und Lesezugriff erlauben.",
            o.optInt("interval", 5), System.currentTimeMillis() + o.optLong("expires_in", 1800) * 1000, o.getString("device_code"))
    }

    override suspend fun pollAuth(handle: String): Boolean {
        val o = try {
            Http.json("https://oauth2.googleapis.com/token", "POST", body = Http.form("client_id" to clientId,
                "client_secret" to clientSecret, "device_code" to handle, "grant_type" to "urn:ietf:params:oauth:grant-type:device_code"),
                contentType = "application/x-www-form-urlencoded")
        } catch (e: HttpException) {
            if (e.code == 428 || e.message?.contains("authorization_pending") == true || e.message?.contains("slow_down") == true) return false
            throw e
        }
        vault.put("youtube.access", o.getString("access_token"))
        vault.put("youtube.refresh", o.getString("refresh_token"))
        prefs.setLong("youtube.expires", System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000)
        return true
    }

    private suspend fun accessToken(): String {
        val t = vault.get("youtube.access")
        if (t != null && System.currentTimeMillis() < prefs.long("youtube.expires", 0) - 60_000) return t
        val o = Http.json("https://oauth2.googleapis.com/token", "POST", body = Http.form("client_id" to clientId,
            "client_secret" to clientSecret, "refresh_token" to (vault.get("youtube.refresh") ?: ""), "grant_type" to "refresh_token"),
            contentType = "application/x-www-form-urlencoded")
        vault.put("youtube.access", o.getString("access_token"))
        prefs.setLong("youtube.expires", System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000)
        return o.getString("access_token")
    }

    private suspend fun api(path: String): JSONObject =
        Http.json("https://www.googleapis.com/youtube/v3/$path", headers = mapOf("Authorization" to "Bearer ${accessToken()}"))

    override fun signOut() {
        val secret = clientSecret
        super.signOut()
        if (secret.isNotEmpty()) clientSecret = secret   // the client secret is configuration, keep it
    }

    override suspend fun fetch(cfg: SourceConfig): List<ContentRow> = coroutineScope {
        val rows = mutableListOf<ContentRow>()
        val wantSubs = "subs" in cfg.rows || "live" in cfg.rows || "recommended" in cfg.rows
        var subscribed = emptySet<String>()
        var subVideos = emptyList<JSONObject>()      // videos.list items of recent uploads, newest first
        if (wantSubs) {
            val channels = api("subscriptions?part=snippet&mine=true&maxResults=50&order=relevance")
                .getJSONArray("items").objects().map { it.getJSONObject("snippet").getJSONObject("resourceId").getString("channelId") }
            subscribed = channels.toSet()
            val gate = Semaphore(4)
            val ids = channels.take(30).map { ch ->       // quota: 1 unit per call
                async { runCatching { gate.withPermit {
                    api("playlistItems?part=contentDetails&maxResults=3&playlistId=UU${ch.removePrefix("UC")}").getJSONArray("items").objects()
                        .mapNotNull { it.optJSONObject("contentDetails")?.optString("videoId")?.ifEmpty { null } }
                } }.getOrDefault(emptyList()) }
            }.flatMap { it.await() }.distinct()
            // videos.list tells live/upcoming/none and the category: 1 unit per 50 videos
            subVideos = ids.chunked(50).flatMap { chunk ->
                runCatching { api("videos?part=snippet&id=${chunk.joinToString(",")}").getJSONArray("items").objects() }.getOrDefault(emptyList())
            }.sortedByDescending { it.getJSONObject("snippet").optString("publishedAt") }
        }
        fun broadcast(v: JSONObject) = v.getJSONObject("snippet").optString("liveBroadcastContent", "none")
        if ("live" in cfg.rows) {
            rows += ContentRow("youtube:live", "YouTube · Live von deinen Abos",
                subVideos.filter { broadcast(it) == "live" }.take(cfg.limit).map { video(it.getString("id"), it.getJSONObject("snippet"), live = true) })
        }
        if ("subs" in cfg.rows) {
            rows += ContentRow("youtube:subs", "YouTube · Neue Videos deiner Abos",
                subVideos.filter { broadcast(it) == "none" }.take(cfg.limit).map { video(it.getString("id"), it.getJSONObject("snippet")) })
        }
        if ("recommended" in cfg.rows || "recshorts" in cfg.rows) {
            val rec = recommended(subVideos, subscribed)
            val (shorts, videos) = rec.partition(::isShort)
            fun items(l: List<JSONObject>) = l.take(cfg.limit).map { video(it.getString("id"), it.getJSONObject("snippet")) }
            if ("recommended" in cfg.rows) rows += ContentRow("youtube:recommended", "YouTube · Empfohlen", items(videos))
            if ("recshorts" in cfg.rows) rows += ContentRow("youtube:recshorts", "YouTube · Empfohlene Shorts", items(shorts))
        }
        if ("popular" in cfg.rows) {
            rows += ContentRow("youtube:popular", "YouTube · Beliebt", api("videos?part=snippet&chart=mostPopular&regionCode=$region&maxResults=${cfg.limit}")
                .getJSONArray("items").objects().map { video(it.getString("id"), it.getJSONObject("snippet")) })
        }
        rows.filter { it.items.isNotEmpty() }
    }

    /**
     * Most popular videos in the (up to three) categories your subscriptions post in most, without
     * channels you already subscribe to, interleaved. Some categories have no chart: skipped.
     * One call per category (1 unit each, up to 50 videos).
     */
    private suspend fun recommended(subVideos: List<JSONObject>, subscribed: Set<String>): List<JSONObject> = coroutineScope {
        val cats = subVideos.mapNotNull { it.getJSONObject("snippet").optString("categoryId").ifEmpty { null } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
        val perCat = cats.map { cat ->
            async { runCatching {
                api("videos?part=snippet,contentDetails&chart=mostPopular&regionCode=$region&videoCategoryId=$cat&maxResults=50").getJSONArray("items").objects()
                    .filter { it.getJSONObject("snippet").optString("channelId") !in subscribed }
            }.getOrDefault(emptyList()) }
        }.map { it.await() }
        val out = LinkedHashMap<String, JSONObject>()
        val longest = perCat.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) for (list in perCat) list.getOrNull(i)?.let { out.putIfAbsent(it.getString("id"), it) }
        out.values.toList()
    }

    /**
     * The API has no "is a Short" flag. Heuristic: at most 3 minutes long (YouTube's Shorts limit)
     * or tagged #shorts in title/description. A normal video of up to 3 minutes can land among the
     * Shorts; that is documented.
     */
    private fun isShort(v: JSONObject): Boolean {
        val sn = v.getJSONObject("snippet")
        if ((sn.optString("title") + " " + sn.optString("description")).contains("#shorts", ignoreCase = true)) return true
        val secs = isoDurationSeconds(v.optJSONObject("contentDetails")?.optString("duration") ?: return false) ?: return false
        return secs in 1..180
    }

    private fun video(id: String, s: JSONObject, live: Boolean = false): ContentItem {
        val thumbs = s.optJSONObject("thumbnails")
        val img = (thumbs?.optJSONObject("high") ?: thumbs?.optJSONObject("medium") ?: thumbs?.optJSONObject("default"))?.optString("url")
        val player = if (installed(ctx, appPackage)) appPackage else "com.google.android.youtube.tv"
        return ContentItem(id, s.optString("title"),
            listOf(s.optString("videoOwnerChannelTitle").ifEmpty { s.optString("channelTitle") }, if (live) "" else ago(s.optString("publishedAt"))).filter { it.isNotEmpty() }.joinToString(" · "),
            img, live = live, launch = LaunchSpec(data = "https://www.youtube.com/watch?v=$id", pkg = player))
    }

    private fun ago(iso: String): String = runCatching {
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val h = (System.currentTimeMillis() - f.parse(iso.take(19))!!.time) / 3_600_000
        when { h < 1 -> "gerade eben"; h < 24 -> "vor $h Std."; else -> "vor ${h / 24} Tg." }
    }.getOrDefault("")
}

// ================================================================ Plex =======================
/**
 * Plex: PIN sign-in via plex.tv/link (official flow for third-party apps), then the server's
 * "On Deck" and "Recently Added". Opens the Plex app (Plex offers no documented item deep link).
 */
class PlexSource(ctx: Context, prefs: Prefs, vault: TokenVault) : ContentSource(ctx, prefs, vault), DeviceAuth {
    override val id = "plex"
    override val name = "Plex"
    override val appPackage = "com.plexapp.android"
    override val subRows = listOf(SubRow("ondeck", "Weiterschauen"), SubRow("recent", "Zuletzt hinzugefügt"))

    private val clientIdent: String get() = prefs.str("plex.clientIdent", "").ifEmpty {
        UUID.randomUUID().toString().also { prefs.setStr("plex.clientIdent", it) }
    }
    private val headers get() = mapOf("X-Plex-Product" to "TV Home", "X-Plex-Client-Identifier" to clientIdent,
        "X-Plex-Device" to Build.MODEL, "X-Plex-Platform" to "Android")

    override fun isConfigured() = vault.get("plex.serverToken") != null && prefs.str("plex.servers", "").isNotEmpty()
    override fun status() = if (isConfigured()) "Server: ${prefs.str("plex.serverName", "?")}" else "Nicht angemeldet"
    override fun authBlocker(): String? = null

    override suspend fun startAuth(): AuthPrompt {
        val o = Http.json("https://plex.tv/api/v2/pins", "POST", headers, Http.form("strong" to "false"), "application/x-www-form-urlencoded")
        return AuthPrompt(o.getString("code"), "plex.tv/link", "Auf dem Handy plex.tv/link öffnen, anmelden und den Code eingeben.",
            3, System.currentTimeMillis() + 15 * 60_000, o.getLong("id").toString())
    }

    override suspend fun pollAuth(handle: String): Boolean {
        val o = Http.json("https://plex.tv/api/v2/pins/$handle", headers = headers)
        val token = o.optString("authToken").takeIf { it.isNotEmpty() && it != "null" } ?: return false
        vault.put("plex.userToken", token)
        val res = Http.jsonArray("https://plex.tv/api/v2/resources?includeHttps=1&includeRelay=0", headers + ("X-Plex-Token" to token))
        val server = res.objects().firstOrNull { it.optString("provides").contains("server") }
            ?: throw IllegalStateException("Kein Plex-Server in diesem Konto gefunden.")
        val conns = server.getJSONArray("connections").objects().sortedByDescending { it.optBoolean("local") }.map { it.getString("uri") }
        vault.put("plex.serverToken", server.optString("accessToken").ifEmpty { token })
        prefs.setStr("plex.servers", JSONArray(conns).toString())
        prefs.setStr("plex.serverName", server.optString("name"))
        return true
    }

    override fun signOut() { super.signOut(); prefs.remove("plex.servers"); prefs.remove("plex.serverName") }

    override suspend fun fetch(cfg: SourceConfig): List<ContentRow> {
        val token = vault.get("plex.serverToken")!!
        val bases = JSONArray(prefs.str("plex.servers", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } }
        var last: Exception? = null
        for (base in listOfNotNull(prefs.str("plex.lastBase", "").ifEmpty { null }) + bases) {
            try {
                val h = headers + ("X-Plex-Token" to token)
                val rows = mutableListOf<ContentRow>()
                val page = "X-Plex-Container-Start=0&X-Plex-Container-Size=${cfg.limit}"
                if ("ondeck" in cfg.rows) rows += ContentRow("plex:ondeck", "Plex · Weiterschauen",
                    meta(Http.json("$base/library/onDeck?$page", headers = h)).map { item(base, token, it) })
                if ("recent" in cfg.rows) rows += ContentRow("plex:recent", "Plex · Zuletzt hinzugefügt",
                    meta(Http.json("$base/library/recentlyAdded?$page", headers = h)).map { item(base, token, it) })
                prefs.setStr("plex.lastBase", base)
                return rows.filter { it.items.isNotEmpty() }
            } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException("Kein Server erreichbar")
    }

    private fun meta(o: JSONObject) = o.optJSONObject("MediaContainer")?.optJSONArray("Metadata")?.objects() ?: emptyList()

    private fun item(base: String, token: String, m: JSONObject): ContentItem {
        val art = m.optString("art").ifEmpty { m.optString("grandparentArt") }.ifEmpty { m.optString("thumb") }
        val img = if (art.isEmpty()) null else "$base/photo/:/transcode?width=440&height=248&minSize=1&upscale=1&url=${Http.enc(art)}&X-Plex-Token=$token"
        val dur = m.optLong("duration"); val off = m.optLong("viewOffset")
        val title = m.optString("grandparentTitle").ifEmpty { m.optString("title") }
        val sub = if (m.optString("type") == "episode") "S${m.optInt("parentIndex")}:E${m.optInt("index")} · ${m.optString("title")}"
            else m.optInt("year").takeIf { it > 0 }?.toString() ?: ""
        return ContentItem(m.optString("ratingKey"), title, sub, img, if (dur > 0 && off > 0) off.toFloat() / dur else -1f,
            launch = LaunchSpec.app(appPackage))
    }
}

// ================================================================ Prime Video ================
/**
 * Amazon offers no public API for Prime Video recommendations or watch progress, and reading the
 * Prime Video channel from the system TV provider needs a permission only system apps get.
 * So this "row" is just a clearly labelled shortcut into the app.
 */
class PrimeSource(ctx: Context, prefs: Prefs, vault: TokenVault) : ContentSource(ctx, prefs, vault) {
    override val id = "prime"
    override val name = "Prime Video"
    override val appPackage = "com.amazon.amazonvideo.livingroom"
    override val defaultInterval = 24 * 60

    override fun isConfigured() = installed(ctx, appPackage)
    override fun status() = if (isConfigured()) "Nur App-Verknüpfung (keine offene Schnittstelle)" else "App nicht installiert"

    override suspend fun fetch(cfg: SourceConfig) = listOf(ContentRow("prime:app", "Prime Video", listOf(
        ContentItem("prime-open", "Prime Video öffnen", "Empfehlungen gibt es nur in der App", null, launch = LaunchSpec.app(appPackage)))))
}
