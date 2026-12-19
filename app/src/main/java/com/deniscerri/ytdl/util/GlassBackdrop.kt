package com.deniscerri.ytdl.util

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import com.deniscerri.ytdl.R
import com.google.android.material.color.MaterialColors
import com.squareup.picasso.Picasso
import com.squareup.picasso.Target
import jp.wasabeef.picasso.transformations.BlurTransformation

/**
 * YTindir: the glass download card's background, drawn in one piece: the card's colour, its round top
 * corners, the video's cover (small, blurred) glowing behind the top and a gradient that fades it into the
 * card's colour well before the glow ends.
 *
 * One drawable instead of a blurred image view under a scrim view: it is redrawn whole whenever the card
 * changes size (a tab, an option, the formats arriving), so no part of the glow can be left behind, cut
 * off or drawn outside the gradient (a RenderEffect blur draws past its view's edges).
 */
class GlassBackdrop(private val context: Context) : Drawable() {

    private val density = context.resources.displayMetrics.density
    private val glowHeight = 520 * density
    private val radius = 28 * density
    private val background = ContextCompat.getColor(context, R.color.glass_sheet_bg)
    private val scrimTop = ContextCompat.getColor(context, R.color.glass_scrim_top)
    private val scrimMid = ContextCompat.getColor(context, R.color.glass_scrim_mid)
    private val glowAlpha = if (MaterialColors.isColorLight(background)) 0.8f else 1f

    private val clip = Path()
    private val glowRect = RectF()
    private val src = Rect()
    // the blur greys the colours out: a little more colour gives the glass its glow back
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.6f) })
    }
    private val scrimPaint = Paint()
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background }

    private var cover: Bitmap? = null
    private var coverAlpha = 0f
    private var url: String? = null
    private var animator: ValueAnimator? = null

    // Picasso keeps its targets weakly: this one lives as long as the card's background
    private val target = object : Target {
        override fun onBitmapLoaded(bitmap: Bitmap, from: Picasso.LoadedFrom?) {
            showCover(bitmap, animate = true)
        }

        override fun onBitmapFailed(e: Exception?, errorDrawable: Drawable?) {
            url = null
        }

        override fun onPrepareLoad(placeHolderDrawable: Drawable?) {}
    }

    /** [bitmap] (already blurred) behind the card, faded in */
    fun showCover(bitmap: Bitmap, animate: Boolean) {
        cover = bitmap
        animator?.cancel()
        if (!animate) {
            coverAlpha = 1f
            invalidateSelf()
            return
        }
        animator = ValueAnimator.ofFloat(coverAlpha, 1f).apply {
            duration = 260
            addUpdateListener {
                coverAlpha = it.animatedValue as Float
                invalidateSelf()
            }
            start()
        }
    }

    /** the cover behind the card; nothing behind it for a link without one */
    fun load(imageUrl: String) {
        if (imageUrl == url) return
        url = imageUrl.ifBlank { null }
        if (imageUrl.isBlank()) {
            Picasso.get().cancelRequest(target)
            cover = null
            coverAlpha = 0f
            invalidateSelf()
            return
        }
        runCatching {
            Picasso.get().load(imageUrl)
                .resize(160, 0).onlyScaleDown()
                .transform(BlurTransformation(context, 25, 2))
                .into(target)
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        clip.reset()
        // only the top corners round: the card goes on below the screen's edge
        clip.addRoundRect(RectF(0f, 0f, w, h + radius), radius, radius, Path.Direction.CW)
        val glow = minOf(glowHeight, h)
        glowRect.set(0f, 0f, w, glow)
        scrimPaint.shader = LinearGradient(0f, 0f, 0f, glow,
            // the card's own colour well before the glow's end: no edge to see under the tabs
            intArrayOf(scrimTop, scrimMid, background, background), floatArrayOf(0f, 0.5f, 0.92f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val saved = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.clipPath(clip)
        canvas.drawPath(clip, backgroundPaint)
        val bitmap = cover
        if (bitmap != null && !bitmap.isRecycled && coverAlpha > 0f) {
            // the cover's middle, cropped to the glow's shape
            val scale = maxOf(glowRect.width() / bitmap.width, glowRect.height() / bitmap.height)
            val srcW = (glowRect.width() / scale).toInt().coerceIn(1, bitmap.width)
            val srcH = (glowRect.height() / scale).toInt().coerceIn(1, bitmap.height)
            val left = (bitmap.width - srcW) / 2
            val top = (bitmap.height - srcH) / 2
            src.set(left, top, left + srcW, top + srcH)
            bitmapPaint.alpha = (255 * glowAlpha * coverAlpha).toInt()
            canvas.drawBitmap(bitmap, src, glowRect, bitmapPaint)
            canvas.drawRect(glowRect, scrimPaint)
        }
        canvas.restoreToCount(saved)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
