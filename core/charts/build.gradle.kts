plugins {
    alias(libs.plugins.fhem.android.library.compose)
}

android {
    namespace = "de.kail3.fhem.app.core.charts"
}

dependencies {
    implementation(project(":core:model"))
}
