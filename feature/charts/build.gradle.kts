plugins {
    alias(libs.plugins.fhem.android.feature)
}

android {
    namespace = "de.kail3.fhem.app.feature.charts"
}

dependencies {
    implementation(project(":core:charts"))
}
