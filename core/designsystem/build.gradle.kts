plugins {
    alias(libs.plugins.fhem.android.library.compose)
}

android {
    namespace = "io.github.kail3.fhemgo.core.designsystem"
}

dependencies {
    // Device rows and controls render core:model types.
    api(project(":core:model"))
    // Screens use Material 3 types (colors, typography) through the theme.
    api(libs.androidx.compose.material3)
}
