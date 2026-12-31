package com.fsck.k9.ui.messageview

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.isVisible
import app.k9mail.html.cleaner.BlockedTrackers
import com.fsck.k9.mail.Message
import com.fsck.k9.ui.R
import com.google.android.material.textview.MaterialTextView
import net.thunderbird.library.mail.safety.SenderChecker
import net.thunderbird.library.mail.safety.SenderWarning
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Tells the user about suspicious senders and blocked trackers.
 */
class MessageSafetyView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs), KoinComponent {
    private val senderChecker: SenderChecker by inject()

    private val senderWarningView: MaterialTextView
    private val blockedTrackersView: MaterialTextView

    init {
        LayoutInflater.from(context).inflate(R.layout.message_safety, this, true)
        senderWarningView = findViewById(R.id.sender_warning)
        blockedTrackersView = findViewById(R.id.blocked_trackers)
    }

    fun showMessage(message: Message, html: String?) {
        val warning = checkSender(message)
        senderWarningView.isVisible = warning != null
        senderWarningView.text = warning?.toText()

        val blockedTrackers = html?.let(BlockedTrackers::count) ?: 0
        blockedTrackersView.isVisible = blockedTrackers > 0
        blockedTrackersView.text = resources.getQuantityString(
            R.plurals.message_view_blocked_trackers,
            blockedTrackers,
            blockedTrackers,
        )
    }

    @Suppress("ReturnCount")
    private fun checkSender(message: Message): SenderWarning? {
        // Messages written by the user were never received, and there is no reason to warn about them
        if (message.getHeader("Received").isEmpty()) return null

        val from = message.from?.firstOrNull() ?: return null
        return senderChecker.check(
            fromName = from.personal,
            fromAddress = from.address.orEmpty(),
            replyToAddresses = message.replyTo.orEmpty().mapNotNull { it.address },
            authenticationResults = message.getHeader("Authentication-Results").toList(),
        )
    }

    private fun SenderWarning.toText(): String = when (this) {
        is SenderWarning.DifferentAddress -> {
            context.getString(R.string.sender_warning_different_address, shownAddress, actualAddress)
        }

        is SenderWarning.LookAlikeAddress -> context.getString(R.string.sender_warning_look_alike_address, domain)
        is SenderWarning.FailedVerification -> context.getString(R.string.sender_warning_failed_verification, domain)
        is SenderWarning.PrivateReplyAddress -> {
            context.getString(R.string.sender_warning_private_reply_address, replyAddress)
        }
    }
}
