package app.bbmail.provider

import androidx.compose.runtime.Composable
import net.thunderbird.components.ui.bolt.theme.bbmail.BbMailBoltTheme
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider

internal class BbMailFeatureThemeProvider : FeatureThemeProvider {
    @Composable
    override fun WithTheme(content: @Composable () -> Unit) {
        BbMailBoltTheme {
            content()
        }
    }

    @Composable
    override fun WithTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
        BbMailBoltTheme(darkTheme = darkTheme) {
            content()
        }
    }
}
