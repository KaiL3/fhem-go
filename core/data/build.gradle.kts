plugins {
    alias(libs.plugins.fhem.android.library)
    alias(libs.plugins.fhem.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.room)
}

android {
    namespace = "io.github.kail3.fhemgo.core.data"

    // Robolectric tests open real Room databases; MigrationTestHelper reads
    // the exported schemas as assets.
    testOptions.unitTests.isIncludeAndroidResources = true
    sourceSets.getByName("test").assets.directories.add("$projectDir/schemas")
}

room {
    // Exported schemas are versioned and used for migration tests.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    api(libs.kotlinx.coroutines.core)

    implementation(project(":core:demo"))
    implementation(project(":core:fhem"))
    implementation(project(":core:security"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)

    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
}
