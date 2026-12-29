package com.fsck.k9.ui.tag

import android.content.res.Resources
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan

/**
 * Creates text that shows each tag as its name on the tag's color, followed by a space. Returns empty text if there are
 * no tags.
 */
internal fun List<MessageTag>.toChipsText(resources: Resources): CharSequence {
    val builder = SpannableStringBuilder()
    for (tag in this) {
        val start = builder.length
        builder.append('\u00A0').append(resources.getString(tag.nameResId)).append('\u00A0')
        val end = builder.length

        builder.setSpan(BackgroundColorSpan(tag.backgroundColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(ForegroundColorSpan(tag.textColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.append(' ')
    }

    return builder
}
