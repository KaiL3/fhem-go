plugins {
    alias(libs.plugins.fhem.android.feature)
}

android {
    namespace = "io.github.kail3.fhemgo.feature.charts"
}

dependencies {
    implementation(project(":core:charts"))
}
