package app.bbmail.featureflag

import net.thunderbird.core.featureflag.model.BaseAppVariantOverrides
import net.thunderbird.core.featureflag.model.FlagOverrides

/**
 * BB Mail-specific implementation of app variant feature flag overrides.
 *
 * This class provides BB Mail's configuration for feature flag overrides across
 * different build variants (debug and release). It wraps a map of variant-specific
 * flag overrides and exposes them through the standard AppVariantOverrides interface.
 *
 * @param wrapper Map containing variant names as keys and their corresponding FlagOverrides.
 */
class BbMailOverrides(wrapper: Map<String, FlagOverrides>) : BaseAppVariantOverrides(wrapper)
