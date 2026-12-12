package de.hannes.tvhome.keys

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import de.hannes.tvhome.TvHomeApp

/** Last key events seen, for the key test screen (only filled while diagnostics are on). */
object KeyLog {
    private val entries = ArrayDeque<String>()
    var listener: (() -> Unit)? = null

    @Synchronized fun add(source: String, e: KeyEvent) {
        val what = if (e.action == KeyEvent.ACTION_DOWN) (if (e.repeatCount > 0) "halten" else "gedrückt") else "losgelassen"
        val line = "${RemapKeys.nameOf(e.keyCode)} (${e.keyCode}, scan ${e.scanCode}) $what – $source"
        if (de.hannes.tvhome.BuildConfig.DEBUG) android.util.Log.i("TvHomeKeys", line)
        entries.addFirst(line)
        while (entries.size > 14) entries.removeLast()
        Handler(Looper.getMainLooper()).post { listener?.invoke() }
    }

    @Synchronized fun lines(): List<String> = entries.toList()
    @Synchronized fun clear() = entries.clear()
}

/**
 * Optional accessibility service that sees remote keys before apps and the firmware's global key
 * handling (but after Power/volume handling in the window manager). It only consumes keys that you
 * mapped in the launcher settings; every other key passes through untouched. It does not read
 * window content (canRetrieveWindowContent=false).
 */
class KeyRemapService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var homeDownAt = 0L
    private var homeLongFired = false
    private val homeLong = Runnable {
        homeLongFired = true
        Actions.run(this, "appmenu")
    }

    override fun onServiceConnected() { running = true }
    override fun onDestroy() { running = false; handler.removeCallbacksAndMessages(null); super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onKeyEvent(e: KeyEvent): Boolean {
        val prefs = TvHomeApp.of(this).prefs
        if (prefs.keyDiagnostics || de.hannes.tvhome.BuildConfig.DEBUG) KeyLog.add("Dienst", e)

        if (e.keyCode == KeyEvent.KEYCODE_HOME && prefs.homeLongPressAppMenu) return handleHome(e)

        val action = prefs.keyBindings[RemapKeys.id(e.keyCode)] ?: return false
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) Actions.run(this, action)
        return true   // consume both down and up so the original function does not run
    }

    /** Short press: normal Home (via the system's own global action). Long press: app menu. */
    private fun handleHome(e: KeyEvent): Boolean {
        when (e.action) {
            KeyEvent.ACTION_DOWN -> if (e.repeatCount == 0) {
                homeDownAt = e.eventTime
                homeLongFired = false
                handler.postDelayed(homeLong, LONG_PRESS_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(homeLong)
                if (!homeLongFired) performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
        return true
    }

    companion object {
        private const val LONG_PRESS_MS = 600L
        @Volatile var running = false
            private set

        fun isEnabled(c: Context): Boolean {
            val me = ComponentName(c, KeyRemapService::class.java).flattenToString()
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, true) || it.equals(ComponentName(c, KeyRemapService::class.java).flattenToShortString(), true) }
        }
    }
}
