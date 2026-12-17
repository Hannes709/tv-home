package de.hannes.tvhome

import android.app.Application
import android.content.Context
import de.hannes.tvhome.apps.AppRepository
import de.hannes.tvhome.content.ContentManager
import de.hannes.tvhome.ha.HomeAssistant
import de.hannes.tvhome.images.ImageLoader
import de.hannes.tvhome.immich.Immich
import de.hannes.tvhome.secure.TokenVault
import de.hannes.tvhome.settings.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Process-wide singletons. Nothing here starts background work on its own. */
class TvHomeApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs by lazy { Prefs(this) }
    val apps by lazy { AppRepository(this, prefs) }
    val images by lazy { ImageLoader(this) }
    val vault by lazy { TokenVault(this) }
    val homeAssistant by lazy { HomeAssistant(this, prefs, vault, appScope) }
    val immich by lazy { Immich(this, prefs, vault, appScope) }
    val content by lazy { ContentManager(this, prefs, vault) }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        images.trim(level)
        apps.trim(level)
    }

    companion object {
        fun of(c: Context) = c.applicationContext as TvHomeApp
    }
}
