package net.thunderbird.feature.calendar.internal.ui.event

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import com.fsck.k9.ui.base.BaseActivity
import java.time.LocalDate
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.domain.Occurrence
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Effect
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Event
import net.thunderbird.feature.calendar.internal.ui.month.CalendarActivity
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf

internal class EventActivity : BaseActivity() {
    private val themeProvider: FeatureThemeProvider by inject()
    private val viewModel: EventViewModel by viewModel { parametersOf(readArguments()) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!CalendarActivity.hasCalendarPermission(this)) {
            // Android restores this screen after the user has revoked the permission in the settings
            finish()
            return
        }

        setContent {
            val (state, dispatch) = viewModel.observe { effect ->
                when (effect) {
                    Effect.Close -> finish()
                    Effect.ShowError -> Toast.makeText(this, R.string.calendar_error, Toast.LENGTH_LONG).show()
                }
            }

            BackHandler(enabled = state.value.draft != null) { dispatch(Event.BackClicked) }

            themeProvider.WithTheme {
                EventScreen(state = state.value, onEvent = dispatch)
            }
        }
    }

    private fun readArguments(): EventArguments {
        return if (intent.hasExtra(EXTRA_EVENT_ID)) {
            EventArguments.Existing(
                eventId = intent.getLongExtra(EXTRA_EVENT_ID, 0),
                beginMillis = intent.getLongExtra(EXTRA_BEGIN, 0),
                endMillis = intent.getLongExtra(EXTRA_END, 0),
            )
        } else {
            EventArguments.New(LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DAY, 0)))
        }
    }

    companion object {
        private const val EXTRA_EVENT_ID = "eventId"
        private const val EXTRA_BEGIN = "begin"
        private const val EXTRA_END = "end"
        private const val EXTRA_DAY = "day"

        fun launch(context: Context, occurrence: Occurrence) {
            context.startActivity(
                Intent(context, EventActivity::class.java)
                    .putExtra(EXTRA_EVENT_ID, occurrence.eventId)
                    .putExtra(EXTRA_BEGIN, occurrence.beginMillis)
                    .putExtra(EXTRA_END, occurrence.endMillis),
            )
        }

        fun launchNew(context: Context, day: LocalDate) {
            context.startActivity(
                Intent(context, EventActivity::class.java).putExtra(EXTRA_DAY, day.toEpochDay()),
            )
        }
    }
}
