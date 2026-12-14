plugins {
    alias(libs.plugins.fhem.jvm.library)
}

dependencies {
    api(project(":core:model"))
    implementation(libs.kotlinx.serialization.json)

    testImplementation(project(":core:testing"))
}
