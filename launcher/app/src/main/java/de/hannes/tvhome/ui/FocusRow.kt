package de.hannes.tvhome.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * RecyclerView for D-pad use:
 *  - remembers the last focused item and returns to it when focus comes back from another row;
 *  - left/right at the ends of a horizontal row stay put instead of jumping to another row;
 *  - keeps the focused item a little away from the edge so neighbours stay visible.
 */
open class FocusRow(context: Context, horizontal: Boolean = true, columns: Int = 0) : RecyclerView(context) {
    var lastFocusedPos = 0
    var onItemFocused: ((Int) -> Unit)? = null
    private val horizontal = horizontal && columns == 0

    init {
        layoutManager = if (columns > 0) GridLayoutManager(context, columns)
        else EdgeAwareLayoutManager(context, if (horizontal) HORIZONTAL else VERTICAL)
        clipChildren = false
        clipToPadding = false
        itemAnimator = null
        isFocusable = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        overScrollMode = OVER_SCROLL_NEVER
        setHasFixedSize(true)
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        if (child != null) {
            val pos = getChildAdapterPosition(child)
            if (pos != NO_POSITION) {
                lastFocusedPos = pos
                onItemFocused?.invoke(pos)
            }
        }
    }

    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        if (!hasFocus() && adapter != null && adapter!!.itemCount > 0) {
            val pos = lastFocusedPos.coerceIn(0, adapter!!.itemCount - 1)
            val vh = findViewHolderForAdapterPosition(pos)
            if (vh != null) {
                vh.itemView.addFocusables(views, direction, focusableMode)
                return
            }
        }
        super.addFocusables(views, direction, focusableMode)
    }

    override fun onRequestFocusInDescendants(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        val vh = findViewHolderForAdapterPosition(lastFocusedPos)
        if (vh != null && vh.itemView.requestFocus(direction, previouslyFocusedRect)) return true
        return super.onRequestFocusInDescendants(direction, previouslyFocusedRect)
    }

    override fun focusSearch(focused: View, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (horizontal && (direction == FOCUS_LEFT || direction == FOCUS_RIGHT)) {
            if (next == null || !next.isInside(this)) return focused
        }
        return next
    }

    fun focusPosition(pos: Int) {
        lastFocusedPos = pos
        val vh = findViewHolderForAdapterPosition(pos)
        if (vh != null) vh.itemView.requestFocus() else {
            scrollToPosition(pos)
            post { findViewHolderForAdapterPosition(pos)?.itemView?.requestFocus() }
        }
    }

    /** Scrolls so the focused child keeps one tile of space to the edges where possible. */
    private class EdgeAwareLayoutManager(context: Context, orientation: Int) : LinearLayoutManager(context, orientation, false) {
        override fun requestChildRectangleOnScreen(parent: RecyclerView, child: View, rect: Rect, immediate: Boolean, focusedChildVisible: Boolean): Boolean {
            if (orientation != HORIZONTAL) return super.requestChildRectangleOnScreen(parent, child, rect, immediate, focusedChildVisible)
            val margin = child.width / 2
            val left = child.left - margin - parent.paddingLeft
            val right = child.right + margin - (parent.width - parent.paddingRight)
            val dx = when {
                left < 0 -> left
                right > 0 -> right
                else -> 0
            }
            if (dx == 0) return false
            // While a smooth scroll is still running (key held down), jump instead: queued smooth
            // scrolls let the focused tile fall behind the layout and lose the focus.
            if (immediate || parent.scrollState != SCROLL_STATE_IDLE) { parent.stopScroll(); parent.scrollBy(dx, 0) }
            else parent.smoothScrollBy(dx, 0)
            return true
        }
    }
}
