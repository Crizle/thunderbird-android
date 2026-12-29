package app.bbmail.provider

import net.thunderbird.core.ui.legacy.theme2.bbmail.R
import net.thunderbird.core.android.common.provider.NotificationIconResourceProvider

class BbMailAppNotificationIconProvider : NotificationIconResourceProvider {
    override val pushNotificationIcon: Int

        get() = R.drawable.ic_logo_bbmail_white
}
