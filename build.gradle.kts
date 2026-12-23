// Security fixes for libraries that AGP brings onto the build's own classpath
// (catalog bundle buildtool-fixes). The convention plugins do the same for the
// tools of each module, see BuildToolFixes.kt in build-logic.
buildscript {
    dependencies {
        constraints {
            libs.bundles.buildtool.fixes.get().forEach { library ->
                add("classpath", "${library.module}:${library.versionConstraint.requiredVersion}")
            }
        }
    }
}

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
