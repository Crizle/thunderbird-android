package net.thunderbird.feature.mail.message.filter

import android.content.Context
import net.thunderbird.feature.account.AccountId

/**
 * Opens the screen to manage the message filters of an account.
 */
fun interface MessageFilterLauncher {
    fun launch(context: Context, accountId: AccountId)
}
