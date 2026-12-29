package app.bbmail.provider

import app.bbmail.R
import net.thunderbird.core.ui.theme.api.ThemeProvider

internal class BbMailThemeProvider : ThemeProvider {
    override val appThemeResourceId = R.style.Theme_BbMail_DayNight
    override val appLightThemeResourceId = R.style.Theme_BbMail_Light
    override val appDarkThemeResourceId = R.style.Theme_BbMail_Dark
    override val dialogThemeResourceId = R.style.Theme_BbMail_DayNight_Dialog
    override val translucentDialogThemeResourceId = R.style.Theme_BbMail_DayNight_Dialog_Translucent
}
