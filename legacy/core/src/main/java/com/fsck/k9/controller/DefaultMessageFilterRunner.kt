package com.fsck.k9.controller

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.filter.MessageFilterRunner

private const val TAG = "DefaultMessageFilterRunner"

internal class DefaultMessageFilterRunner(
    private val messagingController: MessagingController,
    private val logger: Logger,
) : MessageFilterRunner {
    override suspend fun runOnInbox(accountId: AccountId): Int {
        return suspendCancellableCoroutine { continuation ->
            messagingController.putBackground("runMessageFilters", null) {
                val result = runCatching { messagingController.applyMessageFiltersToInbox(accountId) }
                    .onFailure { logger.error(tag = TAG, throwable = it) { "Couldn't run message filters" } }
                continuation.resume(result.getOrDefault(0))
            }
        }
    }
}
