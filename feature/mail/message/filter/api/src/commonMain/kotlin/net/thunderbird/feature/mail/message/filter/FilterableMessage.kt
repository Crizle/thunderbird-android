package net.thunderbird.feature.mail.message.filter

/**
 * The parts of a message that filters can look at.
 */
data class FilterableMessage(
    val from: List<FilterableAddress>,
    val to: List<FilterableAddress>,
    val cc: List<FilterableAddress>,
    val subject: String,
)

data class FilterableAddress(
    val email: String,
    val name: String?,
)
