plugins {
    alias(libs.plugins.fhem.jvm.library)
}

dependencies {
    // FakeFhemServer is built on MockWebServer and is used by the tests of other modules.
    api(libs.okhttp.mockwebserver)
    // Lets FakeFhemServer answer `jsonlist2 <name>` from the recorded fixture.
    implementation(libs.kotlinx.serialization.json)
}
