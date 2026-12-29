package com.fsck.k9.ui.messagelist.item

import android.content.res.Resources.Theme
import android.util.TypedValue
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import com.fsck.k9.ui.R
import com.fsck.k9.ui.resolveColorAttribute
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

private const val CARD_ACTIVE_ACCENT_RATIO = 0.1f
private const val CARD_SELECTED_ACCENT_RATIO = 0.2f

data class MessageViewHolderColors(
    @get:ColorInt
    val active: Int,
    @get:ColorInt
    val activeBackground: Int,
    @get:ColorInt
    val selected: Int,
    @get:ColorInt
    val selectedBackground: Int,
    @get:ColorInt
    val regular: Int,
    @get:ColorInt
    val regularBackground: Int,
    @get:ColorInt
    val read: Int,
    @get:ColorInt
    val readBackground: Int,
    @get:ColorInt
    val unread: Int,
    @get:ColorInt
    val unreadBackground: Int,
    @get:ColorInt
    val previewText: Int,
    @get:ColorInt
    val previewActiveText: Int,
    @get:ColorInt
    val previewSelectedText: Int,
    @get:ColorInt
    val replied: Int,
    @get:ColorInt
    val forwarded: Int,
    @get:ColorInt
    val unreadDate: Int,
) {
    companion object Companion {
        fun resolveColors(theme: Theme): MessageViewHolderColors {
            return if (theme.isMessageListCardStyle()) resolveCardColors(theme) else resolveDefaultColors(theme)
        }

        private fun resolveCardColors(theme: Theme): MessageViewHolderColors {
            val text = theme.resolveColorAttribute(MaterialR.attr.colorOnSurface)
            val previewText = theme.resolveColorAttribute(MaterialR.attr.colorOnSurfaceVariant)
            val background = theme.resolveColorAttribute(MaterialR.attr.colorSurface)
            val accent = theme.resolveColorAttribute(AppCompatR.attr.colorPrimary)

            return MessageViewHolderColors(
                active = text,
                activeBackground = ColorUtils.blendARGB(background, accent, CARD_ACTIVE_ACCENT_RATIO),
                selected = text,
                selectedBackground = ColorUtils.blendARGB(background, accent, CARD_SELECTED_ACCENT_RATIO),
                regular = text,
                regularBackground = background,
                read = text,
                readBackground = theme.resolveColorAttribute(MaterialR.attr.colorSurfaceContainer),
                unread = text,
                unreadBackground = background,
                previewText = previewText,
                previewActiveText = previewText,
                previewSelectedText = previewText,
                replied = theme.resources.getColor(R.color.message_list_card_replied, theme),
                forwarded = theme.resources.getColor(R.color.message_list_card_forwarded, theme),
                unreadDate = accent,
            )
        }

        private fun resolveDefaultColors(theme: Theme): MessageViewHolderColors {
            val status = theme.resolveColorAttribute(MaterialR.attr.colorOnSurfaceVariant)

            return MessageViewHolderColors(
                active = theme.resolveColorAttribute(MaterialR.attr.colorOnSecondaryContainer),
                activeBackground = theme.resolveColorAttribute(MaterialR.attr.colorSecondaryContainer),
                selected = theme.resolveColorAttribute(MaterialR.attr.colorOnSurfaceVariant),
                selectedBackground = theme.resolveColorAttribute(MaterialR.attr.colorSurfaceVariant),
                regular = theme.resolveColorAttribute(MaterialR.attr.colorOnSurface),
                regularBackground = theme.resolveColorAttribute(MaterialR.attr.colorSurface),
                read = theme.resolveColorAttribute(MaterialR.attr.colorOutline),
                readBackground = theme.resolveColorAttribute(MaterialR.attr.colorSurfaceContainerHigh),
                unread = theme.resolveColorAttribute(MaterialR.attr.colorOnSurface),
                unreadBackground = theme.resolveColorAttribute(MaterialR.attr.colorSurface),
                previewText = theme.resolveColorAttribute(MaterialR.attr.colorOutline),
                previewActiveText = theme.resolveColorAttribute(MaterialR.attr.colorOnSecondary),
                previewSelectedText = theme.resolveColorAttribute(MaterialR.attr.colorOnSurfaceVariant),
                replied = status,
                forwarded = status,
                unreadDate = theme.resolveColorAttribute(MaterialR.attr.colorOnSurface),
            )
        }
    }
}

/**
 * Whether the theme asks for messages to look like the cards of the desktop client.
 */
internal fun Theme.isMessageListCardStyle(): Boolean {
    val typedValue = TypedValue()
    return resolveAttribute(R.attr.messageListCardStyle, typedValue, true) && typedValue.data != 0
}
