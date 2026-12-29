package app.bbmail.auth

import net.thunderbird.core.common.oauth.OAuthConfiguration
import net.thunderbird.core.common.oauth.OAuthConfigurationFactory

/**
 * BB Mail has no OAuth client registrations of its own yet. The Thunderbird and K-9 Mail client IDs are tied to those
 * apps' package names and signing keys, so they must not be reused here. Accounts sign in with a password or an app
 * password until BB Mail has its own registrations.
 */
class BbMailOAuthConfigurationFactory : OAuthConfigurationFactory {
    override fun createConfigurations(): Map<List<String>, OAuthConfiguration> = emptyMap()
}
