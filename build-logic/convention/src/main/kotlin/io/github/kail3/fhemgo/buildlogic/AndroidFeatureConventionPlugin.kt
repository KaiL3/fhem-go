package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * A feature module: Compose UI, Hilt and the core modules every screen needs.
 * Feature modules never depend on each other; the app module wires them together.
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("fhem.android.library.compose")
                apply("fhem.hilt")
            }
            dependencies {
                add("implementation", projectDependency(":core:model"))
                add("implementation", projectDependency(":core:data"))
                add("implementation", projectDependency(":core:designsystem"))
                add("implementation", libs.library("androidx-hilt-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
            }
        }
    }
}
