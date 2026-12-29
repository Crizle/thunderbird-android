package net.thunderbird.feature.navigation.drawer.dropdown.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.folder.FolderRole
import net.thunderbird.feature.mail.folder.FolderType
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.DisplayFolder
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.MailDisplayFolder
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.UnifiedDisplayFolder

private const val DARK_SURFACE_LUMINANCE = 0.5f

/**
 * Folder icon colors that follow the desktop folder pane, where each special folder has its own color.
 */
@Suppress("MagicNumber")
private enum class FolderIconColor(val light: Color, val dark: Color) {
    INBOX(light = Color(0xFF1373D9), dark = Color(0xFF4CB1F9)),
    OUTBOX(light = Color(0xFF25A6A0), dark = Color(0xFFA3ECE3)),
    DRAFTS(light = Color(0xFFAE55F7), dark = Color(0xFFDDB4FE)),
    SENT(light = Color(0xFF1D783B), dark = Color(0xFFC0F2CF)),
    ARCHIVE(light = Color(0xFF713F12), dark = Color(0xFFFEE78A)),
    SPAM(light = Color(0xFFB91C1C), dark = Color(0xFFF87171)),
    TRASH(light = Color(0xFF52525B), dark = Color(0xFFD4D4D8)),
    REGULAR(light = Color(0xFFEABD08), dark = Color(0xFFFEE78A)),
}

@Composable
internal fun folderIconColor(folder: DisplayFolder): Color {
    val color = when (folder) {
        is MailDisplayFolder -> folder.folder.type.toIconColor()
        is UnifiedDisplayFolder -> folder.role.toIconColor()
        else -> FolderIconColor.REGULAR
    }
    val isDark = BoltTheme.colors.surface.luminance() < DARK_SURFACE_LUMINANCE

    return if (isDark) color.dark else color.light
}

private fun FolderType.toIconColor(): FolderIconColor = when (this) {
    FolderType.INBOX -> FolderIconColor.INBOX
    FolderType.OUTBOX -> FolderIconColor.OUTBOX
    FolderType.DRAFTS -> FolderIconColor.DRAFTS
    FolderType.SENT -> FolderIconColor.SENT
    FolderType.ARCHIVE -> FolderIconColor.ARCHIVE
    FolderType.SPAM -> FolderIconColor.SPAM
    FolderType.TRASH -> FolderIconColor.TRASH
    FolderType.REGULAR -> FolderIconColor.REGULAR
}

private fun FolderRole.toIconColor(): FolderIconColor = when (this) {
    FolderRole.INBOX -> FolderIconColor.INBOX
    FolderRole.OUTBOX -> FolderIconColor.OUTBOX
    FolderRole.DRAFTS -> FolderIconColor.DRAFTS
    FolderRole.SENT -> FolderIconColor.SENT
    FolderRole.ARCHIVE -> FolderIconColor.ARCHIVE
    FolderRole.SPAM -> FolderIconColor.SPAM
    FolderRole.TRASH -> FolderIconColor.TRASH
}
