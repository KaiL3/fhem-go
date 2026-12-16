plugins {
    alias(libs.plugins.fhem.android.library.compose)
}

android {
    namespace = "de.kail3.fhem.go.core.charts"
}

dependencies {
    implementation(project(":core:model"))
}
