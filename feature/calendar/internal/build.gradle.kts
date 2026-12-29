plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.calendar.internal"
    resourcePrefix = "calendar_"

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugar.nio)

    api(projects.feature.calendar.api)

    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.theme.api)
    implementation(projects.legacy.ui.legacy)

    testImplementation(projects.core.ui.compose.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.tb.mobile.components.ui.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
