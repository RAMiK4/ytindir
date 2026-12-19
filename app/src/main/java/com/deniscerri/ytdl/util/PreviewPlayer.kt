package com.deniscerri.ytdl.util

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerView
import com.deniscerri.ytdl.R

/**
 * YTindir: the result card's preview player, handed to the full screen screen and back, and the full
 * screen's own settings panel (speed, audio track) drawn inside the player in the app's glass style.
 */
object PreviewPlayer {
    /** the player the full screen screen shows; the card takes it back when it returns */
    var player: Player? = null

    /** YTindir: the full screen player's settings: speed, and the audio track when there is more than one */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun showSettings(playerView: PlayerView, player: Player) {
        val tag = "ytindir_player_settings"
        playerView.findViewWithTag<View>(tag)?.let { playerView.removeView(it); return }
        val context = playerView.context
        val resources = context.resources
        fun getString(id: Int) = context.getString(id)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val scrim = FrameLayout(context).apply {
            this.tag = tag
            isClickable = true
        }
        fun close() {
            playerView.removeView(scrim)
            playerView.controllerShowTimeoutMs = 3000
            playerView.showController()
        }
        scrim.setOnClickListener { close() }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = ContextCompat.getDrawable(context, R.drawable.bg_player_panel)
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        fun label(text: String) = TextView(context).apply {
            this.text = text
            setTextColor(0xB3FFFFFF.toInt())
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.06f
            isAllCaps = true
        }
        fun option(text: String, selected: Boolean, pick: () -> Unit) = TextView(context).apply {
            this.text = text
            isSelected = selected
            background = ContextCompat.getDrawable(context, R.drawable.bg_player_option)
            setTextColor(ContextCompat.getColorStateList(context, R.color.player_option_text))
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener {
                pick()
                close()
            }
        }

        // speed
        panel.addView(label(getString(R.string.exo_controls_playback_speed)))
        val speedNames = resources.getStringArray(R.array.exo_controls_playback_speeds)
        val speeds = floatArrayOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val speedRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val current = player.playbackParameters.speed
        speeds.forEachIndexed { index, speed ->
            val name = speedNames.getOrNull(index) ?: "${speed}x"
            speedRow.addView(option(name, kotlin.math.abs(current - speed) < 0.01f) { player.setPlaybackSpeed(speed) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(6) })
        }
        panel.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(speedRow)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) })

        // audio tracks (a dubbed video's languages)
        val names = DefaultTrackNameProvider(resources)
        val audio = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it }
        }
        if (audio.size > 1) {
            panel.addView(label(getString(R.string.exo_track_selection_title_audio)),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(14) })
            val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            audio.forEach { (group, index) ->
                list.addView(option(names.getTrackName(group.getTrackFormat(index)), group.isTrackSelected(index)) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                        .build()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(6) })
            }
            panel.addView(ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                addView(list)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(8) })
        }

        scrim.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(dp(12), dp(12), dp(12), dp(56))
        })
        playerView.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT))
        // the controls stay while the panel is open
        playerView.controllerShowTimeoutMs = 0
        playerView.showController()
    }
}
