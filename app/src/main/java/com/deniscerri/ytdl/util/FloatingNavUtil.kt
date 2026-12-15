package com.deniscerri.ytdl.util

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.deniscerri.ytdl.R
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.squareup.picasso.Callback
import com.squareup.picasso.Picasso
import jp.wasabeef.picasso.transformations.BlurTransformation

/**
 * YTindir UI helpers.
 *
 * The bottom navigation floats over the screen content. Every screen shown in the main
 * activity gets extra bottom space on its scrolling list and on its bottom-anchored
 * buttons, so nothing ends up hidden behind the navigation.
 */
object FloatingNavUtil {

    fun register(activity: FragmentActivity) {
        activity.findViewById<View>(R.id.bottomNavigationView)?.let { nav ->
            if (nav is BottomNavigationView) {
                applyStyle(nav)
                // keep labels and the press ripple inside the rounded pill
                nav.clipToOutline = true
                // YTindir: frosted glass over the screen content (Android 12+)
                activity.findViewById<View>(R.id.frame_layout)?.let { GlassNavBackground.install(nav, it) }
                // the nav floats above the system bar; don't let it grow by the system inset
                ViewCompat.setOnApplyWindowInsetsListener(nav) { _, insets -> insets }
            }
        }
        activity.supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                    v.post { runCatching { applyTo(activity, v) } }
                }
            },
            true
        )
    }

    /** Settings → General: "Minimal navigation bar" (icons only, smaller) instead of the labelled one */
    const val MINIMAL_PREF = "nav_minimal"

    fun isMinimal(context: android.content.Context) =
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).getBoolean(MINIMAL_PREF, false)

    /** The bar's corners, and those of the pad behind the chosen item: 30% of their height round */
    const val CORNER_FRACTION = 0.30f

    /**
     * The floating nav's two looks, both a glass bar with 30% round corners, only as wide as its
     * items need, the chosen item on a soft colourless frost with the same corners:
     * - labelled: icons with their names close under them, the frost behind both
     * - minimal: icons only, a thinner bar, the frost filling the middle of the item's place
     */
    fun applyStyle(nav: BottomNavigationView) {
        val context = nav.context
        val minimal = isMinimal(context)
        NavbarUtil.init(context)
        val count = NavbarUtil.getNavBarItems(context).count { it.isVisible }.coerceAtLeast(1)
        (nav.layoutParams as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams)?.let { lp ->
            lp.height = dp(context, if (minimal) 52 else 58)
            lp.matchConstraintMaxWidth = dp(context, (if (minimal) 72 else 84) * count + 16)
            nav.layoutParams = lp
        }
        nav.setPadding(dp(context, 8), 0, dp(context, 8), 0)
        // Android 11 and older (no glass): the plain background gets the same corners
        (nav.background as? android.graphics.drawable.GradientDrawable)?.let { bg ->
            bg.mutate()
            bg.cornerRadius = dp(context, if (minimal) 52 else 58) * CORNER_FRACTION
        }
        val onSurface = MaterialColors.getColor(nav, com.google.android.material.R.attr.colorOnSurface)
        // a light frost on the glass, not a coloured capsule
        val frost = ColorUtils.setAlphaComponent(onSurface, 0x24)
        if (minimal) {
            nav.isItemActiveIndicatorEnabled = true
            nav.itemBackground = null
            nav.labelVisibilityMode = com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_UNLABELED
            nav.itemIconSize = dp(context, 24)
            // without a label the icon sits in the middle only without a top padding
            nav.setItemPaddingTop(0)
            nav.setItemPaddingBottom(0)
            nav.itemActiveIndicatorWidth = dp(context, 64)
            nav.itemActiveIndicatorHeight = dp(context, 38)
            nav.itemActiveIndicatorShapeAppearance = com.google.android.material.shape.ShapeAppearanceModel.builder()
                .setAllCornerSizes(dp(context, 38) * CORNER_FRACTION)
                .build()
            nav.itemActiveIndicatorColor = ColorStateList.valueOf(frost)
            nav.itemIconTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(onSurface, ColorUtils.setAlphaComponent(onSurface, 0x99)))
        } else {
            nav.itemIconSize = dp(context, 22)
            // icon and name close together in the middle of the bar
            nav.setItemPaddingTop(dp(context, 9))
            nav.setItemPaddingBottom(dp(context, 9))
            // the frost behind the icon and its name together (Material's indicator only covers the icon)
            nav.isItemActiveIndicatorEnabled = false
            val padHeight = dp(context, 58 - 2 * 5)
            val pad = android.graphics.drawable.GradientDrawable().apply {
                setColor(frost)
                cornerRadius = padHeight * CORNER_FRACTION
            }
            nav.itemBackground = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_checked),
                    android.graphics.drawable.InsetDrawable(pad, dp(context, 3), dp(context, 5), dp(context, 3), dp(context, 5)))
                addState(intArrayOf(), android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            }
        }
    }

    private fun applyTo(activity: FragmentActivity, root: View) {
        // only screens inside the main window, not bottom sheets or dialogs
        if (!root.isAttachedToWindow || root.rootView !== activity.window.decorView) return
        val nav = activity.findViewById<View>(R.id.bottomNavigationView)
        if (nav !is BottomNavigationView) return

        val margin = (nav.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        val space = if (nav.height > 0) nav.height + margin + dp(activity, 8) else dp(activity, 104)

        padScrollables(root, space)
        liftBottomViews(root, space)
    }

    private fun padScrollables(view: View, space: Int) {
        when (view) {
            is ViewPager2 -> return // its pages are fragments of their own
            is RecyclerView -> {
                val vertical = when (val lm = view.layoutManager) {
                    is LinearLayoutManager -> lm.orientation == RecyclerView.VERTICAL
                    is StaggeredGridLayoutManager -> lm.orientation == RecyclerView.VERTICAL
                    else -> false
                }
                if (vertical) addBottomPadding(view, space)
                return
            }
            is NestedScrollView, is ScrollView -> {
                addBottomPadding(view, space)
                return
            }
            is ViewGroup -> for (i in 0 until view.childCount) padScrollables(view.getChildAt(i), space)
        }
    }

    private fun addBottomPadding(view: View, space: Int) {
        if (view.getTag(R.id.ytindr_nav_padded) == true) return
        view.setTag(R.id.ytindr_nav_padded, true)
        (view as? ViewGroup)?.clipToPadding = false
        view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom + space)
    }

    /** Floating buttons and other views pinned to the bottom of the screen. */
    private fun liftBottomViews(root: View, space: Int) {
        val group = root as? ViewGroup ?: return
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            val gravity = when (val lp = child.layoutParams) {
                is CoordinatorLayout.LayoutParams -> lp.gravity
                is FrameLayout.LayoutParams -> lp.gravity
                else -> Gravity.NO_GRAVITY
            }
            if (gravity == Gravity.NO_GRAVITY || (gravity and Gravity.VERTICAL_GRAVITY_MASK) != Gravity.BOTTOM) continue
            if (child.getTag(R.id.ytindr_nav_padded) == true) continue
            child.setTag(R.id.ytindr_nav_padded, true)
            (child.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
                it.bottomMargin += space
                child.layoutParams = it
            }
        }
    }

    /**
     * Download card (glass): the sheet in the card's own colour (#0F0F0F, white in the light theme) with
     * rounder top corners, and its content clipped to them, so the blurred cover glowing behind the top of
     * the card keeps the corners.
     */
    fun styleGlassSheet(sheet: View?, content: View) {
        val context = content.context
        val radius = dp(context, 28).toFloat()
        val color = androidx.core.content.ContextCompat.getColor(context, R.color.glass_sheet_bg)
        runCatching {
            sheet?.let {
                val bg = it.background as? MaterialShapeDrawable
                if (bg != null) {
                    bg.shapeAppearanceModel = bg.shapeAppearanceModel.toBuilder()
                        .setTopLeftCorner(CornerFamily.ROUNDED, radius)
                        .setTopRightCorner(CornerFamily.ROUNDED, radius)
                        .build()
                    bg.fillColor = ColorStateList.valueOf(color)
                    bg.elevation = 0f
                } else {
                    it.backgroundTintList = ColorStateList.valueOf(color)
                }
            }
        }
        content.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                // only the top corners: the bottom one is below the view
                outline.setRoundRect(0, 0, view.width, view.height + radius.toInt(), radius)
            }
        }
        content.clipToOutline = true
    }

    /**
     * Download card (glass): the video's cover, small and heavily blurred, fading in behind the top of the
     * card; a scrim over it fades it into the card's colour.
     */
    fun loadGlassAmbient(image: ImageView, imageUrl: String) {
        if (imageUrl.isBlank()) {
            image.animate().alpha(0f).setDuration(200).start()
            return
        }
        if (image.tag == imageUrl) return
        image.tag = imageUrl
        val context = image.context
        val dark = !MaterialColors.isColorLight(androidx.core.content.ContextCompat.getColor(context, R.color.glass_sheet_bg))
        runCatching {
            val request = Picasso.get().load(imageUrl).resize(240, 0).onlyScaleDown()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                image.setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP))
            } else {
                request.transform(BlurTransformation(context, 25, 3))
            }
            request.into(image, object : Callback {
                override fun onSuccess() {
                    image.animate().alpha(if (dark) 0.9f else 0.75f).setDuration(260).start()
                }
                override fun onError(e: Exception?) {
                    image.tag = null
                }
            })
        }
    }

    /**
     * Creating the first WebView of the process resets the resources' configuration
     * (day/night and locale) to the system's, so screens inflated afterwards pick up the
     * wrong theme colours. Create a throwaway WebView once and put the configuration back.
     */
    @Suppress("DEPRECATION")
    fun prewarmWebView(activity: android.app.Activity) {
        if (webViewWarmed) return
        val res = activity.resources
        val appRes = activity.applicationContext.resources
        val saved = android.content.res.Configuration(res.configuration)
        val savedApp = android.content.res.Configuration(appRes.configuration)
        runCatching { android.webkit.WebView(activity).destroy() }
        runCatching {
            res.updateConfiguration(saved, res.displayMetrics)
            appRes.updateConfiguration(savedApp, appRes.displayMetrics)
        }
        webViewWarmed = true
    }

    private var webViewWarmed = false

    /**
     * YTindir: a WebView (the log screen, the cookies browser) can put the app's resources back on
     * the system's light/dark mode while it loads, even after [prewarmWebView]; with the app set to
     * Dark on a light phone the next screens then come out half light. This puts the app's own
     * mode back, and is called whenever a WebView screen loads a page, resumes or closes.
     */
    fun restoreNightMode(activity: android.app.Activity?) {
        activity ?: return
        val night = when (androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode()) {
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES -> android.content.res.Configuration.UI_MODE_NIGHT_YES
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO -> android.content.res.Configuration.UI_MODE_NIGHT_NO
            else -> return
        }
        runCatching {
            listOf(activity.resources, activity.applicationContext.resources).forEach { r ->
                val mask = android.content.res.Configuration.UI_MODE_NIGHT_MASK
                if (r.configuration.uiMode and mask != night) {
                    val c = android.content.res.Configuration(r.configuration)
                    c.uiMode = (c.uiMode and mask.inv()) or night
                    @Suppress("DEPRECATION")
                    r.updateConfiguration(c, r.displayMetrics)
                }
            }
        }
    }

    /**
     * Text fields inside the download card's pager: a sideways drag moves the text
     * instead of switching between the Audio and Video pages.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun keepHorizontalDrag(view: View?) {
        view ?: return
        var startX = 0f
        var startY = 0f
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.x; startY = e.y
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = kotlin.math.abs(e.x - startX)
                    val dy = kotlin.math.abs(e.y - startY)
                    // a mostly vertical drag still scrolls the card
                    if (dy > dx * 1.5f && dy > 12f) v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
    }

    private fun dp(context: android.content.Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()
}
