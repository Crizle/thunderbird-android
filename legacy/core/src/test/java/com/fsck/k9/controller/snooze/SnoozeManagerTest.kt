package com.fsck.k9.controller.snooze

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.job.DeferredWork
import com.fsck.k9.job.DeferredWorkScheduler
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import net.thunderbird.core.testing.TestClock
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.Test

class SnoozeManagerTest {
    private val clock = TestClock()
    private val repository = FakeSnoozeRepository()
    private val operations = FakeSnoozedMessageOperations()
    private val scheduler = FakeDeferredWorkScheduler()
    private val message = MessageReference(AccountIdFactory.create(), FolderIdFactory.create(), "1")
    private val now get() = clock.now().toEpochMilliseconds()

    private val testSubject = SnoozeManager(repository, operations, scheduler, clock)

    @Test
    fun `snoozed message is hidden until its time has come`() = runTest {
        val until = now + 1.hours.inWholeMilliseconds

        testSubject.snooze(listOf(message), until)
        testSubject.returnDueMessages()

        assertThat(repository.snoozedMessages.value).isEqualTo(mapOf(message to Snooze(until)))
        assertThat(Snooze(until).isHidden(now)).isTrue()
        assertThat(operations.markedAsRead).containsExactly(message)
        assertThat(operations.returned).isEmpty()
        assertThat(scheduler.scheduled).containsExactly(DeferredWork.RETURN_SNOOZED_MESSAGES to until)
    }

    @Test
    fun `due message is returned once`() = runTest {
        val until = now + 1.hours.inWholeMilliseconds
        testSubject.snooze(listOf(message), until)
        clock.advanceTimeBy(1.hours)

        testSubject.returnDueMessages()
        testSubject.returnDueMessages()

        assertThat(operations.returned).containsExactly(message)
        val snooze = repository.snoozedMessages.value.getValue(message)
        assertThat(snooze).isEqualTo(Snooze(until, isReturned = true))
        assertThat(snooze.isHidden(now)).isFalse()
    }

    @Test
    fun `message that was deleted in the meantime is forgotten`() = runTest {
        operations.messageExists = false
        testSubject.snooze(listOf(message), now)

        testSubject.returnDueMessages()

        assertThat(repository.snoozedMessages.value).isEmpty()
    }

    @Test
    fun `returned message is forgotten after a while`() = runTest {
        testSubject.snooze(listOf(message), now)
        testSubject.returnDueMessages()
        clock.advanceTimeBy(31.days)

        testSubject.returnDueMessages()

        assertThat(repository.snoozedMessages.value).isEmpty()
    }

    @Test
    fun `cancelSnooze displays the message again`() {
        testSubject.snooze(listOf(message), now + 1.hours.inWholeMilliseconds)

        testSubject.cancelSnooze(listOf(message))

        assertThat(repository.snoozedMessages.value).isEmpty()
    }
}

private class FakeSnoozeRepository : SnoozeRepository {
    override val snoozedMessages = MutableStateFlow(emptyMap<MessageReference, Snooze>())

    override fun update(transform: (Map<MessageReference, Snooze>) -> Map<MessageReference, Snooze>) {
        snoozedMessages.update(transform)
    }
}

private class FakeSnoozedMessageOperations : SnoozedMessageOperations {
    var messageExists = true
    val markedAsRead = mutableListOf<MessageReference>()
    val returned = mutableListOf<MessageReference>()

    override fun markAsRead(messageReferences: List<MessageReference>) {
        markedAsRead += messageReferences
    }

    override suspend fun returnMessage(messageReference: MessageReference): Boolean {
        returned += messageReference
        return messageExists
    }
}

private class FakeDeferredWorkScheduler : DeferredWorkScheduler {
    val scheduled = mutableListOf<Pair<DeferredWork, Long>>()

    override fun schedule(work: DeferredWork, time: Long) {
        scheduled += work to time
    }
}
