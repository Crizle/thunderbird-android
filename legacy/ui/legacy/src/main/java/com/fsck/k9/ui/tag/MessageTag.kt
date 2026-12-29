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
    @param:ColorInt val color: Int,
) {
    IMPORTANT(Flag.LABEL_1, R.id.tag_important, R.string.message_tag_important, 0xFFFF0000.toInt()),
    WORK(Flag.LABEL_2, R.id.tag_work, R.string.message_tag_work, 0xFFFF9900.toInt()),
    PERSONAL(Flag.LABEL_3, R.id.tag_personal, R.string.message_tag_personal, 0xFF009900.toInt()),
    TO_DO(Flag.LABEL_4, R.id.tag_to_do, R.string.message_tag_to_do, 0xFF3333FF.toInt()),
    LATER(Flag.LABEL_5, R.id.tag_later, R.string.message_tag_later, 0xFF993399.toInt()),
    ;

    companion object {
        fun fromFlags(flags: Set<Flag>): List<MessageTag> = entries.filter { it.flag in flags }

        fun fromMenuItemId(@IdRes menuItemId: Int): MessageTag? = entries.firstOrNull { it.menuItemId == menuItemId }
    }
}
