package com.fsck.k9.ui.tag

import androidx.annotation.ColorInt
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import com.fsck.k9.ui.R
import net.thunderbird.core.common.mail.Flag

/**
 * The standard message tags with the names and colors of the desktop client.
 */
enum class MessageTag(
    val flag: Flag,
    @param:IdRes val menuItemId: Int,
    @param:StringRes val nameResId: Int,
    @param:ColorInt val backgroundColor: Int,
    @param:ColorInt val textColor: Int,
) {
    IMPORTANT(Flag.LABEL_1, R.id.tag_important, R.string.message_tag_important, 0xFFFF0000.toInt(), COLOR_WHITE),
    WORK(Flag.LABEL_2, R.id.tag_work, R.string.message_tag_work, 0xFFFF9900.toInt(), COLOR_BLACK),
    PERSONAL(Flag.LABEL_3, R.id.tag_personal, R.string.message_tag_personal, 0xFF009900.toInt(), COLOR_WHITE),
    TO_DO(Flag.LABEL_4, R.id.tag_to_do, R.string.message_tag_to_do, 0xFF3333FF.toInt(), COLOR_WHITE),
    LATER(Flag.LABEL_5, R.id.tag_later, R.string.message_tag_later, 0xFF993399.toInt(), COLOR_WHITE),
    ;

    companion object {
        fun fromFlags(flags: Set<Flag>): List<MessageTag> = entries.filter { it.flag in flags }

        fun fromMenuItemId(@IdRes menuItemId: Int): MessageTag? = entries.firstOrNull { it.menuItemId == menuItemId }
    }
}

private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
private const val COLOR_BLACK = 0xFF000000.toInt()
