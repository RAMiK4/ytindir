package com.deniscerri.ytdl.util

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.style.ReplacementSpan
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

/**
 * YTindir: the logo drawn over the text "YTindir": the app icon's mark (the V arrow over its bar) when [withMark],
 * then "YT" in Oswald SemiBold in the accent (with a soft glow of it in the dark theme), and "indir" in
 * Oswald Regular in the text's own colour. The size is the text's size, so the same span fits a toolbar and a header.
 *
 * With the glow the span is wider by [glowPad] on both sides and its line a little taller, so the glow fades out
 * inside the text's own box: a TextView cuts what is drawn outside it, which gave the glow a straight left edge.
 * The logo itself starts [glowPad] in; [ThemeUtil.logoGlowPad] gives the caller that width to pull it back by.
 */
class LogoSpan(
    private val strong: Typeface?,
    private val regular: Typeface?,
    private val start: Int,
    private val end: Int,
    private val glow: Boolean,
    private val withMark: Boolean,
) : ReplacementSpan() {

    private fun paintFor(base: Paint, typeface: Typeface?) = TextPaint(base).apply {
        isAntiAlias = true
        if (typeface != null) this.typeface = typeface
        shader = null
        clearShadowLayer()
    }

    private fun capHeight(paint: Paint): Float {
        val bounds = Rect()
        paint.getTextBounds("YT", 0, 2, bounds)
        return bounds.height().toFloat()
    }

    private fun markWidth(cap: Float) = if (withMark) cap * MARK_W / MARK_H + cap * 0.32f else 0f

    private fun pad(cap: Float) = if (glow) glowPad(cap) else 0f

    override fun getSize(paint: Paint, text: CharSequence?, s: Int, e: Int, fm: Paint.FontMetricsInt?): Int {
        val yt = paintFor(paint, strong)
        val rest = paintFor(paint, regular)
        val cap = capHeight(yt)
        val pad = pad(cap)
        if (fm != null) {
            val m = yt.fontMetricsInt
            // room for the glow above the capitals and under the baseline too
            val above = -(cap + pad).roundToInt()
            val below = pad.roundToInt()
            fm.ascent = minOf(m.ascent, above); fm.top = minOf(m.top, above)
            fm.descent = maxOf(m.descent, below); fm.bottom = maxOf(m.bottom, below)
            fm.leading = m.leading
        }
        return (pad + markWidth(cap) + yt.measureText("YT") + rest.measureText("indir") + cap * 0.12f + pad).roundToInt()
    }

    override fun draw(canvas: Canvas, text: CharSequence?, s: Int, e: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val yt = paintFor(paint, strong)
        val cap = capHeight(yt)
        var left = x + pad(cap)

        if (withMark) {
            // the icon's mark, as tall as the capitals: the V arrow (44,34 100,78 156,34 100,132) over a bar (62..138, 150..166)
            val scale = cap / MARK_H
            val ox = left - 38.5f * scale
            val oy = y - cap - 28.5f * scale
            fun px(v: Float) = ox + v * scale
            fun py(v: Float) = oy + v * scale
            val arrow = Path().apply {
                moveTo(px(44f), py(34f)); lineTo(px(100f), py(78f)); lineTo(px(156f), py(34f)); lineTo(px(100f), py(132f)); close()
            }
            val bar = RectF(px(62f), py(150f), px(138f), py(166f))
            val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 11f * scale
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(px(40f), py(175f), px(160f), py(25f), start, end, Shader.TileMode.CLAMP)
                if (glow) setShadowLayer(cap * 0.28f, 0f, 0f, ColorUtils.setAlphaComponent(start, 150))
            }
            canvas.drawPath(arrow, mark)
            canvas.drawRoundRect(bar, 4f * scale, 4f * scale, mark)
            left += markWidth(cap)
        }

        yt.shader = LinearGradient(left, y.toFloat(), left + yt.measureText("YT"), y - cap, start, end, Shader.TileMode.CLAMP)
        if (glow) yt.setShadowLayer(cap * 0.3f, 0f, 0f, ColorUtils.setAlphaComponent(start, 140))
        canvas.drawText("YT", left, y.toFloat(), yt)
        left += yt.measureText("YT") + cap * 0.03f

        val rest = paintFor(paint, regular)
        rest.color = paint.color
        canvas.drawText("indir", left, y.toFloat(), rest)
    }

    companion object {
        private const val MARK_W = 112f + 11f
        private const val MARK_H = 132f + 11f

        /** how far the glow reaches past the letters: its blur radius (0.3 of the capitals) and the fade after it */
        fun glowPad(cap: Float) = cap * 0.6f

        /** the height of the capitals "YT" in [typeface] at [textSize] px */
        fun capHeight(typeface: Typeface?, textSize: Float): Float {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.textSize = textSize; if (typeface != null) this.typeface = typeface }
            val bounds = Rect()
            paint.getTextBounds("YT", 0, 2, bounds)
            return bounds.height().toFloat()
        }
    }
}
