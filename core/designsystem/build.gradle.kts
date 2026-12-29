plugins {
    alias(libs.plugins.fhem.android.library.compose)
}

android {
    namespace = "io.github.kail3.fhemgo.core.designsystem"

    // Robolectric renders Compose in the unit tests; the activity it renders in comes with the
    // merged test manifest.
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    // Device rows and controls render core:model types.
    api(project(":core:model"))
    // Screens use Material 3 types (colors, typography) through the theme.
    api(libs.androidx.compose.material3)

    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
}
