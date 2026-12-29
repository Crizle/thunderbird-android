package net.thunderbird.feature.mail.message.filter.internal.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository

private const val TAG = "MessageFilterRepository"
private const val PREFERENCES_NAME = "message_filters"

internal class SharedPreferencesMessageFilterRepository(
    context: Context,
    private val logger: Logger,
) : MessageFilterRepository {
    private val preferences by lazy { context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }
    private val json = Json { ignoreUnknownKeys = true }

    override fun getFilters(accountId: AccountId): List<MessageFilter> {
        val value = preferences.getString(accountId.toString(), null) ?: return emptyList()

        return try {
            json.decodeFromString<List<MessageFilter>>(value)
        } catch (e: SerializationException) {
            logger.error(TAG, e) { "Couldn't read message filters" }
            emptyList()
        }
    }

    override fun saveFilters(accountId: AccountId, filters: List<MessageFilter>) {
        preferences.edit { putString(accountId.toString(), json.encodeToString(filters)) }
    }

    override fun removeFilters(accountId: AccountId) {
        preferences.edit { remove(accountId.toString()) }
    }
}
