package com.fsck.k9.ui.defer

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import com.fsck.k9.ui.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.koin.android.ext.android.inject

private const val ARG_REQUEST_KEY = "requestKey"
private const val ARG_TITLE = "title"
private const val ARG_DATE = "date"

/**
 * Asks for the time at which a message should be sent or displayed again.
 *
 * The time is delivered as a fragment result with the request key that was passed to [show].
 */
class DeferDialogFragment : DialogFragment() {
    private val deferTimes: DeferTimes by inject()
    private val formatter: DeferTimeFormatter by inject()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val suggestions = deferTimes.getSuggestions()
        val items = suggestions.map { "${getString(it.nameResId)}\n${formatter.format(it.time)}" } +
            getString(R.string.defer_pick_date_and_time)

        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(requireArguments().getInt(ARG_TITLE))
            .setItems(items.toTypedArray()) { _, index ->
                val suggestion = suggestions.getOrNull(index)
                if (suggestion != null) {
                    deliverResult(suggestion.time)
                } else {
                    DatePickerFragment().withArguments(requireArguments()).show(parentFragmentManager, null)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
    }

    companion object {
        private const val RESULT_TIME = "time"

        @JvmStatic
        fun show(fragmentManager: FragmentManager, requestKey: String, @StringRes titleResId: Int) {
            DeferDialogFragment()
                .withArguments(bundleOf(ARG_REQUEST_KEY to requestKey, ARG_TITLE to titleResId))
                .show(fragmentManager, null)
        }

        @JvmStatic
        fun getTime(result: Bundle): Long = result.getLong(RESULT_TIME)

        private fun DialogFragment.deliverResult(time: Long) {
            val requestKey = checkNotNull(requireArguments().getString(ARG_REQUEST_KEY))
            parentFragmentManager.setFragmentResult(requestKey, bundleOf(RESULT_TIME to time))
        }
    }

    class DatePickerFragment : DialogFragment() {
        private val deferTimes: DeferTimes by inject()

        override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
            val today = deferTimes.getToday()

            return DatePickerDialog(
                requireContext(),
                { _, year, month, day ->
                    val date = LocalDate(year, month + 1, day)
                    TimePickerFragment()
                        .withArguments(Bundle(requireArguments()).apply { putString(ARG_DATE, date.toString()) })
                        .show(parentFragmentManager, null)
                },
                today.year,
                today.month.ordinal,
                today.day,
            ).apply {
                datePicker.minDate = today.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()
            }
        }
    }

    class TimePickerFragment : DialogFragment() {
        private val deferTimes: DeferTimes by inject()

        override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
            val date = LocalDate.parse(checkNotNull(requireArguments().getString(ARG_DATE)))

            return TimePickerDialog(
                requireContext(),
                { _, hour, minute ->
                    val time = deferTimes.getCustomTime(date, hour, minute)
                    if (time != null) {
                        deliverResult(time)
                    } else {
                        Toast.makeText(requireContext(), R.string.defer_time_in_the_past, Toast.LENGTH_LONG).show()
                    }
                },
                INITIAL_HOUR,
                0,
                DateFormat.is24HourFormat(requireContext()),
            )
        }

        private companion object {
            const val INITIAL_HOUR = 9
        }
    }
}

private fun <T : DialogFragment> T.withArguments(arguments: Bundle): T = apply { this.arguments = arguments }
