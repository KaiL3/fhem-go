plugins {
    alias(libs.plugins.fhem.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    // Devices are serialisable for the per-instance cache (INS-05).
    api(libs.kotlinx.serialization.core)
}
