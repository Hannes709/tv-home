package de.hannes.tvhome.settings

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * All launcher settings in one SharedPreferences file ("settings"). It lives in the app's data
 * directory, so it survives reboots and app updates (not uninstalling).
 *
 * Credentials never go here; see [de.hannes.tvhome.secure.TokenVault].
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val listeners = mutableSetOf<() -> Unit>()
    private val spListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> listeners.toList().forEach { it() } }

    init {
        sp.registerOnSharedPreferenceChangeListener(spListener)
        migrate()
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }

    private fun migrate() {
        val v = sp.getInt(K_SCHEMA, 0)
        if (v < SCHEMA) sp.edit().putInt(K_SCHEMA, SCHEMA).apply()
    }

    // ---- generic helpers ----------------------------------------------------------------------
    fun bool(key: String, def: Boolean) = sp.getBoolean(key, def)
    fun setBool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()
    fun int(key: String, def: Int) = sp.getInt(key, def)
    fun setInt(key: String, v: Int) = sp.edit().putInt(key, v).apply()
    fun str(key: String, def: String) = sp.getString(key, def) ?: def
    fun setStr(key: String, v: String) = sp.edit().putString(key, v).apply()
    fun long(key: String, def: Long) = sp.getLong(key, def)
    fun setLong(key: String, v: Long) = sp.edit().putLong(key, v).apply()
    fun remove(key: String) = sp.edit().remove(key).apply()

    private fun list(key: String): List<String> {
        val raw = sp.getString(key, null) ?: return emptyList()
        return runCatching { JSONArray(raw).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
    }
    private fun setList(key: String, v: List<String>) = sp.edit().putString(key, JSONArray(v).toString()).apply()

    // ---- favorites ----------------------------------------------------------------------------
    val favoritesInitialized get() = sp.contains(K_FAVORITES)
    var favorites: List<String>
        get() = list(K_FAVORITES)
        set(v) = setList(K_FAVORITES, v.distinct())

    fun isFavorite(pkg: String) = pkg in favorites
    fun addFavorite(pkg: String) { if (!isFavorite(pkg)) favorites = favorites + pkg }
    fun removeFavorite(pkg: String) { favorites = favorites - pkg }
    fun moveFavorite(pkg: String, delta: Int): Int {
        val l = favorites.toMutableList()
        val i = l.indexOf(pkg)
        if (i < 0) return -1
        val j = (i + delta).coerceIn(0, l.lastIndex)
        if (i == j) return i
        l.removeAt(i); l.add(j, pkg)
        favorites = l
        return j
    }

    // ---- hidden apps (only hidden in launcher lists; nothing is disabled) ----------------------
    var hidden: Set<String>
        get() = list(K_HIDDEN).toSet()
        set(v) = setList(K_HIDDEN, v.sorted())

    fun setHidden(pkg: String, h: Boolean) { hidden = if (h) hidden + pkg else hidden - pkg }

    // ---- appearance ---------------------------------------------------------------------------
    var themeMode by StrPref(K_THEME, "dark")            // dark | light
    var colorMode by StrPref(K_COLOR_MODE, "dynamic")    // dynamic | fixed
    var accentColor by IntPref(K_ACCENT, 0xFF8AB4F8.toInt())
    var fixedBgColor by IntPref(K_FIXED_BG, 0xFF101418.toInt())

    // ---- clock / weather ----------------------------------------------------------------------
    var clock24h by BoolPref(K_CLOCK24, true)
    var weatherEnabled by BoolPref(K_WEATHER_ON, false)
    var weatherPlace by StrPref(K_WEATHER_PLACE, "")
    var weatherLat by StrPref(K_WEATHER_LAT, "")
    var weatherLon by StrPref(K_WEATHER_LON, "")
    var weatherFahrenheit by BoolPref(K_WEATHER_F, false)

    // ---- wallpaper ----------------------------------------------------------------------------
    /** Selected picture sources (see WallpaperSources.sources); empty = plain colour. */
    var wallpaperSources: Set<String>
        get() = if (sp.contains(K_WP_SOURCES)) list(K_WP_SOURCES).toSet() else sourcesFromOld(str(K_WP_SOURCE, "landscape"))
        set(v) = setList(K_WP_SOURCES, v.sorted())
    var wallpaperAuto by BoolPref(K_WP_AUTO, true)
    var wallpaperIntervalMin by IntPref(K_WP_INTERVAL, 15)
    var wallpaperBrightness by IntPref(K_WP_BRIGHT, 100)        // 30..100 %
    var wallpaperDim by IntPref(K_WP_DIM, 35)                   // 0..80 %
    var wallpaperFit by StrPref(K_WP_FIT, "crop")               // crop | fit
    var wallpaperCurrent by StrPref(K_WP_CURRENT, "")
    var wallpaperExcluded: Set<String>
        get() = list(K_WP_EXCLUDED).toSet()
        set(v) = setList(K_WP_EXCLUDED, v.sorted())

    // ---- animations ---------------------------------------------------------------------------
    var animEnabled by BoolPref(K_ANIM, true)
    var animSpeed by IntPref(K_ANIM_SPEED, 100)                 // 50..200 % (höher = schneller)
    var animFocus by BoolPref(K_ANIM_FOCUS, true)
    var animSections by BoolPref(K_ANIM_SECTIONS, true)
    var animMenu by BoolPref(K_ANIM_MENU, true)
    var animRows by BoolPref(K_ANIM_ROWS, true)
    var focusScale by IntPref(K_FOCUS_SCALE, 110)               // 100..120 %
    /** Vertical position of the favourites row (top of the row, % of screen height). */
    var favoritesPosition by IntPref(K_FAV_POS, 66)              // 40..75 %

    // ---- app menu -----------------------------------------------------------------------------
    var appMenuColumns by IntPref(K_MENU_COLS, 5)
    var appMenuShowNames by BoolPref(K_MENU_NAMES, true)

    // ---- content rows -------------------------------------------------------------------------
    var contentShowErrors by BoolPref(K_CONTENT_ERRORS, true)
    var contentContinueRow by BoolPref("content.mix.continue", true)
    var contentForYouRow by BoolPref("content.mix.foryou", true)
    var contentProviderRows by BoolPref("content.providerRows", true)
    var sourceOrder: List<String>
        get() = list(K_SOURCE_ORDER)
        set(v) = setList(K_SOURCE_ORDER, v)

    fun sourceConfig(id: String, defaults: SourceConfig): SourceConfig {
        val raw = sp.getString("source.$id", null) ?: return defaults
        return runCatching { SourceConfig.fromJson(JSONObject(raw), defaults) }.getOrDefault(defaults)
    }
    fun setSourceConfig(id: String, c: SourceConfig) = sp.edit().putString("source.$id", c.toJson().toString()).apply()

    // ---- remote keys --------------------------------------------------------------------------
    /** keycode name (e.g. KEYCODE_NES_SHORTCUT_02) -> action string, see KeyAction. */
    var keyBindings: Map<String, String>
        get() = runCatching {
            val o = JSONObject(sp.getString(K_KEYS, "{}")!!)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
        set(v) = sp.edit().putString(K_KEYS, JSONObject(v).toString()).apply()
    var homeLongPressAppMenu by BoolPref(K_HOME_LONG, false)
    /** Short Home opens TV Home (for firmwares where the stock launcher cannot be outranked). */
    var homeOpensTvHome by BoolPref(K_HOME_TVHOME, false)
    /** When the stock launcher's start screen appears anyway (boot, apps going "home"), switch to TV Home. */
    var replaceStockHome by BoolPref(K_REPLACE_STOCK, false)
    /** Pressing Home twice quickly opens the task overview (close apps). */
    var homeDoubleRecents by BoolPref("keys.homeDoubleRecents", true)
    /** Ready mode instead of standby, see StandbyMode. */
    var standbyKeys by BoolPref("keys.standbyKeys", false)
    var keyDiagnostics by BoolPref(K_KEY_DIAG, false)

    // ---- delegates ----------------------------------------------------------------------------
    inner class BoolPref(private val key: String, private val def: Boolean) {
        operator fun getValue(t: Any?, p: Any?) = sp.getBoolean(key, def)
        operator fun setValue(t: Any?, p: Any?, v: Boolean) = sp.edit().putBoolean(key, v).apply()
    }
    inner class IntPref(private val key: String, private val def: Int) {
        operator fun getValue(t: Any?, p: Any?) = sp.getInt(key, def)
        operator fun setValue(t: Any?, p: Any?, v: Int) = sp.edit().putInt(key, v).apply()
    }
    inner class StrPref(private val key: String, private val def: String) {
        operator fun getValue(t: Any?, p: Any?) = sp.getString(key, def) ?: def
        operator fun setValue(t: Any?, p: Any?, v: String) = sp.edit().putString(key, v).apply()
    }

    companion object {
        const val SCHEMA = 1
        private const val K_SCHEMA = "schema"
        private const val K_FAVORITES = "favorites"
        private const val K_HIDDEN = "hidden"
        private const val K_THEME = "theme.mode"
        private const val K_COLOR_MODE = "theme.colorMode"
        private const val K_ACCENT = "theme.accent"
        private const val K_FIXED_BG = "theme.fixedBg"
        private const val K_CLOCK24 = "clock.24h"
        private const val K_WEATHER_ON = "weather.enabled"
        private const val K_WEATHER_PLACE = "weather.place"
        private const val K_WEATHER_LAT = "weather.lat"
        private const val K_WEATHER_LON = "weather.lon"
        private const val K_WEATHER_F = "weather.fahrenheit"
        private const val K_WP_SOURCE = "wallpaper.source"        // until December 2026: one of aerial, own, immich, mix, landscape, solid
        private const val K_WP_SOURCES = "wallpaper.sources"
        fun sourcesFromOld(old: String): Set<String> = when (old) {
            "mix" -> setOf("landscape", "aerial", "own", "immich")
            "solid" -> emptySet()
            else -> setOf(old)
        }
        private const val K_WP_AUTO = "wallpaper.auto"
        private const val K_WP_INTERVAL = "wallpaper.intervalMin"
        private const val K_WP_BRIGHT = "wallpaper.brightness"
        private const val K_WP_DIM = "wallpaper.dim"
        private const val K_WP_FIT = "wallpaper.fit"
        private const val K_WP_CURRENT = "wallpaper.current"
        private const val K_WP_EXCLUDED = "wallpaper.excluded"
        private const val K_ANIM = "anim.enabled"
        private const val K_ANIM_SPEED = "anim.speed"
        private const val K_ANIM_FOCUS = "anim.focus"
        private const val K_ANIM_SECTIONS = "anim.sections"
        private const val K_ANIM_MENU = "anim.menu"
        private const val K_ANIM_ROWS = "anim.rows"
        private const val K_FOCUS_SCALE = "anim.focusScale"
        private const val K_FAV_POS = "home.favoritesPosition"
        private const val K_MENU_COLS = "menu.columns"
        private const val K_MENU_NAMES = "menu.names"
        private const val K_CONTENT_ERRORS = "content.showErrors"
        private const val K_SOURCE_ORDER = "content.order"
        private const val K_KEYS = "keys.bindings"
        private const val K_HOME_LONG = "keys.homeLongAppMenu"
        private const val K_HOME_TVHOME = "keys.homeOpensTvHome"
        private const val K_REPLACE_STOCK = "keys.replaceStockHome"
        private const val K_KEY_DIAG = "keys.diagnostics"
    }
}

/** Per content source settings. */
data class SourceConfig(
    val enabled: Boolean,
    val visible: Boolean = true,
    val limit: Int = 12,
    val intervalMin: Int = 30,
    /** Sub-rows a source offers (e.g. jellyfin: resume, nextup, latest, suggestions). */
    val rows: Set<String> = emptySet(),
) {
    fun toJson() = JSONObject()
        .put("enabled", enabled).put("visible", visible).put("limit", limit)
        .put("intervalMin", intervalMin).put("rows", JSONArray(rows.toList()))

    companion object {
        fun fromJson(o: JSONObject, d: SourceConfig) = SourceConfig(
            enabled = o.optBoolean("enabled", d.enabled),
            visible = o.optBoolean("visible", d.visible),
            limit = o.optInt("limit", d.limit),
            intervalMin = o.optInt("intervalMin", d.intervalMin),
            rows = o.optJSONArray("rows")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: d.rows,
        )
    }
}
