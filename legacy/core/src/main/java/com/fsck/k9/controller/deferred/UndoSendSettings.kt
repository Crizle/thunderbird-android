package com.fsck.k9.controller.deferred

import android.content.Context
import androidx.core.content.edit

/**
 * Stores for how long sending a message can be undone.
 */
interface UndoSendSettings {
    /** `0` to send messages right away. */
    var delaySeconds: Int
}

internal class SharedPreferencesUndoSendSettings(context: Context) : UndoSendSettings {
    private val preferences by lazy { context.getSharedPreferences("undo_send", Context.MODE_PRIVATE) }

    override var delaySeconds: Int
        get() = preferences.getInt(KEY_DELAY, DEFAULT_DELAY_SECONDS)
        set(value) = preferences.edit { putInt(KEY_DELAY, value) }

    private companion object {
        const val KEY_DELAY = "delay_seconds"
        const val DEFAULT_DELAY_SECONDS = 10
    }
}
