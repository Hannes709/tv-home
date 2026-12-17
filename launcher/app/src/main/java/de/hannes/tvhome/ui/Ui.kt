package de.hannes.tvhome.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import de.hannes.tvhome.settings.Prefs

fun Context.dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())
fun View.dp(v: Int): Int = context.dp(v)

fun withAlpha(c: Int, a: Float) = Color.argb((a * 255).toInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

fun blend(a: Int, b: Int, t: Float): Int = Color.rgb(
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
)

/** Colours derived from the settings (and, in dynamic mode, from the current wallpaper). */
object Theme {
    var dynamicAccent: Int? = null

    fun isLight(p: Prefs) = p.themeMode == "light"
    fun accent(p: Prefs): Int = if (p.colorMode == "dynamic") dynamicAccent ?: p.accentColor else p.accentColor
    fun text(p: Prefs) = if (isLight(p)) 0xFF15181C.toInt() else Color.WHITE
    fun textDim(p: Prefs) = if (isLight(p)) 0xFF4A5058.toInt() else 0xCCFFFFFF.toInt()
    fun panel(p: Prefs) = if (isLight(p)) 0xFFF3F5F7.toInt() else 0xFF202429.toInt()
    fun panelItem(p: Prefs) = if (isLight(p)) 0x14000000 else 0x14FFFFFF
    fun tileBg(p: Prefs) = if (isLight(p)) 0xFFE6E9ED.toInt() else 0xFF2A2F36.toInt()
    /** Text colour drawn directly over the wallpaper (scrim keeps it readable). */
    fun overWallpaper(p: Prefs) = if (isLight(p) && p.wallpaperSources.isEmpty()) 0xFF15181C.toInt() else Color.WHITE
}

/** Animation durations honouring the user's settings. 0 means "jump". */
object Anim {
    enum class Kind { FOCUS, SECTION, MENU, ROWS }

    fun duration(p: Prefs, base: Long, kind: Kind): Long {
        if (!p.animEnabled) return 0
        val on = when (kind) {
            Kind.FOCUS -> p.animFocus
            Kind.SECTION -> p.animSections
            Kind.MENU -> p.animMenu
            Kind.ROWS -> p.animRows
        }
        if (!on) return 0
        return (base * 100f / p.animSpeed.coerceIn(25, 400)).toLong()
    }

    val interpolator = DecelerateInterpolator(1.6f)
}

/** Focus effect: scale, shadow and accent border. Works for any view with a rounded outline. */
object FocusEffect {
    fun attach(v: View, prefs: Prefs, border: GradientDrawable, radius: Float) {
        v.outlineProvider = RoundedOutline(radius)
        // Clip the content (banner, thumbnail) to the same corners as the focus border.
        v.clipToOutline = true
        v.foreground = border
        border.alpha = 0
        v.onFocusChangeListener = View.OnFocusChangeListener { view, has -> apply(view, prefs, border, has) }
    }

    fun apply(v: View, prefs: Prefs, border: GradientDrawable, focused: Boolean) {
        val scale = if (focused) prefs.focusScale / 100f else 1f
        val d = Anim.duration(prefs, 140, Anim.Kind.FOCUS)
        border.setStroke(v.dp(3), Theme.accent(prefs))
        v.animate().cancel()
        if (d == 0L) {
            v.scaleX = scale; v.scaleY = scale
            v.translationZ = if (focused) v.dp(10).toFloat() else 0f
        } else {
            v.animate().scaleX(scale).scaleY(scale).translationZ(if (focused) v.dp(10).toFloat() else 0f)
                .setDuration(d).setInterpolator(Anim.interpolator).start()
        }
        border.alpha = if (focused) 255 else 0
        v.invalidate()
    }

    fun border(context: Context, radius: Float) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(Color.TRANSPARENT)
        setStroke(context.dp(3), Color.WHITE)
    }
}

class RoundedOutline(private val radius: Float) : android.view.ViewOutlineProvider() {
    override fun getOutline(view: View, outline: android.graphics.Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, radius)
    }
}

fun rounded(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }

fun Context.text(sp: Float, color: Int, bold: Boolean = false, lines: Int = 1): TextView = TextView(this).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    setTextColor(color)
    typeface = Typeface.create("sans-serif" + if (bold) "-medium" else "", Typeface.NORMAL)
    maxLines = lines
    ellipsize = android.text.TextUtils.TruncateAt.END
    includeFontPadding = false
}

fun lp(w: Int, h: Int, gravity: Int = Gravity.NO_GRAVITY) = FrameLayout.LayoutParams(w, h, gravity)
fun llp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun View.margins(l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): View {
    (layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(l, t, r, b)
    return this
}

/** Animate a float property with the configured duration, or set it directly. */
fun animateValue(from: Float, to: Float, duration: Long, update: (Float) -> Unit): ValueAnimator? {
    if (duration <= 0) { update(to); return null }
    return ValueAnimator.ofFloat(from, to).apply {
        this.duration = duration
        interpolator = Anim.interpolator
        addUpdateListener { update(it.animatedValue as Float) }
        start()
    }
}
