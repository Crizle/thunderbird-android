package com.fsck.k9.ui.tag

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import assertk.assertThat
import assertk.assertions.isGreaterThanOrEqualTo
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TagChipColorsTest {
    @Test
    fun `every tag is readable on light and dark surfaces`() {
        for (tag in MessageTag.entries) {
            for ((surface, surroundingText) in listOf(Color.WHITE to Color.BLACK, Color.BLACK to Color.WHITE)) {
                val colors = TagChipColors.create(tag.color, surroundingText)

                val background = ColorUtils.compositeColors(colors.background, surface)
                assertThat(ColorUtils.calculateContrast(colors.text, background), name = tag.name)
                    .isGreaterThanOrEqualTo(4.5)
            }
        }
    }
}
