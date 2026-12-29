package net.thunderbird.feature.mail.message.filter.internal.data

import android.content.Context
import androidx.core.content.edit
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import kotlin.test.Test
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterCondition
import net.thunderbird.feature.mail.message.filter.FilterDestination
import net.thunderbird.feature.mail.message.filter.MessageFilter
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class SharedPreferencesMessageFilterRepositoryTest {
    private val context = RuntimeEnvironment.getApplication()
    private val accountId = AccountIdFactory.create()

    @Test
    fun `filters should be kept in order for their account`() {
        val filters = listOf(
            createFilter("1", FilterActions(tag = Flag.LABEL_3, markAsRead = true)),
            createFilter("2", FilterActions(destination = FilterDestination.Folder(FolderIdFactory.create()))),
            createFilter("3", FilterActions(destination = FilterDestination.Trash)),
        )

        createRepository().saveFilters(accountId, filters)

        val testSubject = createRepository()
        assertThat(testSubject.getFilters(accountId)).containsExactly(*filters.toTypedArray())
        assertThat(testSubject.getFilters(AccountIdFactory.create())).isEmpty()
    }

    @Test
    fun `removeFilters should only remove the filters of the account`() {
        val otherAccountId = AccountIdFactory.create()
        val filter = createFilter("1", FilterActions(addStar = true))
        val testSubject = createRepository()
        testSubject.saveFilters(accountId, listOf(filter))
        testSubject.saveFilters(otherAccountId, listOf(filter))

        testSubject.removeFilters(accountId)

        assertThat(testSubject.getFilters(accountId)).isEmpty()
        assertThat(testSubject.getFilters(otherAccountId)).containsExactly(filter)
    }

    @Test
    fun `unreadable filters should be ignored`() {
        context.getSharedPreferences("message_filters", Context.MODE_PRIVATE)
            .edit { putString(accountId.toString(), "[{") }

        val result = createRepository().getFilters(accountId)

        assertThat(result).isEmpty()
    }

    private fun createRepository() = SharedPreferencesMessageFilterRepository(context, TestLogger())

    private fun createFilter(id: String, actions: FilterActions) = MessageFilter(
        id = id,
        name = "Filter $id",
        conditions = listOf(FilterCondition(value = "text")),
        actions = actions,
    )
}
