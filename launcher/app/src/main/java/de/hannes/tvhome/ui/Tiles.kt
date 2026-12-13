package de.hannes.tvhome.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import de.hannes.tvhome.apps.AppEntry
import de.hannes.tvhome.apps.AppRepository
import de.hannes.tvhome.settings.Prefs

/**
 * App tile: the app's 16:9 banner, or its icon and name on a coloured card if it has none.
 * [showName] draws the name below the card (app menu).
 */
@SuppressLint("ViewConstructor")
class AppTileView(context: Context, private val prefs: Prefs, val w: Int, val h: Int, showName: Boolean) :
    LinearLayout(context) {
    val card = FrameLayout(context)
    private val banner = ImageView(context)
    private val iconBox = LinearLayout(context)
    private val icon = ImageView(context)
    private val iconLabel = context.text(13f, Color.WHITE, bold = true, lines = 2)
    val name: TextView = context.text(13f, Theme.overWallpaper(prefs))
    val badge: TextView = context.text(11f, Color.WHITE, bold = true)
    private val radius = context.dp(8).toFloat()
    private val border: GradientDrawable = FocusEffect.border(context, radius)
    var entry: AppEntry? = null
        private set

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        card.background = rounded(Theme.tileBg(prefs), radius)
        card.isFocusable = true
        card.isFocusableInTouchMode = true
        card.clipToOutline = true
        banner.scaleType = ImageView.ScaleType.CENTER_CROP
        card.addView(banner, lp(MATCH, MATCH))
        iconBox.orientation = VERTICAL
        iconBox.gravity = Gravity.CENTER
        icon.scaleType = ImageView.ScaleType.FIT_CENTER
        iconBox.addView(icon, llp(context.dp(40), context.dp(40)))
        iconLabel.gravity = Gravity.CENTER
        iconBox.addView(iconLabel, llp(WRAP, WRAP).apply { topMargin = context.dp(6) })
        card.addView(iconBox, lp(MATCH, MATCH))
        badge.background = rounded(0xCC000000.toInt(), context.dp(4).toFloat())
        badge.setPadding(context.dp(5), context.dp(2), context.dp(5), context.dp(2))
        badge.visibility = GONE
        card.addView(badge, lp(WRAP, WRAP, Gravity.TOP or Gravity.END).apply { setMargins(0, context.dp(6), context.dp(6), 0) })
        addView(card, llp(w, h))
        FocusEffect.attach(card, prefs, border, radius)
        name.gravity = Gravity.CENTER
        if (showName) addView(name, llp(w, WRAP).apply { topMargin = context.dp(8) })
    }

    fun bind(app: AppEntry, repo: AppRepository) {
        entry = app
        name.text = app.label
        card.contentDescription = app.label
        val b = if (app.tv) repo.banner(app.pkg) else null
        if (b != null) {
            banner.setImageDrawable(b)
            banner.visibility = VISIBLE
            iconBox.visibility = GONE
        } else {
            banner.setImageDrawable(null)
            banner.visibility = GONE
            iconBox.visibility = VISIBLE
            icon.setImageDrawable(repo.icon(app.pkg))
            iconLabel.text = app.label
        }
    }

    override fun setOnClickListener(l: OnClickListener?) = card.setOnClickListener(l)
    override fun setOnLongClickListener(l: OnLongClickListener?) = card.setOnLongClickListener(l)
}

/** Content tile: 16:9 thumbnail, title, subtitle, optional progress bar and "LIVE" badge. */
@SuppressLint("ViewConstructor")
class ContentTileView(context: Context, prefs: Prefs, w: Int, h: Int) : LinearLayout(context) {
    val card = FrameLayout(context)
    val image = ImageView(context)
    val title: TextView = context.text(14f, Theme.overWallpaper(prefs), bold = true)
    val subtitle: TextView = context.text(12f, withAlpha(Theme.overWallpaper(prefs), 0.75f))
    val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
    val badge: TextView = context.text(11f, Color.WHITE, bold = true)
    val placeholder: TextView = context.text(15f, Color.WHITE, bold = true, lines = 3)
    private val radius = context.dp(8).toFloat()
    private val border = FocusEffect.border(context, radius)

    init {
        orientation = VERTICAL
        clipChildren = false
        card.background = rounded(Theme.tileBg(prefs), radius)
        card.isFocusable = true
        card.isFocusableInTouchMode = true
        card.clipToOutline = true
        placeholder.gravity = Gravity.CENTER
        placeholder.setPadding(context.dp(10), 0, context.dp(10), 0)
        card.addView(placeholder, lp(MATCH, MATCH))
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        card.addView(image, lp(MATCH, MATCH))
        progress.max = 1000
        progress.progressTintList = android.content.res.ColorStateList.valueOf(Theme.accent(prefs))
        progress.visibility = GONE
        card.addView(progress, lp(MATCH, context.dp(4), Gravity.BOTTOM))
        badge.background = rounded(0xFFE53935.toInt(), context.dp(4).toFloat())
        badge.setPadding(context.dp(5), context.dp(2), context.dp(5), context.dp(2))
        badge.visibility = GONE
        card.addView(badge, lp(WRAP, WRAP, Gravity.TOP or Gravity.START).apply { setMargins(context.dp(6), context.dp(6), 0, 0) })
        addView(card, llp(w, h))
        addView(title, llp(w, WRAP).apply { topMargin = context.dp(8) })
        addView(subtitle, llp(w, WRAP).apply { topMargin = context.dp(3) })
        FocusEffect.attach(card, prefs, border, radius)
        // The focused tile's title scrolls when it is too long (like Android TV); others end in "…".
        // Off when animations are switched off.
        title.setSingleLine(true)
        title.marqueeRepeatLimit = -1
        val focusEffect = card.onFocusChangeListener
        card.onFocusChangeListener = OnFocusChangeListener { v, has ->
            focusEffect?.onFocusChange(v, has)
            val run = has && prefs.animEnabled
            title.ellipsize = if (run) android.text.TextUtils.TruncateAt.MARQUEE else android.text.TextUtils.TruncateAt.END
            title.isSelected = run
        }
    }

    override fun setOnClickListener(l: OnClickListener?) = card.setOnClickListener(l)
    override fun setOnLongClickListener(l: OnLongClickListener?) = card.setOnLongClickListener(l)
}

/** Round icon button (app menu, settings, microphone). */
@SuppressLint("ViewConstructor")
class RoundButton(context: Context, prefs: Prefs, iconRes: Int, label: String, size: Int = context.dp(44)) : FrameLayout(context) {
    private val border = FocusEffect.border(context, size / 2f)
    init {
        background = rounded(0x33FFFFFF, size / 2f)
        isFocusable = true
        isFocusableInTouchMode = true
        contentDescription = label
        val iv = ImageView(context)
        iv.setImageResource(iconRes)
        iv.setColorFilter(Theme.overWallpaper(prefs))
        addView(iv, lp(size * 11 / 20, size * 11 / 20, Gravity.CENTER))
        layoutParams = FrameLayout.LayoutParams(size, size)
        FocusEffect.attach(this, prefs, border, size / 2f)
    }
}

fun View.isInside(parent: View): Boolean {
    var v: View? = this
    while (v != null) {
        if (v === parent) return true
        v = v.parent as? View
    }
    return false
}
