package com.fsck.k9.ui.messagelist

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.HorizontalScrollView
import com.fsck.k9.ui.R
import com.fsck.k9.ui.tag.MessageTag
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * A row of filters above the message list.
 */
class QuickFilterBar(context: Context, attrs: AttributeSet?) : HorizontalScrollView(context, attrs) {
    private val chipGroup: ChipGroup
    private val filterChips: Map<QuickFilter, Chip>
    private val tagChips: Map<MessageTag, Chip>
    private var isUpdating = false

    var onQuickFiltersChanged: (QuickFilters) -> Unit = {}

    var quickFilters: QuickFilters
        get() = QuickFilters(
            filters = filterChips.filterValues { it.isChecked }.keys,
            tags = tagChips.filterValues { it.isChecked }.keys,
        )
        set(value) {
            isUpdating = true
            filterChips.forEach { (filter, chip) -> chip.isChecked = filter in value.filters }
            tagChips.forEach { (tag, chip) -> chip.isChecked = tag in value.tags }
            isUpdating = false
        }

    init {
        isHorizontalScrollBarEnabled = false
        inflate(context, R.layout.quick_filter_bar, this)
        chipGroup = findViewById(R.id.quick_filter_chips)
        filterChips = QuickFilter.entries.associateWith { addChip(it.nameResId) }
        tagChips = MessageTag.entries.associateWith { addChip(it.nameResId) }
    }

    private fun addChip(nameResId: Int): Chip {
        val chip = inflate(context, R.layout.quick_filter_chip, null) as Chip
        chip.id = View.generateViewId()
        chip.setText(nameResId)
        // The state is restored by the message list
        chip.isSaveEnabled = false
        chip.setOnCheckedChangeListener { _, _ ->
            if (!isUpdating) onQuickFiltersChanged(quickFilters)
        }
        chipGroup.addView(chip)

        return chip
    }
}
