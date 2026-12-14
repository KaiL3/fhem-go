// Plugins are declared here once (not applied) so that all modules and the
// convention plugins in build-logic share the same plugin classes and versions.
// Android modules use the Kotlin support built into AGP 9; the Kotlin plugins
// declared here also pin the Kotlin version AGP uses.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}
