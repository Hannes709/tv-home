package de.hannes.tvhome.apps

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import de.hannes.tvhome.R
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.keys.Actions
import de.hannes.tvhome.ui.Anim
import de.hannes.tvhome.ui.AppTileView
import de.hannes.tvhome.ui.FocusRow
import de.hannes.tvhome.ui.MATCH
import de.hannes.tvhome.ui.RoundButton
import de.hannes.tvhome.ui.Theme
import de.hannes.tvhome.ui.WRAP
import de.hannes.tvhome.ui.dp
import de.hannes.tvhome.ui.llp
import de.hannes.tvhome.ui.lp
import de.hannes.tvhome.ui.rounded
import de.hannes.tvhome.ui.text
import de.hannes.tvhome.ui.withAlpha
import java.text.Normalizer

/** All installed, not hidden apps in one alphabetical grid, with keyboard and voice search. */
class AppMenuActivity : Activity() {
    private val app by lazy { TvHomeApp.of(this) }
    private val prefs by lazy { app.prefs }
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var search: EditText
    private lateinit var grid: FocusRow
    private lateinit var empty: TextView
    private lateinit var adapter: GridAdapter
    private var closing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val light = Theme.isLight(prefs)
        root = FrameLayout(this)
        root.setBackgroundColor(if (light) 0xFAEEF1F4.toInt() else 0xFA0E1114.toInt())
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        root.addView(content, lp(MATCH, MATCH))

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = text(26f, Theme.text(prefs), bold = true).apply { text = "Alle Apps" }
        bar.addView(title, llp(WRAP, WRAP))
        bar.addView(View(this), llp(0, 1, 1f))
        search = EditText(this).apply {
            hint = "Apps suchen"
            setHintTextColor(Theme.textDim(prefs))
            setTextColor(Theme.text(prefs))
            textSize = 17f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_FULLSCREEN
            background = rounded(withAlpha(Theme.text(prefs), 0.10f), dp(22).toFloat())
            setPadding(dp(18), 0, dp(18), 0)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0)
            compoundDrawablePadding = dp(10)
            compoundDrawablesRelative[0]?.setTint(Theme.textDim(prefs))
            setOnFocusChangeListener { _, f -> background = rounded(withAlpha(if (f) Theme.accent(prefs) else Theme.text(prefs), if (f) 0.35f else 0.10f), dp(22).toFloat()) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { filter() }
            })
            setOnEditorActionListener { _, _, _ -> hideKeyboard(); grid.post { focusGrid() }; true }
        }
        bar.addView(search, llp(dp(360), dp(44)))
        val mic = RoundButton(this, prefs, R.drawable.ic_mic, "Sprachsuche").apply { setOnClickListener { startVoice() } }
        bar.addView(mic, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(14) })
        content.addView(bar, llp(MATCH, WRAP).apply { setMargins(dp(56), dp(36), dp(56), dp(10)) })

        val cols = prefs.appMenuColumns.coerceIn(3, 7)
        val usable = resources.displayMetrics.widthPixels - dp(112)
        val tw = usable / cols - dp(24)
        val th = tw * 9 / 16
        grid = FocusRow(this, horizontal = false, columns = cols).apply { setPadding(dp(56), dp(16), dp(56), dp(40)) }
        adapter = GridAdapter(tw, th)
        grid.adapter = adapter
        content.addView(grid, llp(MATCH, 0, 1f))
        empty = text(18f, Theme.textDim(prefs)).apply { text = "Keine App gefunden."; visibility = View.GONE; gravity = Gravity.CENTER }
        root.addView(empty, lp(WRAP, WRAP, Gravity.CENTER))
        setContentView(root)

        app.apps.refreshIfChanged()
        filter()
        grid.post { focusGrid() }
        playEnter()
        if (intent.getBooleanExtra(EXTRA_VOICE, false)) root.post { startVoice() }
    }

    override fun onResume() {
        super.onResume()
        if (app.apps.refreshIfChanged()) filter()
    }

    private fun playEnter() {
        val d = Anim.duration(prefs, 220, Anim.Kind.MENU)
        if (d == 0L) return
        content.alpha = 0f; content.translationY = dp(40).toFloat()
        content.animate().alpha(1f).translationY(0f).setDuration(d).setInterpolator(Anim.interpolator).start()
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(d).start()
    }

    private fun close() {
        if (closing) return
        closing = true
        val d = Anim.duration(prefs, 160, Anim.Kind.MENU)
        if (d == 0L) { finish(); return }
        root.animate().alpha(0f).setDuration(d).withEndAction { finish(); overridePendingTransition(0, 0) }.start()
    }

    @Deprecated("handled with an exit animation")
    override fun onBackPressed() {
        if (search.text.isNotEmpty() && search.hasFocus()) { search.setText(""); return }
        close()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_MENU && e.action == KeyEvent.ACTION_UP) {
            val tile = grid.focusedChild as? AppTileView
            tile?.entry?.let { options(it); return true }
        }
        // Typing on a hardware keyboard jumps straight into the search field.
        if (e.action == KeyEvent.ACTION_DOWN && !search.hasFocus() && e.isPrintingKey && e.unicodeChar != 0) {
            search.requestFocus()
            search.append(e.unicodeChar.toChar().toString())
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    private fun focusGrid() {
        if (adapter.itemCount > 0) grid.focusPosition(0) else search.requestFocus()
    }

    private fun normalize(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun filter() {
        val q = normalize(search.text.toString().trim())
        val all = app.apps.visible()
        adapter.items = if (q.isEmpty()) all else all.filter { normalize(it.label).contains(q) || it.pkg.contains(q) }
        adapter.notifyDataSetChanged()
        empty.visibility = if (adapter.items.isEmpty()) View.VISIBLE else View.GONE
        grid.lastFocusedPos = 0
    }

    private fun hideKeyboard() = getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)

    // ------------------------------------------------------------------ voice -----------------
    private fun startVoice() {
        val i = Actions.voiceIntent(this)
        if (packageManager.resolveActivity(i, 0) == null) {
            Toast.makeText(this, "Keine Sprachsuche auf diesem Gerät verfügbar.", Toast.LENGTH_SHORT).show(); return
        }
        try { @Suppress("DEPRECATION") startActivityForResult(i, REQ_VOICE) }
        catch (e: Exception) { Toast.makeText(this, "Sprachsuche konnte nicht gestartet werden.", Toast.LENGTH_SHORT).show() }
    }

    @Deprecated("simple one-shot result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_VOICE || resultCode != RESULT_OK) return
        val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: return
        // pick the first spoken alternative that matches an app; else show the first as filter
        val apps = app.apps.visible()
        val hit = results.firstOrNull { r -> apps.any { normalize(it.label).contains(normalize(r)) } } ?: results.firstOrNull() ?: return
        search.setText(hit)
        search.setSelection(hit.length)
        grid.post { focusGrid() }
    }

    // ------------------------------------------------------------------ options ---------------
    private fun options(a: AppEntry) {
        val fav = prefs.isFavorite(a.pkg)
        val opts = arrayOf("Öffnen", if (fav) "Aus Favoriten entfernen" else "Zu Favoriten hinzufügen",
            "Im App-Menü ausblenden", "App-Info")
        AlertDialog.Builder(this).setTitle(a.label).setItems(opts) { _, which ->
            when (which) {
                0 -> launch(a)
                1 -> {
                    if (fav) prefs.removeFavorite(a.pkg) else prefs.addFavorite(a.pkg)
                    Toast.makeText(this, if (fav) "Aus Favoriten entfernt" else "Zu Favoriten hinzugefügt", Toast.LENGTH_SHORT).show()
                    adapter.notifyDataSetChanged()
                }
                2 -> {
                    prefs.setHidden(a.pkg, true)
                    Toast.makeText(this, "Ausgeblendet. Wieder einblenden: Launcher-Einstellungen > App-Menü.", Toast.LENGTH_LONG).show()
                    filter(); grid.post { focusGrid() }
                }
                3 -> Actions.start(this, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }.show()
    }

    private fun launch(a: AppEntry) {
        if (Actions.openApp(this, a.pkg)) finish()
    }

    private inner class GridAdapter(val w: Int, val h: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<AppEntry> = emptyList()
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = AppTileView(this@AppMenuActivity, prefs, w, h, showName = prefs.appMenuShowNames)
            v.name.setTextColor(Theme.text(prefs))
            v.layoutParams = RecyclerView.LayoutParams(w + dp(24), WRAP).apply { bottomMargin = dp(18) }
            v.gravity = Gravity.CENTER_HORIZONTAL
            return object : RecyclerView.ViewHolder(v) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView as AppTileView
            val a = items[position]
            v.bind(a, app.apps)
            v.badge.text = "★"
            v.badge.visibility = if (prefs.isFavorite(a.pkg)) View.VISIBLE else View.GONE
            v.setOnClickListener { launch(a) }
            v.setOnLongClickListener { options(a); true }
        }
    }

    companion object {
        const val EXTRA_VOICE = "voice"
        private const val REQ_VOICE = 7
    }
}
