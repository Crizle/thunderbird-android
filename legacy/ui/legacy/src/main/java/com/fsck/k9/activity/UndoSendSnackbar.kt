package com.fsck.k9.activity

import android.view.View
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fsck.k9.activity.compose.MessageActions
import com.fsck.k9.controller.deferred.DelayedSendManager
import com.fsck.k9.controller.deferred.UndoableMessage
import com.fsck.k9.ui.R
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Offers to stop sending a message that was just written.
 */
internal class UndoSendSnackbar(
    private val delayedSendManager: DelayedSendManager,
) {
    fun observe(activity: FragmentActivity, parentView: View) {
        activity.lifecycleScope.launch {
            var snackbar: Snackbar? = null
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                delayedSendManager.undoableMessage.collect { message ->
                    snackbar?.dismiss()
                    snackbar = message?.let { show(activity, parentView, it) }
                }
            }
        }
    }

    private fun show(activity: FragmentActivity, parentView: View, message: UndoableMessage): Snackbar {
        // Dismissed when [DelayedSendManager.undoableMessage] is reset
        val snackbar = Snackbar.make(parentView, R.string.undo_send_message, Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.undo_send_action) { undo(activity, message) }

        activity.findViewById<FloatingActionButton>(R.id.floating_action_button)
            ?.takeIf { it.isShown }
            ?.let(snackbar::setAnchorView)

        snackbar.show()
        return snackbar
    }

    private fun undo(activity: FragmentActivity, message: UndoableMessage) {
        activity.lifecycleScope.launch {
            val draft = delayedSendManager.undo(message)
            if (draft != null) {
                MessageActions.actionEditDraft(activity, draft)
            } else {
                Toast.makeText(activity, R.string.undo_send_too_late, Toast.LENGTH_LONG).show()
            }
        }
    }
}
