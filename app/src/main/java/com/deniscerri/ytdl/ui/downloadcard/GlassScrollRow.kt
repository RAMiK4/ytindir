package com.deniscerri.ytdl.ui.downloadcard

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.HorizontalScrollView
import kotlin.math.abs

/**
 * YTindir: a sideways row of the download card (the quality capsules, the option buttons). The card's
 * pages (ViewPager2) and the sheet itself also take sideways and vertical drags: without this a row
 * would lose its own drags, and taps that move a little, to them. The row keeps a gesture that starts
 * on it while it can scroll that way; a mostly vertical drag still goes to the sheet.
 */
class GlassScrollRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var decided = false

    private fun canScrollSideways() = canScrollHorizontally(1) || canScrollHorizontally(-1)

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        claim(ev)
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        claim(ev)
        return super.onTouchEvent(ev)
    }

    private fun claim(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                decided = false
                // taps on a capsule are the row's too: the pages must not take them when the finger moves a bit
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (decided) return
                val dx = abs(ev.x - downX)
                val dy = abs(ev.y - downY)
                if (dx < touchSlop && dy < touchSlop) return
                decided = true
                val sideways = dx > dy
                // a vertical drag (or a sideways one the row can't scroll) goes back to the sheet and the pages
                if (!sideways || !canScrollSideways()) parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                decided = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
    }
}
