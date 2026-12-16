plugins {
    alias(libs.plugins.fhem.jvm.library)
}

dependencies {
    // DemoFhem is an OkHttp interceptor; the app adds it to its client.
    api(libs.okhttp)
    // Reads the house definition and writes jsonlist2 and the event lines.
    implementation(libs.kotlinx.serialization.json)

    // The tests talk to the demo through the app's real protocol classes.
    testImplementation(project(":core:fhem"))
    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
