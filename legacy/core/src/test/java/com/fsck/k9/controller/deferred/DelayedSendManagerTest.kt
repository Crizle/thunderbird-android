package com.fsck.k9.controller.deferred

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.job.DeferredWork
import com.fsck.k9.job.DeferredWorkScheduler
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.internet.MimeMessage
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.core.common.appConfig.PlatformConfigProvider
import net.thunderbird.core.testing.TestClock
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.Test

private const val NOW = 1_767_225_600_000L

@OptIn(ExperimentalCoroutinesApi::class)
class DelayedSendManagerTest {
    private val account = FakeLegacyAccount.ACCOUNT.copy(draftsFolderId = FolderIdFactory.create())
    private val outbox = FakeOutbox()
    private val scheduler = FakeDeferredWorkScheduler()
    private val undoSendSettings = FakeUndoSendSettings(delaySeconds = 10)

    @Test
    fun `message can be undone until it is sent`() = runTest {
        val testSubject = createTestSubject()

        testSubject.send(account.id, MimeMessage(), plaintextSubject = null)
        runCurrent()

        assertThat(outbox.added).containsExactly(NOW + 10_000)
        assertThat(scheduler.scheduled).containsExactly(DeferredWork.SEND_MESSAGES to NOW + 10_000)
        assertThat(testSubject.undoableMessage.value?.messageReference).isEqualTo(outbox.outboxReference)

        advanceTimeBy(9_999)
        assertThat(outbox.sentAccounts).isEmpty()
        assertThat(testSubject.undoableMessage.value).isNotNull()

        advanceUntilIdle()
        assertThat(outbox.sentAccounts).containsExactly(account.id)
        assertThat(testSubject.undoableMessage.value).isNull()
    }

    @Test
    fun `undo turns the message into a draft`() = runTest {
        val testSubject = createTestSubject()
        testSubject.send(account.id, MimeMessage(), plaintextSubject = null)
        val undoableMessage = checkNotNull(testSubject.undoableMessage.value)

        val draft = testSubject.undo(undoableMessage)

        assertThat(draft).isEqualTo(outbox.draftReference)
        assertThat(testSubject.undoableMessage.value).isNull()
    }

    @Test
    fun `message is sent right away when undo is turned off`() = runTest {
        undoSendSettings.delaySeconds = 0
        val testSubject = createTestSubject()

        testSubject.send(account.id, MimeMessage(), plaintextSubject = null)

        assertThat(outbox.added).containsExactly(null)
        assertThat(testSubject.undoableMessage.value).isNull()
    }

    @Test
    fun `encrypted message is sent right away`() = runTest {
        val testSubject = createTestSubject()

        testSubject.send(account.id, MimeMessage(), plaintextSubject = "Subject")

        assertThat(outbox.added).containsExactly(null)
        assertThat(testSubject.undoableMessage.value).isNull()
    }

    @Test
    fun `message is sent right away when there is no drafts folder`() = runTest {
        val testSubject = createTestSubject(account.copy(draftsFolderId = null))

        testSubject.send(account.id, MimeMessage(), plaintextSubject = null)

        assertThat(outbox.added).containsExactly(null)
    }

    @Test
    fun `scheduled message gets the date at which it is sent`() = runTest {
        val testSubject = createTestSubject()
        val message = MimeMessage()
        val time = NOW + 5.hours.inWholeMilliseconds

        testSubject.sendAt(account.id, message, plaintextSubject = null, time = time)

        assertThat(message.sentDate?.time).isEqualTo(time)
        assertThat(outbox.added).containsExactly(time)
        assertThat(scheduler.scheduled).containsExactly(DeferredWork.SEND_MESSAGES to time)
        assertThat(testSubject.undoableMessage.value).isNull()
    }

    private fun TestScope.createTestSubject(account: LegacyAccount = this@DelayedSendManagerTest.account) =
        DelayedSendManager(
            outbox = outbox,
            deferredWorkScheduler = scheduler,
            undoSendSettings = undoSendSettings,
            accountManager = FakeLegacyAccountManager(listOf(account)),
            generalSettingsManager = FakeGeneralSettingsManager(),
            clock = TestClock(Instant.fromEpochMilliseconds(NOW)),
            coroutineScope = this,
        )

    private inner class FakeOutbox : Outbox {
        val outboxReference = MessageReference(account.id, FolderIdFactory.create(), "outbox")
        val draftReference = MessageReference(account.id, FolderIdFactory.create(), "draft")
        val added = mutableListOf<Long?>()
        val sentAccounts = mutableListOf<AccountId>()

        override fun add(
            accountId: AccountId,
            message: Message,
            plaintextSubject: String?,
            sendAt: Long?,
        ): MessageReference {
            added += sendAt
            return outboxReference
        }

        override suspend fun sendDueMessages(accountId: AccountId) {
            sentAccounts += accountId
        }

        override suspend fun moveToDrafts(messageReference: MessageReference): MessageReference? {
            return draftReference.takeIf { messageReference == outboxReference }
        }
    }
}

private class FakeUndoSendSettings(override var delaySeconds: Int) : UndoSendSettings

private class FakeDeferredWorkScheduler : DeferredWorkScheduler {
    val scheduled = mutableListOf<Pair<DeferredWork, Long>>()

    override fun schedule(work: DeferredWork, time: Long) {
        scheduled += work to time
    }
}

private class FakeGeneralSettingsManager : GeneralSettingsManager {
    override fun getSettings() = getConfig()
    override fun getSettingsFlow() = getConfigFlow()
    override fun getConfig() = GeneralSettings(
        platformConfigProvider = object : PlatformConfigProvider {
            override val isDebug: Boolean = true
        },
    )

    override fun getConfigFlow() = flowOf(getConfig())
    override fun save(config: GeneralSettings) = error("not implemented")
}
