package de.hannes.tvhome.home

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import de.hannes.tvhome.keys.Actions
import de.hannes.tvhome.settings.Prefs
import de.hannes.tvhome.settings.SettingsActivity
import de.hannes.tvhome.ui.Anim
import de.hannes.tvhome.ui.MATCH
import de.hannes.tvhome.ui.Theme
import de.hannes.tvhome.ui.WRAP
import de.hannes.tvhome.ui.dp
import de.hannes.tvhome.ui.llp
import de.hannes.tvhome.ui.lp
import de.hannes.tvhome.ui.rounded
import de.hannes.tvhome.ui.text
import de.hannes.tvhome.ui.withAlpha
import de.hannes.tvhome.wallpaper.WallpaperSources

/**
 * Quick settings: fixed shortcuts the box actually supports. Everything about Android itself opens
 * the original Android TV settings; nothing is re-implemented here.
 */
@SuppressLint("ViewConstructor")
class QuickPanel(private val activity: Activity, private val prefs: Prefs, private val onNextWallpaper: () -> Unit) : FrameLayout(activity) {
    private val panel = LinearLayout(activity)
    private val list = LinearLayout(activity)
    private val audio = activity.getSystemService(AudioManager::class.java)
    var isOpen = false
        private set

    init {
        visibility = GONE
        setBackgroundColor(0x66000000)
        isClickable = true
        panel.orientation = LinearLayout.VERTICAL
        panel.background = rounded(Theme.panel(prefs), 0f)
        panel.setPadding(dp(28), dp(36), dp(28), dp(28))
        val title = activity.text(24f, Theme.text(prefs), bold = true)
        title.text = "Schnelleinstellungen"
        panel.addView(title, llp(MATCH, WRAP).apply { bottomMargin = dp(20) })
        list.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(activity).apply { isVerticalScrollBarEnabled = false; clipChildren = false }
        scroll.addView(list, lp(MATCH, WRAP))
        panel.addView(scroll, llp(MATCH, 0, 1f))
        addView(panel, lp(dp(380), MATCH, Gravity.END))
        setOnClickListener { close() }
    }

    private fun resolvable(i: Intent) = activity.packageManager.resolveActivity(i, 0) != null

    private fun build() {
        list.removeAllViews()
        val wifi = Intent(Settings.ACTION_WIFI_SETTINGS)
        if (resolvable(wifi)) item("WLAN", "Netzwerke und Verbindung") { open(wifi) }
        val bt = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        if (resolvable(bt)) item("Bluetooth", "Fernbedienungen und Geräte") { open(bt) }
        if (!audio.isVolumeFixed) {
            item("Lauter", volumeText()) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); refreshVolume() }
            item("Leiser", null) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); refreshVolume() }
            item("Stumm an/aus", null) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI); refreshVolume() }
        }
        val sound = Intent(Settings.ACTION_SOUND_SETTINGS)
        if (resolvable(sound)) item("Bild & Ton", "Auflösung, HDR, Audioausgabe") { open(sound) }
        if (Actions.canStartScreensaver(activity)) item("Bildschirmschoner starten", "Startet den eingestellten Bildschirmschoner") {
            close(); Actions.startScreensaver(activity)
        }
        if (prefs.wallpaperSource != "solid" && WallpaperSources.active(activity, prefs).size > 1)
            item("Nächster Hintergrund", null) { onNextWallpaper() }
        item("Alle Android-Einstellungen", "Originale Systemeinstellungen") { open(Intent(Settings.ACTION_SETTINGS)) }
        item("Launcher-Einstellungen", "Aussehen, Favoriten, Empfehlungen, Tasten …") {
            close(); activity.startActivity(Intent(activity, SettingsActivity::class.java))
        }
    }

    private fun volumeText(): String {
        val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) "Stumm" else "Lautstärke ${v * 100 / max} %"
    }

    private var volumeSummary: TextView? = null
    private fun refreshVolume() { volumeSummary?.text = volumeText() }

    private fun open(i: Intent) { close(); Actions.start(activity, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun item(title: String, summary: String?, run: () -> Unit) {
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.VERTICAL
        row.isFocusable = true
        row.setPadding(dp(16), dp(12), dp(16), dp(12))
        val bg = rounded(0, dp(10).toFloat())
        row.background = bg
        val t = activity.text(17f, Theme.text(prefs), bold = true); t.text = title
        row.addView(t)
        if (summary != null) {
            val s = activity.text(13f, Theme.textDim(prefs)); s.text = summary
            row.addView(s, llp(WRAP, WRAP).apply { topMargin = dp(3) })
            if (title == "Lauter") volumeSummary = s
        }
        row.setOnFocusChangeListener { _, f -> bg.setColor(if (f) withAlpha(Theme.accent(prefs), 0.35f) else 0) }
        row.setOnClickListener { run() }
        list.addView(row, llp(MATCH, WRAP).apply { bottomMargin = dp(4) })
    }

    fun open() {
        build()
        visibility = VISIBLE
        isOpen = true
        val d = Anim.duration(prefs, 200, Anim.Kind.MENU)
        panel.translationX = if (d > 0) dp(380).toFloat() else 0f
        panel.animate().translationX(0f).setDuration(d).start()
        list.getChildAt(0)?.requestFocus()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        val d = Anim.duration(prefs, 160, Anim.Kind.MENU)
        panel.animate().translationX(dp(380).toFloat()).setDuration(d).withEndAction { visibility = GONE }.start()
        if (d == 0L) visibility = GONE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isOpen && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) close()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        // keep focus inside the panel while it is open
        return if (isOpen && next != null && !isDescendant(next)) focused else next
    }

    private fun isDescendant(v: View): Boolean {
        var p: Any? = v
        while (p is View) { if (p === this) return true; p = p.parent }
        return false
    }
}
