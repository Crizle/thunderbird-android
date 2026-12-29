package net.thunderbird.feature.calendar.internal

import android.content.Context
import java.time.ZonedDateTime
import net.thunderbird.feature.calendar.CalendarLauncher
import net.thunderbird.feature.calendar.internal.data.AndroidCalendarRepository
import net.thunderbird.feature.calendar.internal.data.CalendarVisibilityStore
import net.thunderbird.feature.calendar.internal.domain.CalendarRepository
import net.thunderbird.feature.calendar.internal.domain.CurrentTime
import net.thunderbird.feature.calendar.internal.ui.event.EventArguments
import net.thunderbird.feature.calendar.internal.ui.event.EventViewModel
import net.thunderbird.feature.calendar.internal.ui.month.CalendarActivity
import net.thunderbird.feature.calendar.internal.ui.month.CalendarViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val calendarDiModule = module {
    single<CalendarLauncher> { CalendarLauncher(CalendarActivity::launch) }

    single<CurrentTime> { CurrentTime { ZonedDateTime.now() } }
    single<CalendarRepository> {
        AndroidCalendarRepository(
            contentResolver = get<Context>().contentResolver,
            visibilityStore = CalendarVisibilityStore(context = get()),
            currentTime = get(),
        )
    }

    viewModel { CalendarViewModel(repository = get(), currentTime = get()) }
    viewModel { (arguments: EventArguments) ->
        EventViewModel(arguments = arguments, repository = get(), currentTime = get())
    }
}
