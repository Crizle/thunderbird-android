package app.bbmail

import app.bbmail.BuildConfig
import app.bbmail.auth.BbMailOAuthConfigurationFactory
import app.bbmail.dev.developmentModuleAdditions
import app.bbmail.feature.featureDiModule
import app.bbmail.featureflag.featureFlagDiModule
import app.bbmail.provider.providerDiModule
import app.bbmail.widget.widgetDiModule
import app.k9mail.feature.widget.shortcut.LauncherShortcutActivity
import com.fsck.k9.AppConfig
import com.fsck.k9.DefaultAppConfig
import com.fsck.k9.activity.MessageCompose
import com.fsck.k9.provider.UnreadWidgetProvider
import com.fsck.k9.widget.list.MessageListWidgetProvider
import net.thunderbird.app.common.appCommonDiModule
import net.thunderbird.core.common.oauth.OAuthConfigurationFactory
import org.koin.core.qualifier.named
import org.koin.dsl.module

val bbMailDiModule = module {
    includes(featureFlagDiModule)
    includes(appCommonDiModule)

    includes(widgetDiModule)
    includes(featureDiModule)
    includes(providerDiModule)

    single(named("ClientInfoAppName")) { BuildConfig.CLIENT_INFO_APP_NAME }
    single(named("ClientInfoAppVersion")) { BuildConfig.VERSION_NAME }
    single<AppConfig> { appConfig }
    single<OAuthConfigurationFactory> { BbMailOAuthConfigurationFactory() }

    developmentModuleAdditions()
}

val appConfig = DefaultAppConfig(
    componentsToDisable = listOf(
        MessageCompose::class.java,
        LauncherShortcutActivity::class.java,
        UnreadWidgetProvider::class.java,
        MessageListWidgetProvider::class.java,
    ),
)
