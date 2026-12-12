package de.hannes.tvhome.apps

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.util.LruCache
import de.hannes.tvhome.settings.Prefs
import java.text.Collator
import java.util.Locale

data class AppEntry(
    val pkg: String,
    val label: String,
    /** True if the app has a TV (leanback) launch activity. */
    val tv: Boolean,
    val system: Boolean,
)

/**
 * Installed, launchable apps. Reading is cheap enough to do on the main thread on this box
 * (≈ 15 apps), but results are cached and only rebuilt when packages change.
 */
class AppRepository(private val context: Context, private val prefs: Prefs) {
    private val pm: PackageManager = context.packageManager
    private var cache: List<AppEntry>? = null
    private var lastSequence = -1
    private val icons = object : LruCache<String, Drawable>(48) {}
    private val collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.PRIMARY }

    fun invalidate() { cache = null }

    /** Re-checks the package sequence (catches installs that happened while we were not listening). */
    fun refreshIfChanged(): Boolean {
        val changed = pm.getChangedPackages(maxOf(lastSequence, 0))
        if (changed != null || cache == null) {
            lastSequence = changed?.sequenceNumber ?: lastSequence
            if (changed != null) {
                changed.packageNames.forEach { icons.remove(it) }
                cache = null
            }
            return changed != null
        }
        return false
    }

    /** All launchable apps except this launcher, alphabetically. */
    fun all(): List<AppEntry> {
        cache?.let { return it }
        val map = LinkedHashMap<String, AppEntry>()
        val lb = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        for (ri in pm.queryIntentActivities(lb, 0)) {
            val ai = ri.activityInfo.applicationInfo
            map[ri.activityInfo.packageName] = AppEntry(ri.activityInfo.packageName, ri.loadLabel(pm).toString(), true, ai.isSystem())
        }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (ri in pm.queryIntentActivities(launcher, 0)) {
            val p = ri.activityInfo.packageName
            if (p !in map) map[p] = AppEntry(p, ri.loadLabel(pm).toString(), false, ri.activityInfo.applicationInfo.isSystem())
        }
        map.remove(context.packageName)
        val list = map.values.sortedWith { a, b -> collator.compare(a.label, b.label) }
        if (lastSequence < 0) lastSequence = pm.getChangedPackages(0)?.sequenceNumber ?: 0
        cache = list
        return list
    }

    fun visible(): List<AppEntry> { val h = prefs.hidden; return all().filter { it.pkg !in h } }

    fun get(pkg: String): AppEntry? = all().firstOrNull { it.pkg == pkg }

    fun favorites(): List<AppEntry> {
        val byPkg = all().associateBy { it.pkg }
        return prefs.favorites.mapNotNull { byPkg[it] }
    }

    /** First run: favourites from apps that are actually installed. */
    fun seedFavoritesIfNeeded() {
        if (prefs.favoritesInitialized) return
        val installed = all().map { it.pkg }.toSet()
        prefs.favorites = DEFAULT_FAVORITES.filter { it in installed }
    }

    fun launchIntent(pkg: String): Intent? =
        (pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg))
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    /** Banner (16:9) if the app has one, else null. */
    fun banner(pkg: String): Drawable? = icons.get("b:$pkg") ?: runCatching {
        val ai = pm.getApplicationInfo(pkg, 0)
        val launch = pm.getLeanbackLaunchIntentForPackage(pkg)
        (launch?.let { pm.getActivityBanner(it) } ?: pm.getApplicationBanner(ai))
    }.getOrNull()?.also { icons.put("b:$pkg", it) }

    fun icon(pkg: String): Drawable? = icons.get("i:$pkg") ?: runCatching {
        pm.getApplicationIcon(pkg)
    }.getOrNull()?.also { icons.put("i:$pkg", it) }

    fun isInstalled(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0); true }.getOrDefault(false)

    /** Packages that are installed but disabled (for the debloat status screen). */
    fun disabledPackages(): List<String> =
        pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
            .filter { !it.enabled }.map { it.packageName }.sorted()

    fun trim(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) icons.evictAll()
    }

    private fun ApplicationInfo.isSystem() = flags and ApplicationInfo.FLAG_SYSTEM != 0

    companion object {
        val DEFAULT_FAVORITES = listOf(
            "org.jellyfin.androidtv", "org.smarttube.stable", "com.amazon.amazonvideo.livingroom",
            "com.netflix.ninja", "de.prosiebensat1digital.seventv", "com.limelight", "com.android.vending",
        )
    }
}
