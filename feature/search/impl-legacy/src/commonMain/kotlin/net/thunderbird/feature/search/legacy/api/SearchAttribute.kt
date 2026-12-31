package net.thunderbird.feature.search.legacy.api

import kotlinx.serialization.Serializable

/**
 * Represents the attributes that can be used to match search conditions.
 */
@Serializable
enum class SearchAttribute {
    /**
     * The value must be contained within the field.
     */
    CONTAINS,

    /**
     * The value must be equal with the field.
     */
    EQUALS,

    /**
     * The value must not be equal with the field.
     */
    NOT_EQUALS,

    /**
     * The value must not be contained within the field. This includes messages for which the field isn't set.
     */
    NOT_CONTAINS,

    /**
     * The number in the field must be greater than or equal to the value.
     */
    GREATER_OR_EQUAL,

    /**
     * The number in the field must be less than the value.
     */
    LESS,
}
