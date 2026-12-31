package com.fsck.k9.mailstore

data class OutboxState(
    val sendState: SendState,
    val numberOfSendAttempts: Int,
    val sendError: String?,
    val sendErrorTimestamp: Long,
) {
    /**
     * The time at which to send the message, or `null` if it can be sent right away.
     *
     * There can't be an error before the first attempt to send a message, so both times share a database column.
     */
    val scheduledSendTime: Long?
        get() = sendErrorTimestamp.takeIf { sendState == SendState.SCHEDULED }

    fun isReadyToSend(now: Long): Boolean {
        return sendState == SendState.READY || scheduledSendTime.let { it != null && it <= now }
    }
}
