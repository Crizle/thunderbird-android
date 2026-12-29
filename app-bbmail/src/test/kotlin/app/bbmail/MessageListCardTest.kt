package app.bbmail

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.fsck.k9.FontSizes
import com.fsck.k9.contacts.ContactLetterBitmapConfig
import com.fsck.k9.contacts.ContactLetterBitmapCreator
import com.fsck.k9.contacts.ContactLetterExtractor
import com.fsck.k9.contacts.ContactPictureLoader
import com.fsck.k9.mail.AuthType
import com.fsck.k9.mail.ConnectionSecurity
import com.fsck.k9.mail.ServerSettings
import com.fsck.k9.ui.messagelist.MessageListAppearance
import com.fsck.k9.ui.messagelist.MessageListItem
import com.fsck.k9.ui.messagelist.item.MessageViewHolder
import com.fsck.k9.ui.messagelist.item.MessageViewHolderColors
import com.fsck.k9.ui.tag.MessageTag
import kotlinx.coroutines.flow.flowOf
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.preference.display.visualSettings.message.list.DisplayMessageListSettings
import net.thunderbird.core.preference.display.visualSettings.message.list.MessageListDateTimeFormat
import net.thunderbird.core.preference.display.visualSettings.message.list.MessageListPreferencesManager
import net.thunderbird.core.preference.display.visualSettings.message.list.UiDensity
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeManager
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.account.storage.profile.AvatarDto
import net.thunderbird.feature.account.storage.profile.AvatarTypeDto
import net.thunderbird.feature.account.storage.profile.ProfileDto
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.MessageIdFactory
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class MessageListCardTest {
    @Test
    fun `unread message shows sender, subject, tags with preview, and the unread indicator`() {
        val testSubject = createViewHolder()

        testSubject.bind(
            createItem(isRead = false, tags = listOf(MessageTag.WORK)),
            isActive = false,
            isSelected = false,
        )

        assertThat(testSubject.subjectView.text.toString()).isEqualTo("Sender")
        assertThat(testSubject.cardSecondLineView?.text.toString()).isEqualTo("Subject")
        assertThat(testSubject.previewView.text.toString()).isEqualTo("Work Preview")
        assertThat(testSubject.readStatusView?.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun `read message without preview and tags hides the third line and the unread indicator`() {
        val testSubject = createViewHolder(previewLines = 0)

        testSubject.bind(createItem(isRead = true), isActive = false, isSelected = false)

        assertThat(testSubject.previewView.visibility).isEqualTo(View.GONE)
        assertThat(testSubject.readStatusView?.visibility).isEqualTo(View.INVISIBLE)
    }
}

internal fun createViewHolder(
    previewLines: Int = 1,
    showContactPicture: Boolean = false,
    @StyleRes themeResId: Int = R.style.Theme_BbMail_Light,
): MessageViewHolder {
    // An AppCompatActivity is needed to inflate images that use `app:srcCompat`
    val context = Robolectric.buildActivity(AppCompatActivity::class.java)
        .also { it.get().setTheme(themeResId) }
        .create()
        .get()
    val appearance = MessageListAppearance(
        fontSizes = FontSizes(),
        previewLines = previewLines,
        stars = true,
        senderAboveSubject = true,
        showContactPicture = showContactPicture,
        showingThreadedList = true,
        backGroundAsReadIndicator = false,
        showAccountIndicator = false,
        density = UiDensity.Default,
        dateTimeFormat = MessageListDateTimeFormat.Contextual,
    )

    return MessageViewHolder.create(
        layoutInflater = LayoutInflater.from(context),
        parent = null,
        appearance = { appearance },
        theme = context.theme,
        res = context.resources,
        contactsPictureLoader = createContactPictureLoader(context, themeResId),
        colors = MessageViewHolderColors.resolveColors(context.theme),
        onClickListener = {},
        onLongClickListener = { true },
        contactPictureContainerClickListener = {},
        starClickListener = {},
    )
}

private fun createContactPictureLoader(context: Context, @StyleRes themeResId: Int) = ContactPictureLoader(
    context = context,
    contactLetterBitmapCreator = ContactLetterBitmapCreator(
        letterExtractor = ContactLetterExtractor(),
        config = ContactLetterBitmapConfig(context, FakeThemeManager(themeResId), FakeMessageListPreferencesManager()),
    ),
)

private class FakeThemeManager(@StyleRes themeResId: Int) : ThemeManager {
    override val appTheme = Theme.LIGHT
    override val messageViewTheme = Theme.LIGHT
    override val messageComposeTheme = Theme.LIGHT
    override val appThemeResourceId = themeResId
    override val messageViewThemeResourceId = themeResId
    override val messageComposeThemeResourceId = themeResId
    override val dialogThemeResourceId = themeResId
    override val translucentDialogThemeResourceId = themeResId
}

private class FakeMessageListPreferencesManager : MessageListPreferencesManager {
    override fun save(config: DisplayMessageListSettings) = error("not implemented")
    override fun getConfig() = DisplayMessageListSettings()
    override fun getConfigFlow() = flowOf(getConfig())
}

@Suppress("LongParameterList")
internal fun createItem(
    sender: String = "Sender",
    subject: String = "Subject",
    preview: String = "Preview",
    date: String = "12:34",
    threadCount: Int = 0,
    isRead: Boolean = false,
    isStarred: Boolean = false,
    isAnswered: Boolean = false,
    isForwarded: Boolean = false,
    hasAttachments: Boolean = false,
    tags: List<MessageTag> = emptyList(),
) = MessageListItem(
    account = createAccount(),
    subject = subject,
    threadCount = threadCount,
    messageDate = 0L,
    internalDate = 0L,
    displayName = sender,
    displayAddress = null,
    displayMessageDateTime = date,
    previewText = preview,
    isMessageEncrypted = false,
    isRead = isRead,
    isStarred = isStarred,
    isAnswered = isAnswered,
    isForwarded = isForwarded,
    hasAttachments = hasAttachments,
    uniqueId = 0L,
    folderId = FolderIdFactory.create(),
    messageUid = "irrelevant",
    messageId = MessageIdFactory.create(),
    threadRoot = 0L,
    contactColor = -1,
    tags = tags,
)

private fun createAccount(): LegacyAccount {
    val accountId = AccountIdFactory.create()
    val serverSettings = ServerSettings(
        type = "imap",
        host = "irrelevant",
        port = 993,
        connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
        authenticationType = AuthType.PLAIN,
        username = "irrelevant",
        password = "irrelevant",
        clientCertificateAlias = null,
    )

    return LegacyAccount(
        id = accountId,
        name = "irrelevant",
        email = "irrelevant@example.com",
        profile = ProfileDto(
            id = accountId,
            name = "irrelevant",
            color = 0,
            avatar = AvatarDto(
                accountId = accountId,
                avatarType = AvatarTypeDto.MONOGRAM,
                avatarMonogram = "ab",
                avatarImageUri = null,
                avatarIconName = null,
            ),
        ),
        incomingServerSettings = serverSettings,
        outgoingServerSettings = serverSettings,
        identities = listOf(Identity(description = null, name = "irrelevant", email = "irrelevant@example.com")),
    )
}
