plugins {
    id(ThunderbirdPlugins.Library.android)
}

android {
    namespace = "net.thunderbird.core.ui.legacy.theme2.bbmail"
}

dependencies {
    implementation(projects.core.ui.legacy.theme2.common)
}
