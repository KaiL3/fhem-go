plugins {
    alias(libs.plugins.fhem.android.feature)
}

android {
    namespace = "io.github.kail3.fhemgo.feature.instances"
}

dependencies {
    // The address of the demo instance (INS-09).
    implementation(project(":core:demo"))
    // Asks for the local network permission (docs/04-security.md, 4.3).
    implementation(libs.androidx.activity.compose)
}
