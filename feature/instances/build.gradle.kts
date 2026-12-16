plugins {
    alias(libs.plugins.fhem.android.feature)
}

android {
    namespace = "de.kail3.fhem.go.feature.instances"
}

dependencies {
    // The address of the demo instance (INS-09).
    implementation(project(":core:demo"))
}
