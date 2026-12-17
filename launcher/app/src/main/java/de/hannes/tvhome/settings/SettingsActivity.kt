package de.hannes.tvhome.settings

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.keys.KeyLog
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

/**
 * Launcher settings in the style of the Android TV settings: a panel on the right, one list per
 * screen, Back goes up one level. Only launcher settings live here; system settings open the
 * original Android settings.
 */
class SettingsActivity : Activity() {
    private val app by lazy { TvHomeApp.of(this) }
    val prefs by lazy { app.prefs }
    private lateinit var panel: LinearLayout
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var list: RecyclerView
    private val adapter = ItemAdapter()
    private val stack = ArrayDeque<Pair<Screen, Int>>()   // screen + focused position
    lateinit var screens: SettingsScreens
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screens = SettingsScreens(this)
        val root = FrameLayout(this)
        root.setBackgroundColor(0x99000000.toInt())
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Theme.panel(prefs), 0f)
            setPadding(dp(32), dp(40), dp(24), dp(16))
        }
        title = text(26f, Theme.text(prefs), bold = true, lines = 2)
        subtitle = text(14f, Theme.textDim(prefs), lines = 3)
        panel.addView(title, llp(MATCH, WRAP))
        panel.addView(subtitle, llp(MATCH, WRAP).apply { topMargin = dp(4); bottomMargin = dp(18) })
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@SettingsActivity)
            adapter = this@SettingsActivity.adapter
            itemAnimator = null
            clipToPadding = false
            setPadding(0, 0, dp(8), dp(40))
        }
        panel.addView(list, llp(MATCH, 0, 1f))
        root.addView(panel, lp(dp(480), MATCH, Gravity.END))
        setContentView(root)
        val start = intent.getStringExtra(EXTRA_SCREEN)?.let { screens.byId(it) } ?: screens.main()
        push(start, animate = true)
    }

    override fun onResume() {
        super.onResume()
        if (stack.isNotEmpty()) refresh()
    }

    /** Run when this panel closes; a newer panel may already have registered its own listeners. */
    var onClose: (() -> Unit)? = null
    override fun onDestroy() { KeyLog.listener = null; onClose?.invoke(); super.onDestroy() }

    fun push(s: Screen, animate: Boolean = true) {
        if (stack.isNotEmpty()) stack[stack.lastIndex] = stack.last().first to currentPos()
        stack.addLast(s to 0)
        show(animate, forward = true)
    }

    /** Rebuild the current screen (values changed). */
    fun refresh() {
        val pos = currentPos()
        adapter.items = stack.last().first.items()
        adapter.notifyDataSetChanged()
        title.text = stack.last().first.title
        list.post { focusAt(pos) }
    }

    fun pop() {
        if (stack.size <= 1) { finish(); return }
        stack.removeLast()
        show(true, forward = false)
    }

    /** Back to [s] (e.g. after picking something several levels deeper). */
    fun popTo(s: Screen) {
        if (stack.none { it.first === s }) return
        while (stack.last().first !== s) stack.removeLast()
        show(true, forward = false)
    }

    /** Refresh after loading in the background, only if [s] is still the visible screen. */
    fun refreshIfShown(s: Screen) { if (!isDestroyed && stack.lastOrNull()?.first === s) refresh() }

    private fun currentPos(): Int = list.focusedChild?.let { list.getChildAdapterPosition(it) }?.takeIf { it >= 0 } ?: stack.lastOrNull()?.second ?: 0

    private fun show(animate: Boolean, forward: Boolean) {
        val (s, pos) = stack.last()
        title.text = s.title
        subtitle.text = s.subtitle
        subtitle.visibility = if (s.subtitle.isEmpty()) View.GONE else View.VISIBLE
        adapter.items = s.items()
        adapter.notifyDataSetChanged()
        list.scrollToPosition(pos)
        list.post { focusAt(pos) }
        val d = if (animate) Anim.duration(prefs, 180, Anim.Kind.MENU) else 0
        if (d > 0) {
            list.alpha = 0f; list.translationX = dp(if (forward) 40 else -40).toFloat()
            list.animate().alpha(1f).translationX(0f).setDuration(d).start()
        }
    }

    private fun focusAt(pos: Int) {
        val first = adapter.items.indexOfFirst { it.focusable() }
        val p = if (pos in adapter.items.indices && adapter.items[pos].focusable()) pos else first
        if (p < 0) return
        val vh = list.findViewHolderForAdapterPosition(p)
        if (vh != null) vh.itemView.requestFocus() else { list.scrollToPosition(p); list.post { list.findViewHolderForAdapterPosition(p)?.itemView?.requestFocus() } }
    }

    private fun Item.focusable() = this !is Item.Header && this !is Item.Info

    @Deprecated("stack navigation")
    override fun onBackPressed() = pop()

    // ------------------------------------------------------------------ dialogs ---------------
    fun textDialog(t: Item.TextInput) {
        val e = EditText(this).apply {
            // Saved secrets are never shown or extended: typing replaces them, empty keeps them.
            val saved = t.secret && t.get().isNotEmpty()
            if (!t.secret) setText(t.get())
            hint = if (saved) "gespeichert – zum Ersetzen neu eingeben" else t.hint
            isSingleLine = true
            inputType = if (t.secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSelection(text.length)
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0) }
        if (t.note.isNotEmpty()) box.addView(TextView(this).apply { text = t.note; textSize = 13f })
        box.addView(e)
        AlertDialog.Builder(this).setTitle(t.title).setView(box)
            .setPositiveButton("Speichern") { _, _ -> if (!t.secret || e.text.isNotBlank()) t.set(e.text.toString()); refresh() }
            .setNegativeButton("Abbrechen", null).show()
        e.requestFocus()
    }

    fun confirm(title: String, message: String, ok: String = "OK", run: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton(ok) { _, _ -> run(); refresh() }.setNegativeButton("Abbrechen", null).show()
    }

    // ------------------------------------------------------------------ adapter ---------------
    private inner class ItemAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<Item> = emptyList()
        override fun getItemCount() = items.size
        override fun getItemViewType(position: Int) = when (items[position]) { is Item.Header -> 1; is Item.Info -> 2; else -> 0 }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val row = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = RecyclerView.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(2) }
            }
            val texts = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.VERTICAL }
            val t = text(if (viewType == 1) 13f else 17f, if (viewType == 1) Theme.accent(prefs) else Theme.text(prefs), bold = viewType != 2, lines = 2)
            val s = text(13f, Theme.textDim(prefs), lines = if (viewType == 2) 12 else 3)
            texts.addView(t); texts.addView(s, llp(WRAP, WRAP).apply { topMargin = dp(3) })
            row.addView(texts, llp(0, WRAP, 1f))
            val v = text(15f, Theme.textDim(prefs))
            row.addView(v, llp(WRAP, WRAP).apply { marginStart = dp(12) })
            if (viewType == 0) {
                row.isFocusable = true
                row.setPadding(dp(16), dp(12), dp(16), dp(12))
                val bg = rounded(0, dp(10).toFloat())
                row.background = bg
                row.setOnFocusChangeListener { _, f -> bg.setColor(if (f) withAlpha(Theme.accent(prefs), 0.32f) else 0) }
            } else row.setPadding(dp(16), dp(if (viewType == 1) 18 else 6), dp(16), dp(6))
            return object : RecyclerView.ViewHolder(row) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = holder.itemView as LinearLayout
            val texts = row.getChildAt(0) as LinearLayout
            val t = texts.getChildAt(0) as TextView
            val s = texts.getChildAt(1) as TextView
            val v = row.getChildAt(1) as TextView
            fun sub(x: String) { s.text = x; s.visibility = if (x.isEmpty()) View.GONE else View.VISIBLE }
            v.text = ""
            row.setOnClickListener(null)
            row.setOnKeyListener(null)
            when (val it = items[position]) {
                is Item.Header -> { t.text = it.title.uppercase(); sub("") }
                is Item.Info -> { t.text = it.title; sub(it.text); t.visibility = if (it.title.isEmpty()) View.GONE else View.VISIBLE }
                is Item.Nav -> { t.text = it.title; sub(it.summary()); v.text = "›"; row.setOnClickListener { _ -> push(it.screen()) } }
                is Item.Toggle -> {
                    t.text = it.title; sub(it.summary); v.text = if (it.get()) "An" else "Aus"
                    row.setOnClickListener { _ -> it.set(!it.get()); notifyItemChanged(position) ; refresh() }
                }
                is Item.Choice -> {
                    t.text = it.title
                    val cur = it.get()
                    sub(it.options().firstOrNull { o -> o.first == cur }?.second ?: cur)
                    v.text = "›"
                    row.setOnClickListener { _ -> push(choiceScreen(it)) }
                }
                is Item.Slider -> {
                    t.text = it.title; sub("◀ ▶ zum Ändern"); v.text = it.format(it.get())
                    row.setOnKeyListener { _, code, e ->
                        if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                        val d = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -it.step; KeyEvent.KEYCODE_DPAD_RIGHT -> it.step; else -> 0 }
                        if (d == 0) return@setOnKeyListener false
                        it.set((it.get() + d).coerceIn(it.min, it.max)); v.text = it.format(it.get()); true
                    }
                }
                is Item.Action -> { t.text = it.title; sub(it.summary()); row.setOnClickListener { _ -> it.run() } }
                is Item.TextInput -> {
                    t.text = it.title
                    val cur = it.get()
                    sub(if (cur.isEmpty()) it.empty else if (it.secret) "•••••• (gespeichert)" else cur)
                    row.setOnClickListener { _ -> textDialog(it) }
                }
            }
        }
    }

    private fun choiceScreen(c: Item.Choice) = Screen(c.title, c.note) {
        val cur = c.get()
        c.options().map { (value, label) ->
            Item.Action(if (value == cur) "●  $label" else "○  $label") { c.set(value); pop() }
        }
    }

    companion object { const val EXTRA_SCREEN = "screen" }
}
