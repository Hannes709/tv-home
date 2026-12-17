package de.hannes.tvhome.home

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import de.hannes.tvhome.R
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.apps.AppEntry
import de.hannes.tvhome.apps.AppMenuActivity
import de.hannes.tvhome.content.ContentItem
import de.hannes.tvhome.content.LaunchSpec
import de.hannes.tvhome.content.RowMixer
import de.hannes.tvhome.keys.Actions
import de.hannes.tvhome.keys.KeyLog
import de.hannes.tvhome.keys.KeyRemapService
import de.hannes.tvhome.keys.RemapKeys
import de.hannes.tvhome.settings.SettingsActivity
import de.hannes.tvhome.ui.Anim
import de.hannes.tvhome.ui.AppTileView
import de.hannes.tvhome.ui.ContentTileView
import de.hannes.tvhome.ui.FocusRow
import de.hannes.tvhome.ui.MATCH
import de.hannes.tvhome.ui.RoundButton
import de.hannes.tvhome.ui.Theme
import de.hannes.tvhome.ui.WRAP
import de.hannes.tvhome.ui.animateValue
import de.hannes.tvhome.ui.dp
import de.hannes.tvhome.ui.isInside
import de.hannes.tvhome.ui.llp
import de.hannes.tvhome.ui.lp
import de.hannes.tvhome.ui.text
import de.hannes.tvhome.ui.withAlpha
import de.hannes.tvhome.wallpaper.WallpaperController
import de.hannes.tvhome.wallpaper.applyDynamicAccent
import de.hannes.tvhome.weather.Weather
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Home screen. Top: status bar with the app-menu and settings buttons. Middle: one row of
 * favourites. Below the fold: one row per content provider, revealed only when you press Down.
 */
class HomeActivity : Activity() {
    private val app by lazy { TvHomeApp.of(this) }
    private val prefs by lazy { app.prefs }
    private val scope = MainScope()
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var root: FrameLayout
    private lateinit var column: LinearLayout
    private lateinit var top: FrameLayout
    private lateinit var contentSection: LinearLayout
    private lateinit var scrim: View
    private lateinit var status: StatusView
    private lateinit var favRow: FocusRow
    private lateinit var favAdapter: FavAdapter
    private lateinit var downHint: TextView
    private lateinit var quick: QuickPanel
    private lateinit var wallpaper: WallpaperController
    private lateinit var btnApps: View

    private var inContent = false
    private var moving: String? = null      // package being moved in the favourites row
    private var uiSignature = ""
    private val rowViews = LinkedHashMap<String, RowHolder>()
    private val contentListener = { renderContent() }

    private val tick = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { status.updateClock() }
    }
    private val packages = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { app.apps.invalidate(); refreshFavorites() }
    }
    private val periodic = object : Runnable {
        override fun run() {
            app.content.refreshStale()
            refreshWeather()
            app.immich.syncIfDue()
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.apps.seedFavoritesIfNeeded()
        buildUi()
        handleSection(intent)
    }

    // ------------------------------------------------------------------ layout ----------------
    private fun buildUi() {
        uiSignature = signature()
        val sh = resources.displayMetrics.heightPixels
        root = FrameLayout(this).apply { clipChildren = false }
        val wpLayer = FrameLayout(this)
        root.addView(wpLayer, lp(MATCH, MATCH))
        scrim = View(this)
        root.addView(scrim, lp(MATCH, MATCH))
        updateScrim(0f)

        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        val viewport = Viewport(this)
        viewport.addView(column)
        root.addView(viewport, lp(MATCH, MATCH))

        // --- top section: exactly one screen high
        top = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        column.addView(top, llp(MATCH, sh))
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        btnApps = RoundButton(this, prefs, R.drawable.ic_apps, "App-Menü").apply {
            setOnClickListener { openAppMenu() }
            id = View.generateViewId()
        }
        bar.addView(btnApps)
        bar.addView(View(this), llp(0, 1, 1f))
        status = StatusView(this, prefs)
        bar.addView(status, llp(WRAP, WRAP))
        val btnSettings = RoundButton(this, prefs, R.drawable.ic_settings, "Einstellungen").apply {
            setOnClickListener { quick.open() }
            setOnLongClickListener { startActivity(Intent(this@HomeActivity, SettingsActivity::class.java)); true }
        }
        bar.addView(btnSettings, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(24) })
        top.addView(bar, lp(MATCH, WRAP, Gravity.TOP).apply { setMargins(dp(48), dp(32), dp(48), 0) })

        val favBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        val favLabel = text(16f, withAlpha(Theme.overWallpaper(prefs), 0.85f), bold = true).apply { text = "Favoriten" }
        favBlock.addView(favLabel, llp(WRAP, WRAP).apply { marginStart = dp(48); bottomMargin = dp(4) })
        val tw = dp(176); val th = dp(99)
        favRow = FocusRow(this).apply { setPadding(dp(48), dp(14), dp(48), dp(14)) }
        favAdapter = FavAdapter(tw, th)
        favRow.adapter = favAdapter
        favBlock.addView(favRow, llp(MATCH, th + dp(28)))
        downHint = text(14f, withAlpha(Theme.overWallpaper(prefs), 0.7f)).apply { text = "▾  Empfehlungen" }
        favBlock.addView(downHint, llp(WRAP, WRAP).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(18) })
        // label + row + hint must stay on screen, however low the row is set
        val blockH = dp(26) + th + dp(28) + dp(44)
        val favTop = (sh * prefs.favoritesPosition / 100f).toInt() - dp(26)
        top.addView(favBlock, lp(MATCH, WRAP, Gravity.TOP).apply { topMargin = favTop.coerceIn(dp(120), sh - blockH - dp(12)) })

        // --- content rows below the fold
        contentSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false
            setPadding(0, dp(8), 0, dp(120))
        }
        column.addView(contentSection, llp(MATCH, WRAP))

        quick = QuickPanel(this, prefs) { wallpaper.next() }
        root.addView(quick, lp(MATCH, MATCH))

        setContentView(root)
        wallpaper = WallpaperController(this, prefs, wpLayer, scope) { accent -> applyDynamicAccent(prefs, accent) }

        root.viewTreeObserver.addOnGlobalFocusChangeListener { old, now ->
            // A tile that loses the focus by itself (old == null) hands it to the first focusable
            // view at the top. Put it back into the row instead of scrolling up.
            if (old == null && now != null && inContent && !rendering && !now.isInside(contentSection)) {
                val row = lastContentRow?.let { rowViews[it] }?.takeIf { it.adapter.itemCount > 0 }
                if (row != null) {
                    row.list.focusPosition(row.list.lastFocusedPos.coerceIn(0, row.adapter.itemCount - 1))
                    return@addOnGlobalFocusChangeListener
                }
            }
            if (now != null) onFocusMoved(now)
        }
        refreshFavorites()
        renderContent()
        status.updateClock()
        status.updateWeather(Weather.cached(prefs))
        favRow.post { focusFavorites() }
    }

    private fun signature() = listOf(prefs.themeMode, prefs.colorMode, prefs.accentColor, prefs.focusScale, prefs.favoritesPosition, prefs.clock24h,
        prefs.wallpaperSources, prefs.wallpaperBrightness, prefs.wallpaperDim, prefs.wallpaperFit, prefs.fixedBgColor,
        prefs.wallpaperExcluded, prefs.wallpaperAuto, prefs.wallpaperIntervalMin, prefs.weatherEnabled, prefs.weatherFahrenheit).joinToString("|")

    private fun updateScrim(content: Float) {
        val dim = prefs.wallpaperDim / 100f
        val topA = (dim * 0.6f + 0.25f).coerceAtMost(0.95f)
        val botA = (dim + 0.25f + content * 0.35f).coerceAtMost(0.95f)
        val midA = (dim + content * 0.45f).coerceAtMost(0.95f)
        scrim.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(withAlpha(0, topA), withAlpha(0, midA), withAlpha(0, botA)))
    }

    // ------------------------------------------------------------------ lifecycle -------------
    override fun onStart() {
        super.onStart()
        if (signature() != uiSignature) { recreate(); return }
        wallpaper.start()
        app.immich.onChanged = { wallpaper.reload() }
        registerReceiver(tick, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        })
        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        app.content.addListener(contentListener)
    }

    override fun onResume() {
        super.onResume()
        status.updateClock()
        if (app.apps.refreshIfChanged()) refreshFavorites() else favAdapter.notifyDataSetChanged()
        handler.removeCallbacks(periodic)
        handler.post(periodic)
        renderContent()
        if (currentFocus == null || currentFocus === btnApps && !inContent) favRow.post { focusFavorites() }
    }

    override fun onPause() {
        handler.removeCallbacks(periodic)
        endMove()
        super.onPause()
    }

    override fun onStop() {
        app.immich.onChanged = null
        wallpaper.stop()
        runCatching { unregisterReceiver(tick) }
        runCatching { unregisterReceiver(packages) }
        app.content.removeListener(contentListener)
        super.onStop()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    /** Home pressed while already home: back to the top, panels closed. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getStringExtra(EXTRA_SECTION) == null) {
            quick.close(); endMove()
            if (inContent) showTop(focus = true)
        }
        handleSection(intent)
    }

    private fun handleSection(i: Intent?) {
        when (i?.getStringExtra(EXTRA_SECTION)) {
            "content" -> root.post { focusFirstContent() }
            "quick" -> root.post { quick.open() }
        }
        i?.removeExtra(EXTRA_SECTION)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) rowViews.values.forEach { it.adapter.trim() }
    }

    // ------------------------------------------------------------------ keys ------------------
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (prefs.keyDiagnostics || de.hannes.tvhome.BuildConfig.DEBUG) KeyLog.add("Launcher", e)
        // Remapped keys, when the accessibility service is off (only works while home is in front)
        if (!KeyRemapService.running) {
            prefs.keyBindings[RemapKeys.id(e.keyCode)]?.let { action ->
                if (e.action == KeyEvent.ACTION_UP) Actions.run(this, action)
                return true
            }
        }
        if (moving != null && e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { moveFavorite(-1); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { moveFavorite(1); return true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK -> { endMove(); return true }
            }
        }
        if (e.keyCode == KeyEvent.KEYCODE_MENU && e.action == KeyEvent.ACTION_UP) {
            val f = currentFocus
            if (f != null && f.isInside(favRow)) { (favRow.focusedChild as? AppTileView)?.entry?.let { favoriteOptions(it) }; return true }
        }
        return super.dispatchKeyEvent(e)
    }

    @Deprecated("Back on the home screen does nothing except leaving sub-areas.")
    override fun onBackPressed() {
        when {
            quick.isOpen -> quick.close()
            moving != null -> endMove()
            inContent -> showTop(focus = true)
            else -> Unit   // stay on the home screen
        }
    }

    // ------------------------------------------------------------------ focus / sections -------
    /** Key of the content row that last had the focus. */
    private var lastContentRow: String? = null

    private fun onFocusMoved(v: View) {
        if (rendering) return      // rows being rebuilt: focus is put back afterwards
        if (v.isInside(contentSection)) {
            lastContentRow = rowViews.entries.firstOrNull { v.isInside(it.value.list) }?.key
            val row = generateSequence(v) { it.parent as? View }.firstOrNull { it.parent === contentSection }
            if (row != null) scrollColumnTo(-(contentSection.top + row.top - dp(70)).toFloat(), content = true)
        } else if (v.isInside(top) && inContent) {
            showTop(focus = false)
        }
    }

    private var colAnim: android.animation.ValueAnimator? = null
    private fun scrollColumnTo(y: Float, content: Boolean) {
        val was = inContent
        inContent = content
        if (column.translationY == y && was == content) return
        colAnim?.cancel()
        val from = column.translationY
        val startScrim = if (was) 1f else 0f
        val endScrim = if (content) 1f else 0f
        val kind = if (was != content) Anim.Kind.SECTION else Anim.Kind.ROWS
        colAnim = animateValue(0f, 1f, Anim.duration(prefs, 260, kind)) { t ->
            column.translationY = from + (y - from) * t
            updateScrim(startScrim + (endScrim - startScrim) * t)
        }
    }

    private fun showTop(focus: Boolean) {
        scrollColumnTo(0f, content = false)
        if (focus) focusFavorites()
    }

    private fun focusFavorites() {
        if (favAdapter.itemCount > 0) favRow.focusPosition(favRow.lastFocusedPos.coerceIn(0, favAdapter.itemCount - 1))
        else btnApps.requestFocus()
    }

    private fun focusFirstContent() {
        val first = rowViews.values.firstOrNull { it.adapter.itemCount > 0 } ?: return
        first.list.requestFocus()
    }

    // ------------------------------------------------------------------ favourites -------------
    private fun refreshFavorites() {
        favAdapter.items = app.apps.favorites()
        favAdapter.notifyDataSetChanged()
    }

    private fun openAppMenu() {
        startActivity(Intent(this, AppMenuActivity::class.java))
    }

    private fun favoriteOptions(a: AppEntry) {
        val opts = arrayOf("Öffnen", "Verschieben", "Aus Favoriten entfernen", "App-Info")
        AlertDialog.Builder(this).setTitle(a.label).setItems(opts) { _, which ->
            when (which) {
                0 -> Actions.openApp(this, a.pkg)
                1 -> startMove(a.pkg)
                2 -> { prefs.removeFavorite(a.pkg); refreshFavorites(); focusFavorites() }
                3 -> Actions.start(this, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }.show()
    }

    private fun startMove(pkg: String) {
        moving = pkg
        favAdapter.notifyDataSetChanged()
        favRow.post { favRow.focusPosition(prefs.favorites.indexOf(pkg).coerceAtLeast(0)) }
    }

    private fun moveFavorite(delta: Int) {
        val pkg = moving ?: return
        val to = prefs.moveFavorite(pkg, delta)
        if (to < 0) return
        favAdapter.items = app.apps.favorites()
        favAdapter.notifyDataSetChanged()
        favRow.post { favRow.focusPosition(favAdapter.items.indexOfFirst { it.pkg == pkg }.coerceAtLeast(0)) }
    }

    private fun endMove() {
        if (moving == null) return
        moving = null
        favAdapter.notifyDataSetChanged()
    }

    private inner class FavAdapter(val w: Int, val h: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<AppEntry> = emptyList()
        override fun getItemCount() = if (items.isEmpty()) 1 else items.size
        override fun getItemViewType(position: Int) = if (items.isEmpty()) 1 else 0
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = AppTileView(this@HomeActivity, prefs, w, h, showName = false)
            v.layoutParams = RecyclerView.LayoutParams(w + dp(20), WRAP)
            return object : RecyclerView.ViewHolder(v) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView as AppTileView
            if (items.isEmpty()) {
                v.bind(AppEntry(packageName, "Favoriten hinzufügen", false, false), app.apps)
                v.badge.visibility = View.GONE
                v.setOnClickListener { openAppMenu() }
                v.setOnLongClickListener(null)
                return
            }
            val a = items[position]
            v.bind(a, app.apps)
            v.badge.text = "◀ ▶"
            v.badge.visibility = if (moving == a.pkg) View.VISIBLE else View.GONE
            v.setOnClickListener { if (moving != null) endMove() else Actions.openApp(this@HomeActivity, a.pkg) }
            v.setOnLongClickListener { favoriteOptions(a); true }
        }
    }

    // ------------------------------------------------------------------ content rows -----------
    private class RowHolder(val view: LinearLayout, val title: TextView, val list: FocusRow, val adapter: ContentAdapter)

    /** True while [renderContent] changes rows, so focus hiccups do not scroll the screen. */
    private var rendering = false

    /**
     * Rows reload in the background. Rebuilding or reordering them must not take the focus away
     * from the tile you are on (it used to jump back to the favourites): remember the focused
     * row and item before, put the focus back afterwards.
     */
    private fun renderContent() {
        val f = currentFocus
        val focusedRow = if (inContent && f != null && f.isInside(contentSection))
            rowViews.entries.firstOrNull { f.isInside(it.value.list) } else null
        val focusedPos = focusedRow?.value?.list?.lastFocusedPos ?: -1
        val focusedId = focusedRow?.value?.adapter?.items?.getOrNull(focusedPos)?.id
        val focusedIndex = focusedRow?.let { contentSection.indexOfChild(it.value.view) } ?: -1
        rendering = true
        try { buildContent() } finally { rendering = false }
        if (focusedRow == null) return
        val f2 = currentFocus
        val h = rowViews[focusedRow.key]
        if (h != null && f2 != null && f2.isInside(h.list)) { onFocusMoved(f2); return }   // still where it was
        // same row (by key), else the row now at the old place, else the nearest row with items
        val target = h?.takeIf { it.adapter.itemCount > 0 }
            ?: rowViews.values.filter { it.adapter.itemCount > 0 }
                .minByOrNull { kotlin.math.abs(contentSection.indexOfChild(it.view) - focusedIndex) }
        if (target == null) { showTop(focus = true); return }
        val pos = target.adapter.items.indexOfFirst { it.id == focusedId }.takeIf { it >= 0 }
            ?: focusedPos.coerceIn(0, target.adapter.itemCount - 1)
        target.list.focusPosition(pos)
    }

    private fun buildContent() {
        val wanted = LinkedHashMap<String, Pair<String, List<ContentItem>>>()
        val notes = mutableListOf<String>()
        val visible = app.content.visibleRows()
        val all = visible.flatMap { it.second.rows }
        for (r in RowMixer.arrange(all, prefs.contentContinueRow, prefs.contentForYouRow, prefs.contentProviderRows))
            wanted[r.key] = r.title to r.items
        if (visible.isEmpty()) wanted["setup"] = "Empfehlungen" to listOf(setupItem())
        for ((src, st) in visible) {
            if (st.rows.isEmpty()) when {
                st.loading -> notes += "${src.name}: wird geladen …"
                st.error != null && prefs.contentShowErrors -> notes += "${src.name}: ${st.error}"
            } else if (st.error != null && prefs.contentShowErrors) {
                notes += "${src.name}: ${st.error} (zeige gespeicherte Inhalte)"
            }
        }
        // remove rows that disappeared
        val it = rowViews.entries.iterator()
        while (it.hasNext()) {
            val (k, h) = it.next()
            if (k !in wanted) { contentSection.removeView(h.view); it.remove() }
        }
        // add / update in order
        var index = 0
        for ((key, pair) in wanted) {
            val h = rowViews.getOrPut(key) { newRow().also { contentSection.addView(it.view, index) } }
            if (contentSection.indexOfChild(h.view) != index) { contentSection.removeView(h.view); contentSection.addView(h.view, index) }
            h.title.text = pair.first
            h.adapter.update(pair.second)
            index++
        }
        // status notes at the end
        (contentSection.findViewWithTag<View>("notes"))?.let { contentSection.removeView(it) }
        if (notes.isNotEmpty()) {
            val t = text(13f, withAlpha(Theme.overWallpaper(prefs), 0.6f), lines = 6).apply { tag = "notes"; text = notes.joinToString("\n") }
            contentSection.addView(t, llp(WRAP, WRAP).apply { marginStart = dp(48); topMargin = dp(12) })
        }
        downHint.visibility = if (wanted.isNotEmpty()) View.VISIBLE else View.INVISIBLE
    }

    /** Shown below the favourites while no provider is set up, so "Down" leads somewhere useful. */
    private fun setupItem() = ContentItem("setup", "Anbieter einrichten", "Jellyfin, YouTube, Twitch, Plex …",
        launch = LaunchSpec(action = Intent.ACTION_MAIN, component = "$packageName/${SettingsActivity::class.java.name}",
            extras = mapOf(SettingsActivity.EXTRA_SCREEN to "content")))

    private fun newRow(): RowHolder {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        val t = text(17f, Theme.overWallpaper(prefs), bold = true)
        t.setShadowLayer(dp(6).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt())
        v.addView(t, llp(WRAP, WRAP).apply { marginStart = dp(48); topMargin = dp(18) })
        val w = dp(232); val h = dp(130)
        val list = FocusRow(this).apply { setPadding(dp(48), dp(12), dp(48), dp(8)) }
        val ad = ContentAdapter(w, h)
        list.adapter = ad
        v.addView(list, llp(MATCH, h + dp(76)))
        return RowHolder(v, t, list, ad)
    }

    private inner class ContentAdapter(val w: Int, val h: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<ContentItem> = emptyList()
        /** Diffs by item id, so the tile that has the focus keeps its view (and the focus). */
        fun update(n: List<ContentItem>) {
            if (n == items) return
            val old = items
            items = n
            androidx.recyclerview.widget.DiffUtil.calculateDiff(object : androidx.recyclerview.widget.DiffUtil.Callback() {
                override fun getOldListSize() = old.size
                override fun getNewListSize() = n.size
                override fun areItemsTheSame(o: Int, p: Int) = old[o].id == n[p].id
                override fun areContentsTheSame(o: Int, p: Int) = old[o] == n[p]
            }).dispatchUpdatesTo(this)
        }
        fun trim() {}
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = ContentTileView(this@HomeActivity, prefs, w, h)
            v.layoutParams = RecyclerView.LayoutParams(w + dp(20), WRAP)
            return object : RecyclerView.ViewHolder(v) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView as ContentTileView
            val item = items[position]
            v.title.text = item.title
            v.subtitle.text = item.subtitle
            v.placeholder.text = item.title
            v.card.contentDescription = "${item.title}, ${item.subtitle}"
            v.badge.text = "LIVE"
            v.badge.visibility = if (item.live) View.VISIBLE else View.GONE
            if (item.progress > 0) { v.progress.visibility = View.VISIBLE; v.progress.progress = (item.progress * 1000).toInt() }
            else v.progress.visibility = View.GONE
            app.images.load(item.image, v.image, w, h)
            v.setOnClickListener { Actions.open(this@HomeActivity, item.launch) }
        }
    }

    // ------------------------------------------------------------------ weather ---------------
    private fun refreshWeather() {
        if (!prefs.weatherEnabled) { status.updateWeather(null); return }
        scope.launch { status.updateWeather(Weather.current(prefs)) }
    }

    companion object {
        const val EXTRA_SECTION = "section"
    }
}

/** Lays out its single child at full natural height; the home screen moves it with translationY. */
private class Viewport(c: Context) : FrameLayout(c) {
    init { clipChildren = true }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec); val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).let { it.layout(0, 0, it.measuredWidth, it.measuredHeight) }
    }
}
