plugins {
    alias(libs.plugins.fhem.android.library.compose)
}

android {
    namespace = "de.kail3.fhem.app.core.designsystem"
}

dependencies {
    // Screens use Material 3 types (colors, typography) through the theme.
    api(libs.androidx.compose.material3)
}
