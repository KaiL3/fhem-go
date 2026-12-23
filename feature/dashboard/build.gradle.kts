plugins {
    alias(libs.plugins.fhem.android.feature)
}

android {
    namespace = "io.github.kail3.fhemgo.feature.dashboard"
}

dependencies {
    // The back key leaves the edit mode (docs/05-ui-ux.md, 5.3.3).
    implementation(libs.androidx.activity.compose)
}
