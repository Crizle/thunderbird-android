package com.fsck.k9.controller.snooze

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.isEqualTo
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class SharedPreferencesSnoozeRepositoryTest : RobolectricTest() {
    @Test
    fun `snoozed messages are available after a restart`() {
        val accountId = AccountIdFactory.create()
        val folderId = LegacyFolderIdFactory.of(accountId.value, 1L)
        val snoozedMessages = mapOf(
            MessageReference(accountId, folderId, "1") to Snooze(until = 1_000),
            MessageReference(accountId, folderId, "2") to
                Snooze(until = 2_000, isReturned = true),
        )
        SharedPreferencesSnoozeRepository(RuntimeEnvironment.getApplication()).update { snoozedMessages }

        val testSubject = SharedPreferencesSnoozeRepository(RuntimeEnvironment.getApplication())

        assertThat(testSubject.snoozedMessages.value).isEqualTo(snoozedMessages)
    }
}
