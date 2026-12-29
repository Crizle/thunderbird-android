package app.bbmail

import app.bbmail.featureflag.BbMailOverridesFactory
import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.Test

class BbMailOverridesFactoryTest {
    @Test
    fun `Thundermail sign-in is turned off and other overrides are kept`() {
        val overrides = BbMailOverridesFactory().create(
            mapOf("debug" to mapOf("other" to true), "release" to emptyMap()),
        )

        assertThat(overrides.debug)
            .isEqualTo(mapOf("other" to true, "thundermail_onboarding_enabled" to false))
        assertThat(overrides.release).isEqualTo(mapOf("thundermail_onboarding_enabled" to false))
    }
}
