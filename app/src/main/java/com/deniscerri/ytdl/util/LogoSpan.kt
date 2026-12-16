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
 * then "YT" in Oswald SemiBold with the icon's gradient (and a soft glow in the dark theme), and "indir" in
 * Oswald Regular in the text's own colour. The size is the text's size, so the same span fits a toolbar and a header.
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

    override fun getSize(paint: Paint, text: CharSequence?, s: Int, e: Int, fm: Paint.FontMetricsInt?): Int {
        val yt = paintFor(paint, strong)
        val rest = paintFor(paint, regular)
        if (fm != null) {
            val m = yt.fontMetricsInt
            fm.ascent = m.ascent; fm.descent = m.descent; fm.top = m.top; fm.bottom = m.bottom; fm.leading = m.leading
        }
        val cap = capHeight(yt)
        return (markWidth(cap) + yt.measureText("YT") + rest.measureText("indir") + cap * 0.12f).roundToInt()
    }

    override fun draw(canvas: Canvas, text: CharSequence?, s: Int, e: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val yt = paintFor(paint, strong)
        val cap = capHeight(yt)
        var left = x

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

    private companion object {
        const val MARK_W = 112f + 11f
        const val MARK_H = 132f + 11f
    }
}
