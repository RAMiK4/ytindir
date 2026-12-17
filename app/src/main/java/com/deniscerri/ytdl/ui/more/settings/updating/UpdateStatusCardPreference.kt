package com.deniscerri.ytdl.ui.more.settings.updating

import android.content.Context
import android.content.res.ColorStateList
import android.text.format.DateUtils
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.ui.more.settings.NonSearchablePreference
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.CircularProgressIndicator

class UpdateStatusCardPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : Preference(context, attrs), NonSearchablePreference {

    /**
     * UP_TO_DATE (green) is also the resting state when auto updates are on,
     * UNKNOWN (grey) when they are off and nothing was checked yet
     */
    enum class Status { UNKNOWN, CHECKING, UP_TO_DATE, UPDATE_AVAILABLE, ERROR }

    var status: Status = Status.UNKNOWN
        set(value) { field = value; notifyChanged() }

    var version: String? = null
        set(value) { field = value; notifyChanged() }

    /** The version an update would move to. Only shown while [status] is UPDATE_AVAILABLE */
    var latestVersion: String? = null
        set(value) { field = value; notifyChanged() }

    /** Line under the version, e.g. the architecture and channel */
    var subtitle: String? = null
        set(value) { field = value; notifyChanged() }

    /** Last line, normally when it was last checked. CHECKING, ERROR and UPDATE_AVAILABLE show their status instead */
    var detail: String? = null
        set(value) { field = value; notifyChanged() }

    var buttonText: String? = null
        set(value) { field = value; notifyChanged() }

    var showButton: Boolean = true
        set(value) { field = value; notifyChanged() }

    var onButtonClick: (() -> Unit)? = null

    companion object {
        /** "Checked 5 minutes ago". [lastCheck] is epoch millis, 0 when never checked */
        fun buildDetail(context: Context, lastCheck: Long): String {
            val now = System.currentTimeMillis()
            return when {
                lastCheck <= 0L -> context.getString(R.string.update_not_checked_yet)
                now - lastCheck < DateUtils.MINUTE_IN_MILLIS -> context.getString(R.string.update_checked_just_now)
                else -> context.getString(
                    R.string.update_checked_ago,
                    DateUtils.getRelativeTimeSpanString(lastCheck, now, DateUtils.MINUTE_IN_MILLIS)
                )
            }
        }
    }

    init {
        layoutResource = R.layout.preference_update_status_card
        isSelectable = false
        isPersistent = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.isDividerAllowedAbove = false
        holder.isDividerAllowedBelow = false

        val card = holder.findViewById(R.id.status_card) as MaterialCardView
        val iconBg = holder.findViewById(R.id.status_icon_bg)
        val icon = holder.findViewById(R.id.status_icon) as ImageView
        val progress = holder.findViewById(R.id.status_progress) as CircularProgressIndicator
        val titleText = holder.findViewById(R.id.status_title) as TextView
        val versionText = holder.findViewById(R.id.status_version) as TextView
        val subtitleText = holder.findViewById(R.id.status_subtitle) as TextView
        val button = holder.findViewById(R.id.status_button) as MaterialButton

        // YTindir Modern: a neutral card (the 12% grey, 88% in the light theme) with the accent only on the
        // status icon and the button, instead of a green card of its own
        val modern = com.deniscerri.ytdl.util.ThemeUtil.isModern(context) && status != Status.ERROR
        val (containerColor, onContainerColor) = when {
            modern -> Pair(
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurfaceContainerHigh),
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnSurface)
            )
            status == Status.UP_TO_DATE -> Pair(
                MaterialColors.harmonizeWithPrimary(context, context.getColor(R.color.update_status_ok_container)),
                MaterialColors.harmonizeWithPrimary(context, context.getColor(R.color.update_status_on_ok_container))
            )
            status == Status.UPDATE_AVAILABLE -> Pair(
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorPrimaryContainer),
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnPrimaryContainer)
            )
            status == Status.ERROR -> Pair(
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorErrorContainer),
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnErrorContainer)
            )
            else -> Pair(
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurfaceVariant),
                MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnSurfaceVariant)
            )
        }
        val accent = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary)
        val onAccent = MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnPrimary)
        val markColor = if (modern && status != Status.UNKNOWN) accent else onContainerColor

        card.setCardBackgroundColor(containerColor)
        titleText.setTextColor(onContainerColor)
        versionText.setTextColor(onContainerColor)
        subtitleText.setTextColor(
            if (modern) MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnSurfaceVariant)
            else onContainerColor)
        icon.imageTintList = ColorStateList.valueOf(markColor)
        iconBg?.backgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(markColor, 0x26))
        progress.setIndicatorColor(markColor)

        val isChecking = status == Status.CHECKING
        progress.isVisible = isChecking
        icon.isVisible = !isChecking
        icon.setImageResource(
            when (status) {
                Status.UP_TO_DATE -> R.drawable.ic_check
                Status.UPDATE_AVAILABLE -> R.drawable.ic_update
                Status.UNKNOWN -> R.drawable.ic_info
                else -> R.drawable.baseline_error_24
            }
        )

        titleText.text = when (status) {
            Status.CHECKING -> context.getString(R.string.checking_for_updates)
            Status.ERROR -> context.getString(R.string.update_check_failed)
            Status.UPDATE_AVAILABLE -> context.getString(R.string.update_available)
            Status.UP_TO_DATE -> context.getString(R.string.update_status_up_to_date)
            Status.UNKNOWN -> context.getString(R.string.update_status_installed)
        }

        val v = version
        val latest = latestVersion
        versionText.text = when {
            v.isNullOrBlank() -> context.getString(R.string.loading)
            status == Status.UPDATE_AVAILABLE && !latest.isNullOrBlank() -> context.getString(R.string.version_update_available, v, latest)
            else -> v
        }

        // channel and last check on one line: "arm64 · Stable · Checked just now"
        val meta = listOfNotNull(
            subtitle?.takeIf { it.isNotBlank() },
            detail?.takeIf { it.isNotBlank() && status != Status.CHECKING && status != Status.ERROR }
        ).joinToString(" · ")
        subtitleText.text = meta
        subtitleText.isVisible = meta.isNotBlank()

        button.isVisible = showButton
        button.isEnabled = !isChecking
        button.alpha = if (isChecking) 0.5f else 1f
        button.text = buttonText ?: context.getString(R.string.check_now)
        val (buttonBg, buttonFg) = if (modern) accent to onAccent else onContainerColor to containerColor
        button.backgroundTintList = ColorStateList.valueOf(buttonBg)
        button.setTextColor(buttonFg)
        button.iconTint = ColorStateList.valueOf(buttonFg)
        button.setOnClickListener { onButtonClick?.invoke() }
    }
}
