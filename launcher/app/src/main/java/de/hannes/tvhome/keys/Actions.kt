package de.hannes.tvhome.keys

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.widget.Toast
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.apps.AppMenuActivity
import de.hannes.tvhome.content.LaunchSpec
import de.hannes.tvhome.ha.HaAction
import de.hannes.tvhome.home.HomeActivity
import de.hannes.tvhome.settings.SettingsActivity

/**
 * Actions a remote key (or a UI element) can trigger. Stored as strings in the settings:
 *   "app:<package>", "appmenu", "home", "quick", "settings", "content", "screensaver", "voice", "android_settings", "recents",
 *   "ha:<command>:<entity_id>" (Home Assistant, see HaAction)
 */
object Actions {
    /** Set when the user deliberately opens the stock launcher, so the service does not replace it. */
    @Volatile var stockAllowed = false
    val launcherActions = listOf(
        "appmenu" to "App-Menü öffnen",
        "home" to "Startbildschirm",
        "content" to "Empfehlungen anzeigen",
        "quick" to "Schnelleinstellungen",
        "settings" to "Launcher-Einstellungen",
        "android_settings" to "Android-Einstellungen",
        "voice" to "Sprachsuche (App-Menü)",
        "screensaver" to "Bildschirmschoner starten",
        "recents" to "Zuletzt verwendete Apps (Apps schließen)",
    )

    /** The box's task overview (com.nes.recents on the WZONE), where apps can be closed. */
    private const val TOGGLE_RECENTS = "com.android.systemui.recents.TOGGLE_RECENTS"

    fun openRecents(c: Context): Boolean {
        val i = Intent(TOGGLE_RECENTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (c.packageManager.resolveActivity(i, 0) != null && start(c, i, quiet = true)) return true
        if (c is android.accessibilityservice.AccessibilityService)
            return c.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)
        return false
    }

    fun label(c: Context, action: String?): String = when {
        action.isNullOrEmpty() -> "Standard (nicht umbelegt)"
        action.startsWith("app:") -> TvHomeApp.of(c).apps.get(action.removePrefix("app:"))?.label ?: action.removePrefix("app:") + " (nicht installiert)"
        action.startsWith(HaAction.PREFIX) -> HaAction.parse(action)?.let { TvHomeApp.of(c).homeAssistant.label(it) } ?: action
        else -> launcherActions.firstOrNull { it.first == action }?.second ?: action
    }

    /** Runs [action]. Returns false if it could not be run (e.g. app uninstalled). */
    fun run(c: Context, action: String): Boolean {
        val home = Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return when {
            action.startsWith("app:") -> openApp(c, action.removePrefix("app:"))
            action.startsWith(HaAction.PREFIX) -> HaAction.parse(action)?.let { TvHomeApp.of(c).homeAssistant.run(it) } ?: false
            action == "appmenu" -> start(c, Intent(c, AppMenuActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            action == "voice" -> start(c, Intent(c, AppMenuActivity::class.java).putExtra(AppMenuActivity.EXTRA_VOICE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            action == "home" -> start(c, home)
            action == "content" -> start(c, home.putExtra(HomeActivity.EXTRA_SECTION, "content"))
            action == "quick" -> start(c, home.putExtra(HomeActivity.EXTRA_SECTION, "quick"))
            action == "settings" -> start(c, Intent(c, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            action == "android_settings" -> start(c, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            action == "screensaver" -> startScreensaver(c)
            action == "recents" -> openRecents(c)
            else -> false
        }
    }

    fun openApp(c: Context, pkg: String): Boolean {
        val i = TvHomeApp.of(c).apps.launchIntent(pkg)
        if (i == null) { Toast.makeText(c, "App ist nicht installiert oder deaktiviert.", Toast.LENGTH_SHORT).show(); return false }
        return start(c, i)
    }

    fun open(c: Context, spec: LaunchSpec): Boolean {
        if (spec.action == null && spec.pkg != null) return openApp(c, spec.pkg)
        val i = spec.toIntent()
        if (c.packageManager.resolveActivity(i, 0) != null && start(c, i, quiet = true)) return true
        spec.fallbackPkg?.let { return openApp(c, it) }
        if (spec.pkg != null && spec.data != null) {   // package missing: let any app handle the link
            val any = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(spec.data)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (start(c, any, quiet = true)) return true
        }
        Toast.makeText(c, "Keine App installiert, die das öffnen kann.", Toast.LENGTH_SHORT).show()
        return false
    }

    fun startScreensaver(c: Context): Boolean =
        start(c, Intent(Intent.ACTION_MAIN).setComponent(ComponentName("com.android.systemui", "com.android.systemui.Somnambulator"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun canStartScreensaver(c: Context) = c.packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).setComponent(ComponentName("com.android.systemui", "com.android.systemui.Somnambulator")), 0) != null

    /** Prefers the Assistant's own recogniser (Katniss) so no chooser pops up; else the system picks. */
    fun voiceIntent(c: Context? = null): Intent {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "App-Namen sagen")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        if (c != null) {
            val handlers = c.packageManager.queryIntentActivities(i, 0).map { it.activityInfo.packageName }
            PREFERRED_RECOGNIZERS.firstOrNull { it in handlers }?.let { i.setPackage(it) }
        }
        return i
    }
    private val PREFERRED_RECOGNIZERS = listOf("com.google.android.katniss", "com.google.android.googlequicksearchbox")

    fun start(c: Context, i: Intent, quiet: Boolean = false): Boolean = try {
        c.startActivity(i); true
    } catch (e: ActivityNotFoundException) {
        if (!quiet) Toast.makeText(c, "Konnte nicht geöffnet werden.", Toast.LENGTH_SHORT).show(); false
    } catch (e: SecurityException) {
        if (!quiet) Toast.makeText(c, "Keine Berechtigung zum Öffnen.", Toast.LENGTH_SHORT).show(); false
    }
}

/**
 * Remote keys that may be remapped. Codes measured on the WZONE remote ("B21 Keyboard") with the key
 * test (docs/REMOTE.md). The four app keys use firmware-specific key codes (NES_SHORTCUT_*, 5116+)
 * that Android has no names for. Bindings are stored by numeric key code.
 */
object RemapKeys {
    data class Key(val code: Int, val label: String, val note: String)

    val keys = listOf(
        Key(5117, "Netflix-Taste", "Original: startet Netflix"),
        Key(5118, "YouTube-Taste", "Original: startet YouTube"),
        Key(5116, "Prime-Video-Taste", "Original: startet Prime Video"),
        Key(5122, "Google-Play-Taste", "Original: startet den Play Store"),
        Key(KeyEvent.KEYCODE_GUIDE, "TV-Taste", "Original: Store-/App-Bereich des Stock-Launchers"),
        Key(KeyEvent.KEYCODE_BOOKMARK, "Lesezeichen-Taste", "Original: ohne Funktion"),
        Key(KeyEvent.KEYCODE_SETTINGS, "Einstellungen-Taste", "Original: Android-Einstellungen"),
    )

    fun id(code: Int) = code.toString()

    fun nameOf(code: Int): String = KeyEvent.keyCodeToString(code)
}
