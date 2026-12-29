package app.bbmail

import app.bbmail.BuildConfig
import net.thunderbird.app.common.FeatureFlagApplication
import org.koin.core.module.Module

class BbMailApp : FeatureFlagApplication() {
    override val appName: String = "k9"
    override val appVersion: String = BuildConfig.VERSION_NAME
    override val buildType: String = BuildConfig.BUILD_TYPE

    override fun provideAppModule(): Module = bbMailDiModule
}
