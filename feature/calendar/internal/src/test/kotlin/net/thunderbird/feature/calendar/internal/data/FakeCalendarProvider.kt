package net.thunderbird.feature.calendar.internal.data

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Returns [rows] by the first path segment and records all changes. It doesn't evaluate selections.
 */
internal class FakeCalendarProvider : ContentProvider() {
    val rows = mutableMapOf<String, List<Map<String, Any?>>>()
    val changes = mutableListOf<Change>()

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val columns = checkNotNull(projection)
        return MatrixCursor(columns).apply {
            for (row in rows[uri.pathSegments.first()].orEmpty()) {
                addRow(columns.map { row[it] })
            }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        changes += Change("insert", uri, checkNotNull(values))
        return ContentUris.withAppendedId(uri, INSERTED_ID)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int {
        changes += Change("update", uri, checkNotNull(values))
        return 1
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        changes += Change("delete", uri, ContentValues())
        return 1
    }

    override fun getType(uri: Uri): String? = null

    data class Change(val type: String, val uri: Uri, val values: ContentValues) {
        val summary: String
            get() = "$type ${uri.path}"
    }

    companion object {
        const val INSERTED_ID = 77L
    }
}
