plugins {
    alias(libs.plugins.fhem.android.feature)
}

android {
    namespace = "io.github.kail3.fhemgo.feature.settings"
}

dependencies {
    // Android's file dialog for the export and import (INS-08).
    implementation(libs.androidx.activity.compose)
}
