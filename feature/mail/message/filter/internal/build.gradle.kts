plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.message.filter.internal"
    resourcePrefix = "message_filter_"

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    api(projects.feature.mail.message.filter.api)

    implementation(projects.core.common)
    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.theme.api)
    implementation(libs.kotlinx.serialization.json)
    implementation(projects.legacy.ui.legacy)

    testImplementation(projects.core.ui.compose.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.tb.mobile.components.ui.testing)
    testImplementation(projects.feature.account.common)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
