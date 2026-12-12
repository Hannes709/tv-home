package de.hannes.tvhome.content

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.ui.MATCH
import de.hannes.tvhome.ui.Theme
import de.hannes.tvhome.ui.WRAP
import de.hannes.tvhome.ui.dp
import de.hannes.tvhome.ui.llp
import de.hannes.tvhome.ui.rounded
import de.hannes.tvhome.ui.text
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shows a sign-in code and polls until the provider confirms it. No password is typed on the TV. */
class AuthActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = TvHomeApp.of(this)
        val p = app.prefs
        val source = app.content.source(intent.getStringExtra(EXTRA_SOURCE) ?: "")
        val auth = source as DeviceAuth
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(Theme.panel(p), 0f)
            setPadding(dp(80), dp(60), dp(80), dp(60))
        }
        val title = text(28f, Theme.text(p), bold = true).apply { text = "${source.name}: Anmelden" }
        val step = text(18f, Theme.textDim(p), lines = 4).apply { gravity = Gravity.CENTER; text = "Code wird angefordert …" }
        val url = text(24f, Theme.text(p)).apply { gravity = Gravity.CENTER }
        val code = text(56f, Theme.accent(p), bold = true).apply { gravity = Gravity.CENTER; letterSpacing = 0.15f }
        val state = text(15f, Theme.textDim(p), lines = 3).apply { gravity = Gravity.CENTER; text = "Zurück bricht ab." }
        for ((v, m) in listOf(title to 0, step to 24, url to 20, code to 16, state to 28))
            box.addView(v, llp(MATCH, WRAP).apply { topMargin = dp(m) })
        setContentView(box)

        scope.launch {
            try {
                val prompt = auth.startAuth()
                step.text = prompt.hint
                url.text = prompt.url
                code.text = prompt.code
                state.text = "Warte auf Bestätigung …"
                while (System.currentTimeMillis() < prompt.expiresAt) {
                    delay(prompt.intervalSec.coerceAtLeast(2) * 1000L)
                    if (auth.pollAuth(prompt.handle)) {
                        state.text = "Angemeldet."
                        app.content.refreshStale(force = true)
                        delay(1200)
                        finish()
                        return@launch
                    }
                }
                state.text = "Der Code ist abgelaufen. Bitte erneut versuchen."
            } catch (e: Exception) {
                state.text = "Fehler: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object { const val EXTRA_SOURCE = "source" }
}
