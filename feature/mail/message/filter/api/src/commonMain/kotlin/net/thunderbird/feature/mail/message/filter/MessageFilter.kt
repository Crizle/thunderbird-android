package net.thunderbird.feature.mail.message.filter

import kotlinx.serialization.Serializable
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.mail.folder.FolderId

/**
 * A rule that changes new messages in the inbox.
 *
 * A filter applies when all or any of its [conditions] match, depending on [matchType].
 */
@Serializable
data class MessageFilter(
    val id: String,
    val name: String,
    val isEnabled: Boolean = true,
    val matchType: MatchType = MatchType.ALL,
    val conditions: List<FilterCondition>,
    val actions: FilterActions,
)

@Serializable
enum class MatchType {
    ALL,
    ANY,
}

@Serializable
data class FilterCondition(
    val field: FilterField = FilterField.FROM,
    val operator: FilterOperator = FilterOperator.CONTAINS,
    val value: String = "",
) {
    /**
     * `false` if the condition can't match anything because the user hasn't finished writing it.
     */
    val isComplete: Boolean
        get() = value.isNotBlank() && (operator != FilterOperator.MATCHES_REGEX || value.toFilterRegex() != null)
}

internal fun String.toFilterRegex(): Regex? = try {
    Regex(trim(), RegexOption.IGNORE_CASE)
} catch (_: IllegalArgumentException) {
    null
}

@Serializable
enum class FilterField {
    FROM,
    SUBJECT,
    TO,
    CC,
    TO_OR_CC,
}

@Serializable
enum class FilterOperator {
    CONTAINS,
    DOES_NOT_CONTAIN,
    IS,
    IS_NOT,
    BEGINS_WITH,
    ENDS_WITH,

    /** The value is a regular expression that has to match a part of the text. */
    MATCHES_REGEX,
}

/**
 * What to do with a matching message.
 *
 * @property tag One of the message tags in [Flag.LABEL_KEYWORDS], or `null` to not add a tag.
 */
@Serializable
data class FilterActions(
    val tag: Flag? = null,
    val addStar: Boolean = false,
    val markAsRead: Boolean = false,
    val destination: FilterDestination = FilterDestination.Inbox,
) {
    val isEmpty: Boolean
        get() = this == FilterActions()
}

/**
 * Where a matching message ends up.
 */
@Serializable
sealed interface FilterDestination {
    @Serializable
    data object Inbox : FilterDestination

    @Serializable
    data class Folder(val folderId: FolderId) : FilterDestination

    @Serializable
    data object Trash : FilterDestination
}
