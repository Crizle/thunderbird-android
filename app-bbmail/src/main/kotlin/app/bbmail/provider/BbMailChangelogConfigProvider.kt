package app.bbmail.provider

import app.bbmail.R
import net.thunderbird.feature.navigation.changelog.api.ChangelogConfigProvider

class BbMailChangelogConfigProvider : ChangelogConfigProvider {
    override val changelogIndexResId: Int = R.raw.changelog_index
}
