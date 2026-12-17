package de.hannes.tvhome.keys

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
    private var standby: StandbyMode? = null
    private var homeDownAt = 0L
    private var homeLongFired = false
    private var homeDoubleFired = false
    private var homeSinglePending = false
    private val homeLong = Runnable {
        homeLongFired = true
        Actions.run(this, "appmenu")
    }
    private val homeSingle = Runnable {
        homeSinglePending = false
        singleHome()
    }

    override fun onServiceConnected() {
        running = true
        standby = StandbyMode(this).also { it.start() }
        // Right after boot the stock launcher is already on screen before this service binds.
        val prefs = TvHomeApp.of(this).prefs
        if (prefs.replaceStockHome && SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) Actions.run(this, "home")
    }
    override fun onDestroy() { running = false; standby?.stop(); standby = null; handler.removeCallbacksAndMessages(null); super.onDestroy() }

    /** Only window-state changes are delivered (package and class name, never content). */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || StandbyMode.active) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: ""
        if (pkg != STOCK_PKG) { if (pkg != "android" && pkg != "com.android.systemui") Actions.stockAllowed = false; return }
        if (cls != STOCK_HOME_CLASS || Actions.stockAllowed) return
        if (TvHomeApp.of(this).prefs.replaceStockHome) Actions.run(this, "home")
    }
    override fun onInterrupt() {}

    override fun onKeyEvent(e: KeyEvent): Boolean {
        val prefs = TvHomeApp.of(this).prefs
        if (prefs.keyDiagnostics || de.hannes.tvhome.BuildConfig.DEBUG) KeyLog.add("Dienst", e)
        if (standby?.onKey(e) == true) return true

        if (e.keyCode == KeyEvent.KEYCODE_HOME && (prefs.homeLongPressAppMenu || prefs.homeOpensTvHome || prefs.homeDoubleRecents)) return handleHome(e)

        val action = prefs.keyBindings[RemapKeys.id(e.keyCode)] ?: return false
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) Actions.run(this, action)
        return true   // consume both down and up so the original function does not run
    }

    /**
     * Short press: TV Home (if "Home öffnet TV Home") or normal Home via the system's own global
     * action. Long press: app menu if enabled. Two quick presses: task overview (close apps); the
     * single press then waits [DOUBLE_MS] for a possible second one.
     */
    private fun handleHome(e: KeyEvent): Boolean {
        val prefs = TvHomeApp.of(this).prefs
        when (e.action) {
            KeyEvent.ACTION_DOWN -> if (e.repeatCount == 0) {
                if (homeSinglePending) {                       // second press within the window
                    handler.removeCallbacks(homeSingle)
                    homeSinglePending = false
                    homeDoubleFired = true
                    Actions.openRecents(this)
                    return true
                }
                homeDownAt = e.eventTime
                homeLongFired = false
                homeDoubleFired = false
                if (prefs.homeLongPressAppMenu) handler.postDelayed(homeLong, LONG_PRESS_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(homeLong)
                when {
                    homeDoubleFired -> homeDoubleFired = false
                    homeLongFired -> {}
                    prefs.homeDoubleRecents -> { homeSinglePending = true; handler.postDelayed(homeSingle, DOUBLE_MS) }
                    else -> singleHome()
                }
            }
        }
        return true
    }

    private fun singleHome() {
        val prefs = TvHomeApp.of(this).prefs
        if (!prefs.homeOpensTvHome || !Actions.run(this, "home")) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    companion object {
        private const val LONG_PRESS_MS = 600L
        private const val DOUBLE_MS = 350L
        private const val BOOT_WINDOW_MS = 3 * 60_000L
        const val STOCK_PKG = "com.google.android.tvlauncher"
        const val STOCK_HOME_CLASS = "com.google.android.tvlauncher.MainActivity"
        @Volatile var running = false
            private set

        fun isEnabled(c: Context): Boolean {
            val me = ComponentName(c, KeyRemapService::class.java).flattenToString()
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, true) || it.equals(ComponentName(c, KeyRemapService::class.java).flattenToShortString(), true) }
        }
    }
}
