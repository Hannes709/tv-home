package de.hannes.tvhome.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import de.hannes.tvhome.R
import de.hannes.tvhome.settings.Prefs
import de.hannes.tvhome.ui.Theme
import de.hannes.tvhome.ui.WRAP
import de.hannes.tvhome.ui.dp
import de.hannes.tvhome.ui.llp
import de.hannes.tvhome.ui.text
import de.hannes.tvhome.ui.withAlpha
import de.hannes.tvhome.weather.Weather
import de.hannes.tvhome.weather.WeatherNow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Right part of the top bar: weather · network · date/weekday · time. */
@SuppressLint("ViewConstructor")
class StatusView(context: Context, private val prefs: Prefs) : LinearLayout(context) {
    private val color get() = Theme.overWallpaper(prefs)
    private val weather = context.text(20f, color)
    private val net = ImageView(context)
    private val bars = SignalBars(context, color)
    private val date = context.text(15f, withAlpha(color, 0.85f))
    private val time = context.text(34f, color, bold = true)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(weather, llp(WRAP, WRAP).apply { marginEnd = dp(22) })
        net.setColorFilter(color)
        addView(net, llp(dp(22), dp(22)))
        addView(bars, llp(dp(18), dp(16)).apply { marginStart = dp(4); marginEnd = dp(22) })
        val col = LinearLayout(context).apply { orientation = VERTICAL; gravity = Gravity.END }
        col.addView(time, llp(WRAP, WRAP).apply { gravity = Gravity.END })
        col.addView(date, llp(WRAP, WRAP).apply { gravity = Gravity.END; topMargin = dp(2) })
        addView(col, llp(WRAP, WRAP))
        for (v in listOf(weather, date, time)) v.setShadowLayer(dp(6).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt())
    }

    fun updateClock() {
        val now = Date()
        time.text = SimpleDateFormat(if (prefs.clock24h) "HH:mm" else "h:mm a", Locale.GERMANY).format(now)
        date.text = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(now)
    }

    fun updateWeather(w: WeatherNow?) {
        if (!prefs.weatherEnabled || w == null) { weather.visibility = GONE; return }
        weather.visibility = VISIBLE
        val stale = System.currentTimeMillis() - w.fetchedAt > 3 * 3600_000L
        weather.text = Weather.format(prefs, w) + if (stale) " ⟳" else ""
        weather.contentDescription = "${Weather.describe(w.code)}, ${weather.text}${if (stale) " (veraltet)" else ""}"
    }

    @Suppress("DEPRECATION")
    fun updateNetwork() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        when {
            caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> {
                net.setImageResource(R.drawable.ic_wifi_off); bars.visibility = GONE
                net.contentDescription = "Keine Verbindung"
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> {
                net.setImageResource(R.drawable.ic_ethernet); bars.visibility = GONE
                net.contentDescription = "LAN verbunden"
            }
            else -> {
                net.setImageResource(R.drawable.ic_wifi_4)
                val wm = context.applicationContext.getSystemService(WifiManager::class.java)
                val rssi = caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED } ?: wm.connectionInfo.rssi
                val level = wm.calculateSignalLevel(rssi).coerceAtMost(4) * 4 / wm.maxSignalLevel.coerceAtLeast(1)
                bars.level = level
                bars.visibility = VISIBLE
                val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                net.alpha = if (validated) 1f else 0.5f
                net.contentDescription = "WLAN, Signal $level von 4${if (!validated) ", ohne Internet" else ""}"
            }
        }
    }

    /** Listens for network changes while attached. */
    private val cb = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, nc: NetworkCapabilities) { post { updateNetwork() } }
        override fun onLost(network: Network) { post { updateNetwork() } }
        override fun onAvailable(network: Network) { post { updateNetwork() } }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        runCatching { context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(cb) }
        updateNetwork()
    }

    override fun onDetachedFromWindow() {
        runCatching { context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) }
        super.onDetachedFromWindow()
    }
}

/** Four signal bars. */
class SignalBars(context: Context, private val color: Int) : View(context) {
    var level = 0
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val bw = width / 5f
        for (i in 0 until 4) {
            paint.color = if (i < level) color else withAlpha(color, 0.3f)
            val bh = height * (i + 1) / 4f
            c.drawRect(i * bw * 1.3f, height - bh, i * bw * 1.3f + bw, height.toFloat(), paint)
        }
    }
}
