package net.thunderbird.feature.mail.message.filter.internal.ui

import app.cash.turbine.test
import app.k9mail.legacy.ui.folder.DisplayFolder
import app.k9mail.legacy.ui.folder.DisplayFolderRepository
import app.k9mail.legacy.ui.folder.FolderNameFormatter
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.ui.testing.coroutines.MainDispatcherHelper
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.folder.FolderType
import net.thunderbird.feature.mail.folder.api.Folder
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterCondition
import net.thunderbird.feature.mail.message.filter.FilterOperator
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import net.thunderbird.feature.mail.message.filter.MessageFilterRunner
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Effect
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Event
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.FilterFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class MessageFiltersViewModelTest {
    private val mainDispatcher = MainDispatcherHelper(UnconfinedTestDispatcher())
    private val accountId = AccountIdFactory.create()
    private val repository = FakeMessageFilterRepository()
    private val filterRunner = object : MessageFilterRunner {
        override suspend fun runOnInbox(accountId: AccountId) = 3
    }

    @BeforeTest
    fun setUp() = mainDispatcher.setUp()

    @AfterTest
    fun tearDown() = mainDispatcher.tearDown()

    @Test
    fun `new filter can be saved once it has text and an action`() {
        val testSubject = createViewModel()

        testSubject.event(Event.AddClicked)
        val newFilter = checkNotNull(testSubject.state.value.editedFilter)
        assertThat(testSubject.state.value.isNewFilter).isTrue()
        assertThat(testSubject.state.value.canSave).isFalse()
        testSubject.event(Event.SaveClicked)
        assertThat(repository.filters).isEmpty()

        val filter = newFilter.copy(
            conditions = listOf(FilterCondition(value = " newsletter ")),
            actions = FilterActions(addStar = true),
        )
        testSubject.event(Event.EditedFilterChanged(filter))
        assertThat(testSubject.state.value.canSave).isTrue()
        testSubject.event(Event.SaveClicked)

        assertThat(repository.filters).containsExactly(filter.copy(name = "newsletter"))
        assertThat(testSubject.state.value.editedFilter).isNull()
    }

    @Test
    fun `changing a filter should keep its place`() {
        repository.filters = listOf(createFilter("1"), createFilter("2"))
        val testSubject = createViewModel()

        testSubject.event(Event.FilterEnabledChanged(createFilter("1"), isEnabled = false))
        testSubject.event(Event.FilterClicked(createFilter("2")))
        testSubject.event(Event.EditedFilterChanged(createFilter("2").copy(name = "New name")))
        testSubject.event(Event.SaveClicked)

        assertThat(repository.filters)
            .containsExactly(createFilter("1").copy(isEnabled = false), createFilter("2").copy(name = "New name"))
    }

    @Test
    fun `filter should be deleted only after confirmation`() {
        repository.filters = listOf(createFilter("1"), createFilter("2"))
        val testSubject = createViewModel()

        testSubject.event(Event.FilterClicked(createFilter("1")))
        testSubject.event(Event.DeleteClicked)
        assertThat(testSubject.state.value.isConfirmingDelete).isTrue()
        assertThat(repository.filters.size).isEqualTo(2)
        testSubject.event(Event.DeleteConfirmed)

        assertThat(repository.filters).containsExactly(createFilter("2"))
        assertThat(testSubject.state.value.editedFilter).isNull()
        assertThat(testSubject.state.value.isConfirmingDelete).isFalse()
    }

    @Test
    fun `filter can be moved up`() {
        repository.filters = listOf(createFilter("1"), createFilter("2"), createFilter("3"))
        val testSubject = createViewModel()

        testSubject.event(Event.MoveUpClicked(createFilter("3")))
        testSubject.event(Event.MoveUpClicked(createFilter("1")))

        assertThat(repository.filters).containsExactly(createFilter("1"), createFilter("3"), createFilter("2"))
    }

    @Test
    fun `filters should run on the inbox only after confirmation`() = runTest {
        repository.filters = listOf(createFilter("1"))
        val testSubject = createViewModel()

        testSubject.effect.test {
            testSubject.event(Event.RunClicked)
            assertThat(testSubject.state.value.isConfirmingRun).isTrue()
            expectNoEvents()
            testSubject.event(Event.RunConfirmed)

            assertThat(awaitItem()).isEqualTo(Effect.ShowRunResult(matchCount = 3))
        }
        assertThat(testSubject.state.value.isRunning).isFalse()
    }

    @Test
    fun `filter with an invalid pattern can't be saved`() {
        val testSubject = createViewModel()
        testSubject.event(Event.AddClicked)
        val filter = createFilter("1")

        for ((pattern, isValid) in listOf("[" to false, "[0-9]+" to true)) {
            val condition = FilterCondition(operator = FilterOperator.MATCHES_REGEX, value = pattern)
            testSubject.event(Event.EditedFilterChanged(filter.copy(conditions = listOf(condition))))

            assertThat(testSubject.state.value.canSave).isEqualTo(isValid)
        }
    }

    @Test
    fun `back should leave the editor first and then the screen`() = runTest {
        val testSubject = createViewModel()
        testSubject.event(Event.AddClicked)

        testSubject.effect.test {
            testSubject.event(Event.BackClicked)
            assertThat(testSubject.state.value.editedFilter).isNull()
            expectNoEvents()

            testSubject.event(Event.BackClicked)
            assertThat(awaitItem()).isEqualTo(Effect.Close)
        }
    }

    @Test
    fun `only server folders other than the inbox should be offered`() {
        val archive = createFolder("Archive", FolderType.ARCHIVE)
        val testSubject = createViewModel(
            createFolder("Inbox", FolderType.INBOX),
            createFolder("Outbox", FolderType.OUTBOX, isLocalOnly = true),
            archive,
        )

        assertThat(testSubject.state.value.folders).containsExactly(FilterFolder(archive.id, "Archive"))
    }

    private fun createViewModel(vararg folders: Folder) = MessageFiltersViewModel(
        accountId = accountId,
        repository = repository,
        filterRunner = filterRunner,
        folderRepository = FakeDisplayFolderRepository(folders.toList()),
        folderNameFormatter = FolderNameFormatter(RuntimeEnvironment.getApplication().resources),
    )

    private fun createFolder(name: String, type: FolderType, isLocalOnly: Boolean = false) = Folder(
        id = FolderIdFactory.create(),
        name = name,
        type = type,
        isLocalOnly = isLocalOnly,
    )

    private fun createFilter(id: String) = MessageFilter(
        id = id,
        name = "Filter $id",
        conditions = listOf(FilterCondition(value = "text")),
        actions = FilterActions(markAsRead = true),
    )
}

private class FakeMessageFilterRepository : MessageFilterRepository {
    var filters = emptyList<MessageFilter>()

    override fun getFilters(accountId: AccountId) = filters

    override fun saveFilters(accountId: AccountId, filters: List<MessageFilter>) {
        this.filters = filters
    }

    override fun removeFilters(accountId: AccountId) = error("not implemented")
}

private class FakeDisplayFolderRepository(private val folders: List<Folder>) : DisplayFolderRepository {
    override fun getDisplayFoldersFlow(accountId: AccountId, includeHiddenFolders: Boolean): Flow<List<DisplayFolder>> {
        return flowOf(
            folders.map { folder ->
                DisplayFolder(
                    folder = folder,
                    isInTopGroup = false,
                    unreadMessageCount = 0,
                    starredMessageCount = 0,
                    pathDelimiter = "/",
                )
            },
        )
    }

    override fun getDisplayFoldersFlow(accountId: AccountId) = getDisplayFoldersFlow(accountId, false)
}
