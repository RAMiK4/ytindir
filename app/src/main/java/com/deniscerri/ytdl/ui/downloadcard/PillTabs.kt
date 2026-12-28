package com.deniscerri.ytdl.ui.downloadcard

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import com.deniscerri.ytdl.R
import com.google.android.material.tabs.TabLayout
import kotlin.math.ceil

/**
 * YTindir: the names in the cards' pill of tabs (Audio, Video, Image) on one line in every language: a name too
 * long for an equal share ("Изображение") gets a wider tab, then the pill grows, and only then the text shrinks
 */
object PillTabs {
    /** [width] of the pill, [weights] of its tabs and [textScale] of their names */
    data class Fit(val width: Float, val weights: List<Float>, val textScale: Float)

    /** [names]: the width of each name; [padding]: what a tab adds to it; the pill is [width] wide, [maxWidth] at most */
    fun fit(names: List<Float>, padding: Float, width: Float, maxWidth: Float): Fit {
        val needed = names.map { it + padding }
        val total = needed.sum()
        val pill = total.coerceIn(width, maxOf(width, maxWidth))
        // all of them fit in equal tabs
        if (needed.isEmpty() || needed.max() <= pill / needed.size) return Fit(pill, needed.map { 1f }, 1f)
        val spare = (pill - total) / needed.size
        if (spare >= 0) return Fit(pill, needed.map { it + spare }, 1f)
        val scale = ((pill - padding * names.size) / names.sum()).coerceAtLeast(0.6f)
        return Fit(pill, names.map { it * scale + padding }, scale)
    }

    /** [widthDp]: the pill's usual width; call it once the tabs have their names and the hidden ones are hidden */
    fun apply(tabLayout: TabLayout, widthDp: Int) {
        val strip = tabLayout.getChildAt(0) as? ViewGroup ?: return
        val tabs = strip.children.filter { it.isVisible }.toList()
        val names = tabs.map { tab -> (tab as? ViewGroup)?.children?.filterIsInstance<TextView>()?.firstOrNull() ?: return }
        val metrics = tabLayout.resources.displayMetrics
        // (the style's own size: a name that was on two lines already has a smaller one)
        val style = tabLayout.context.obtainStyledAttributes(R.style.YTindir_Glass_TabText, intArrayOf(android.R.attr.textSize))
        val textSize = style.getDimension(0, 14 * metrics.scaledDensity)
        style.recycle()
        // (a tab's own padding and some air between the names)
        val padding = tabs.maxOf { it.paddingLeft + it.paddingRight } + 12 * metrics.density
        val side = 16 * metrics.density
        val room = ((tabLayout.parent as? View)?.width?.takeIf { it > 0 } ?: metrics.widthPixels) - 2 * side
        val fit = fit(names.map { name ->
            val paint = android.text.TextPaint(name.paint).apply { this.textSize = textSize }
            ceil(paint.measureText(name.text.toString()))
        }, padding, widthDp * metrics.density, room)

        tabs.forEachIndexed { i, tab ->
            tab.layoutParams = (tab.layoutParams as LinearLayout.LayoutParams).apply { width = 0; weight = fit.weights[i] }
            names[i].setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * fit.textScale)
        }
        tabLayout.layoutParams = tabLayout.layoutParams.apply { width = ceil(fit.width).toInt() }
    }
}
