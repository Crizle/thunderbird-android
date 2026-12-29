package app.bbmail.featureflag

import net.thunderbird.core.featureflag.model.AppVariantOverrides
import net.thunderbird.core.featureflag.model.FlagOverrides

/**
 * Thundermail is a service of the Thunderbird project that BB Mail has no registration for.
 */
private val bbMailFlags: FlagOverrides = mapOf("thundermail_onboarding_enabled" to false)

internal class BbMailOverridesFactory : AppVariantOverrides.Factory {
    override fun create(wrapper: Map<String, FlagOverrides>): AppVariantOverrides {
        return BbMailOverrides(wrapper.mapValues { (_, overrides) -> overrides + bbMailFlags })
    }
}
