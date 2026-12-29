package com.fsck.k9.ui.tag

import android.content.res.Resources
import android.text.SpannableStringBuilder
import android.text.Spanned

/**
 * Creates text that shows each tag as its name on a chip in the tag's color, followed by a space. Returns empty text if
 * there are no tags.
 */
internal fun List<MessageTag>.toChipsText(resources: Resources): CharSequence {
    val builder = SpannableStringBuilder()
    for (tag in this) {
        val start = builder.length
        builder.append(resources.getString(tag.nameResId))
        builder.setSpan(TagChipSpan(tag.color), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.append(' ')
    }

    return builder
}
