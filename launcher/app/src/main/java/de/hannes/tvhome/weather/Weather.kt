package de.hannes.tvhome.weather

import de.hannes.tvhome.net.Http
import de.hannes.tvhome.settings.Prefs
import org.json.JSONObject

data class WeatherNow(val tempC: Double, val code: Int, val isDay: Boolean, val fetchedAt: Long)
data class Place(val name: String, val detail: String, val lat: Double, val lon: Double)

/**
 * Open-Meteo (open-meteo.com): free, no account, no API key. Only the configured coordinates are
 * sent. The location is always set by you (search by name); the device location is never used.
 */
object Weather {
    private const val TTL_MS = 30 * 60_000L

    fun cached(p: Prefs): WeatherNow? {
        val raw = p.str("weather.cache", "")
        if (raw.isEmpty()) return null
        return runCatching {
            val o = JSONObject(raw)
            if (o.getString("key") != key(p)) return null
            WeatherNow(o.getDouble("t"), o.getInt("c"), o.getBoolean("d"), o.getLong("at"))
        }.getOrNull()
    }

    private fun key(p: Prefs) = "${p.weatherLat},${p.weatherLon}"

    suspend fun current(p: Prefs, force: Boolean = false): WeatherNow? {
        if (!p.weatherEnabled || p.weatherLat.isEmpty()) return null
        val c = cached(p)
        if (!force && c != null && System.currentTimeMillis() - c.fetchedAt < TTL_MS) return c
        return runCatching {
            val o = Http.json("https://api.open-meteo.com/v1/forecast?latitude=${p.weatherLat}&longitude=${p.weatherLon}" +
                "&current=temperature_2m,weather_code,is_day&timezone=auto")
            val cur = o.getJSONObject("current")
            val w = WeatherNow(cur.getDouble("temperature_2m"), cur.getInt("weather_code"), cur.optInt("is_day", 1) == 1,
                System.currentTimeMillis())
            p.setStr("weather.cache", JSONObject().put("key", key(p)).put("t", w.tempC).put("c", w.code)
                .put("d", w.isDay).put("at", w.fetchedAt).toString())
            w
        }.getOrElse { c }   // offline: show the last value (the header marks it as old)
    }

    suspend fun search(name: String): List<Place> {
        val o = Http.json("https://geocoding-api.open-meteo.com/v1/search?count=8&language=de&format=json&name=${Http.enc(name)}")
        val a = o.optJSONArray("results") ?: return emptyList()
        return (0 until a.length()).map { i ->
            val r = a.getJSONObject(i)
            Place(r.getString("name"),
                listOfNotNull(r.optString("admin1").takeIf { it.isNotEmpty() }, r.optString("country").takeIf { it.isNotEmpty() }).joinToString(", "),
                r.getDouble("latitude"), r.getDouble("longitude"))
        }
    }

    fun format(p: Prefs, w: WeatherNow): String {
        val t = if (p.weatherFahrenheit) w.tempC * 9 / 5 + 32 else w.tempC
        return "${symbol(w.code, w.isDay)} ${Math.round(t)}°"
    }

    /** WMO weather interpretation codes as used by Open-Meteo. */
    fun symbol(code: Int, day: Boolean) = when (code) {
        0 -> if (day) "☀" else "☾"
        1, 2 -> if (day) "⛅" else "☁"
        3 -> "☁"
        45, 48 -> "🌫"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "🌧"
        71, 73, 75, 77, 85, 86 -> "❄"
        95, 96, 99 -> "⛈"
        else -> "•"
    }

    fun describe(code: Int) = when (code) {
        0 -> "Klar"
        1 -> "Überwiegend klar"
        2 -> "Teilweise bewölkt"
        3 -> "Bedeckt"
        45, 48 -> "Nebel"
        51, 53, 55, 56, 57 -> "Nieselregen"
        61, 63, 65, 66, 67 -> "Regen"
        71, 73, 75, 77 -> "Schnee"
        80, 81, 82 -> "Regenschauer"
        85, 86 -> "Schneeschauer"
        95, 96, 99 -> "Gewitter"
        else -> ""
    }
}
