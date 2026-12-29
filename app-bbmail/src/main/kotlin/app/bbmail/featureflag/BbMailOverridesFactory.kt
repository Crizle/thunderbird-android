package app.bbmail.featureflag

import net.thunderbird.core.featureflag.model.AppVariantOverrides
import net.thunderbird.core.featureflag.model.FlagOverrides

internal class BbMailOverridesFactory : AppVariantOverrides.Factory {
    override fun create(wrapper: Map<String, FlagOverrides>): AppVariantOverrides {
        return BbMailOverrides(wrapper)
    }
}
