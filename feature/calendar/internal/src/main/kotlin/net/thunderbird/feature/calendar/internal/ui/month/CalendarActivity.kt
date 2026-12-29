package net.thunderbird.feature.calendar.internal.ui.month

import android.Manifest.permission.READ_CALENDAR
import android.Manifest.permission.WRITE_CALENDAR
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.fsck.k9.ui.base.BaseActivity
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.calendar.internal.ui.event.EventActivity
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Effect
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Event
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

internal class CalendarActivity : BaseActivity() {
    private val themeProvider: FeatureThemeProvider by inject()
    private val viewModel: CalendarViewModel by viewModel()

    private var canAskForPermission by mutableStateOf(true)
    private val permissionLauncher = registerForActivityResult(RequestMultiplePermissions()) {
        // Android stops showing its dialog after the user has declined it twice
        canAskForPermission = PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val (state, dispatch) = viewModel.observe { effect ->
                when (effect) {
                    Effect.Close -> finish()
                    is Effect.AddEvent -> EventActivity.launchNew(this, effect.day)
                    is Effect.OpenEvent -> EventActivity.launch(this, effect.occurrence)
                }
            }

            themeProvider.WithTheme {
                CalendarScreen(
                    state = state.value,
                    canAskForPermission = canAskForPermission,
                    onPermissionClick = ::requestPermission,
                    onEvent = dispatch,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.event(Event.Resumed(hasPermission = hasCalendarPermission(this)))
    }

    private fun requestPermission() {
        if (canAskForPermission) {
            permissionLauncher.launch(PERMISSIONS)
        } else {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
        }
    }

    companion object {
        private val PERMISSIONS = arrayOf(READ_CALENDAR, WRITE_CALENDAR)

        fun hasCalendarPermission(context: Context): Boolean = PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

        fun launch(context: Context) {
            context.startActivity(Intent(context, CalendarActivity::class.java))
        }
    }
}
