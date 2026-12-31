package com.fsck.k9.job

/**
 * Makes sure [DeferredMailWorker] runs at a later time, even if the app isn't running by then.
 */
interface DeferredWorkScheduler {
    /**
     * @param time When to run, in milliseconds since the epoch. Android decides on the exact time, and can delay the
     *   work by several minutes when the device is idle.
     */
    fun schedule(work: DeferredWork, time: Long)
}

enum class DeferredWork(val requiresNetwork: Boolean) {
    SEND_MESSAGES(requiresNetwork = true),
    RETURN_SNOOZED_MESSAGES(requiresNetwork = false),
}
