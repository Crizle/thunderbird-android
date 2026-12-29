package app.bbmail

import app.bbmail.provider.BbMailAppNotificationIconProvider
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class BbMailAppNotificationIconProviderTest {
    @Test
    fun `provides correct BB Mail notification icon`() {
        val provider = BbMailAppNotificationIconProvider()
        val icon = provider.pushNotificationIcon

        assertThat(icon)
            .isEqualTo(net.thunderbird.core.ui.legacy.theme2.bbmail.R.drawable.ic_logo_bbmail_white)
    }
}
