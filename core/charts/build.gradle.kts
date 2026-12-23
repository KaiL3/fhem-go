plugins {
    alias(libs.plugins.fhem.android.library.compose)
}

android {
    namespace = "io.github.kail3.fhemgo.core.charts"
}

dependencies {
    implementation(project(":core:model"))
}
