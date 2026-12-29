package com.fsck.k9.ui.tag

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.style.ReplacementSpan
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

private const val TEXT_SIZE_RATIO = 0.86f
private const val HORIZONTAL_PADDING_RATIO = 0.5f
private const val VERTICAL_PADDING_RATIO = 0.16f
private const val CORNER_RATIO = 0.36f
private const val LIGHT_TINT_ALPHA = 0x24
private const val DARK_TINT_ALPHA = 0x59
private const val LIGHT_TEXT_THRESHOLD = 0.5
private const val MIN_TEXT_CONTRAST = 4.5
private const val TEXT_BLEND_STEP = 0.05f

/**
 * Draws a tag name on a rounded chip that is tinted with the tag's color.
 *
 * The surrounding text color tells whether the chip is shown on a light or on a dark surface.
 */
internal class TagChipSpan(@param:ColorInt private val tagColor: Int) : ReplacementSpan() {

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) {
            paint.getFontMetricsInt(fm)
        }
        val chipPaint = createTextPaint(paint)
        return (chipPaint.measureText(text, start, end) + 2 * paint.textSize * HORIZONTAL_PADDING_RATIO).roundToInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val colors = TagChipColors.create(tagColor, surroundingTextColor = paint.color)
        val chipPaint = createTextPaint(paint)
        val metrics = chipPaint.fontMetrics
        val padding = paint.textSize * HORIZONTAL_PADDING_RATIO
        val verticalPadding = paint.textSize * VERTICAL_PADDING_RATIO
        val corner = paint.textSize * CORNER_RATIO

        // Center the smaller chip text on the surrounding text
        val baseline = y - (paint.fontMetrics.run { -ascent - descent } - metrics.run { -ascent - descent }) / 2
        val width = chipPaint.measureText(text, start, end) + 2 * padding

        chipPaint.color = colors.background
        canvas.drawRoundRect(
            x,
            maxOf(baseline + metrics.ascent - verticalPadding / 2, top.toFloat()),
            x + width,
            minOf(baseline + metrics.descent + verticalPadding / 2, bottom.toFloat()),
            corner,
            corner,
            chipPaint,
        )
        chipPaint.color = colors.text
        canvas.drawText(text, start, end, x + padding, baseline, chipPaint)
    }

    private fun createTextPaint(paint: Paint) = Paint(paint).apply {
        isAntiAlias = true
        textSize = paint.textSize * TEXT_SIZE_RATIO
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}

internal data class TagChipColors(
    @param:ColorInt val background: Int,
    @param:ColorInt val text: Int,
) {
    companion object {
        fun create(@ColorInt tagColor: Int, @ColorInt surroundingTextColor: Int): TagChipColors {
            val isDark = ColorUtils.calculateLuminance(surroundingTextColor) > LIGHT_TEXT_THRESHOLD
            val surface = if (isDark) Color.BLACK else Color.WHITE
            val target = if (isDark) Color.WHITE else Color.BLACK
            val background = ColorUtils.setAlphaComponent(tagColor, if (isDark) DARK_TINT_ALPHA else LIGHT_TINT_ALPHA)
            val opaqueBackground = ColorUtils.compositeColors(background, surface)

            var ratio = 0f
            var text = tagColor
            while (ratio < 1f && ColorUtils.calculateContrast(text, opaqueBackground) < MIN_TEXT_CONTRAST) {
                ratio += TEXT_BLEND_STEP
                text = ColorUtils.blendARGB(tagColor, target, ratio.coerceAtMost(1f))
            }

            return TagChipColors(background, text)
        }
    }
}
