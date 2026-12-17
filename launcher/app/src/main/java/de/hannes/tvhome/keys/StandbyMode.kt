package de.hannes.tvhome.keys

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.ha.HaAction
import java.lang.ref.WeakReference

/**
 * Optional "ready mode" instead of standby. In real standby the box suspends and Android hands no
 * keys to apps. With this option the box goes to sleep as usual (which switches the TV off over
 * HDMI-CEC) and is woken right away with the box's "switch the TV on" feature turned off, showing
 * only [StandbyActivity]. Home Assistant keys keep working; Power or any other key really wakes up.
 *
 * Needs WRITE_SECURE_SETTINGS (granted once over ADB) for the two HDMI settings in [CEC]. Their
 * previous values are stored before the change and restored when leaving, also after a crash.
 */
class StandbyMode(private val service: AccessibilityService) {
    private enum class State { OFF, ENTERING, ACTIVE, LEAVING }

    private val prefs = TvHomeApp.of(service).prefs
    private val pm = service.getSystemService(PowerManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var state = State.OFF
        set(v) { field = v; active = v == State.ENTERING || v == State.ACTIVE }

    private val cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tvhome:standby").apply { setReferenceCounted(false) }

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = onScreenOff()
    }

    fun start() {
        restoreCec()   // left over if the process died or the box restarted in ready mode
        service.registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    fun stop() {
        runCatching { service.unregisterReceiver(screenOff) }
        abort()
    }

    private fun onScreenOff() {
        when (state) {
            State.OFF -> if (prefs.standbyKeys && canUse(service)) enter()
            State.ENTERING, State.LEAVING -> Unit      // the pending step wakes the box
            State.ACTIVE -> leave()                    // Power pressed
        }
    }

    private fun enter() {
        cpu.acquire(STEP_TIMEOUT_MS)                   // the box suspends within about two seconds
        state = State.ENTERING
        if (!disableCec()) { abort(); return }
        handler.postDelayed({
            if (state != State.ENTERING) return@postDelayed
            wake()
            handler.postDelayed({
                if (state != State.ENTERING) return@postDelayed
                // Could not wake (or was put to sleep again): fall back to real standby.
                if (pm.isInteractive) state = State.ACTIVE else abort()
            }, SETTLE_MS)
        }, STEP_MS)
    }

    /** A wake lock with ACQUIRE_CAUSES_WAKEUP is ignored for apps on the box; an activity with turnScreenOn works. */
    private fun wake() = Actions.start(service, Intent(service, StandbyActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))

    /** Sleep and wake once more, now with the HDMI settings restored, so the TV switches on. */
    private fun leave() {
        cpu.acquire(STEP_TIMEOUT_MS)
        state = State.LEAVING
        restoreCec()
        if (pm.isInteractive) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        handler.postDelayed({
            StandbyActivity.close()
            wake()                                     // closes itself again once the box is awake
            handler.postDelayed({ state = State.OFF; if (cpu.isHeld) cpu.release() }, SETTLE_MS)
        }, STEP_MS)
    }

    private fun abort() {
        handler.removeCallbacksAndMessages(null)
        state = State.OFF
        restoreCec()
        StandbyActivity.close()
        if (cpu.isHeld) cpu.release()
    }

    /** Returns true if the key was handled here (always while ready mode is active). */
    fun onKey(e: KeyEvent): Boolean {
        if (!active) return false
        if (e.action != KeyEvent.ACTION_UP || e.isCanceled) return true
        val action = prefs.keyBindings[RemapKeys.id(e.keyCode)]
        when {
            action != null && action.startsWith(HaAction.PREFIX) -> Actions.run(service, action)
            e.keyCode in IGNORED -> Unit
            state == State.ACTIVE -> leave()
        }
        return true
    }

    private fun disableCec(): Boolean = runCatching {
        val cr = service.contentResolver
        if (prefs.str(SAVED, "").isEmpty())
            prefs.setStr(SAVED, CEC.joinToString(",") { Settings.Global.getInt(cr, it, 1).toString() })
        CEC.all { Settings.Global.putInt(cr, it, 0) }
    }.getOrDefault(false)

    private fun restoreCec() {
        val saved = prefs.str(SAVED, "").split(',').mapNotNull { it.toIntOrNull() }
        if (saved.size != CEC.size) return
        // Keep the saved values if writing fails, so the next start tries again.
        runCatching { CEC.forEachIndexed { i, k -> Settings.Global.putInt(service.contentResolver, k, saved[i]) } }
            .onSuccess { prefs.setStr(SAVED, "") }
    }

    companion object {
        /** Box switches the TV on when waking; TV switches the box off when it goes off. */
        private val CEC = listOf("hdmi_control_one_touch_play_enabled", "hdmi_control_auto_device_off_enabled")
        private const val SAVED = "standby.savedCec"
        private const val STEP_MS = 1200L
        private const val SETTLE_MS = 2000L
        private const val STEP_TIMEOUT_MS = 10_000L
        private val IGNORED = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)

        @Volatile var active = false
            private set

        fun canUse(c: Context) =
            c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    }
}

/** Plain black screen shown while the TV is off in ready mode. */
class StandbyActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        current = WeakReference(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(View(this).apply { setBackgroundColor(android.graphics.Color.BLACK) })
    }

    override fun onResume() { super.onResume(); if (!StandbyMode.active) window.decorView.postDelayed({ if (!StandbyMode.active) finish() }, 500) }

    companion object {
        private var current = WeakReference<StandbyActivity>(null)
        fun close() { current.get()?.finish(); current.clear() }
    }
}
