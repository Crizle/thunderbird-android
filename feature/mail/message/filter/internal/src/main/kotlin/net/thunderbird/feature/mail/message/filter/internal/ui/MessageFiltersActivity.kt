package net.thunderbird.feature.mail.message.filter.internal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import com.fsck.k9.ui.base.BaseActivity
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.message.filter.internal.R
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Effect
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Event
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf

internal class MessageFiltersActivity : BaseActivity() {
    private val themeProvider: FeatureThemeProvider by inject()
    private val viewModel: MessageFiltersViewModel by viewModel {
        val accountId = intent.getStringExtra(EXTRA_ACCOUNT_ID) ?: error("Missing account ID")
        parametersOf(AccountIdFactory.of(accountId))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val (state, dispatch) = viewModel.observe { effect ->
                when (effect) {
                    Effect.Close -> finish()
                    is Effect.ShowRunResult -> showRunResult(effect.matchCount)
                }
            }

            BackHandler(enabled = state.value.editedFilter != null) { dispatch(Event.BackClicked) }

            themeProvider.WithTheme {
                MessageFiltersScreen(state = state.value, onEvent = dispatch)
            }
        }
    }

    private fun showRunResult(matchCount: Int) {
        val text = resources.getQuantityString(R.plurals.message_filter_run_result, matchCount, matchCount)
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val EXTRA_ACCOUNT_ID = "accountId"

        fun launch(context: Context, accountId: AccountId) {
            val intent = Intent(context, MessageFiltersActivity::class.java)
                .putExtra(EXTRA_ACCOUNT_ID, accountId.toString())
            context.startActivity(intent)
        }
    }
}
