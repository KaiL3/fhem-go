package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Hilt with KSP for Android modules. Apply after an Android plugin. */
class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("com.google.devtools.ksp")
                apply("com.google.dagger.hilt.android")
            }
            dependencies {
                add("implementation", libs.library("hilt-android"))
                add("ksp", libs.library("hilt-compiler"))
                constraints {
                    // Hilt reads Kotlin metadata with the kotlin-metadata-jvm it brings
                    // along, which can lag behind a new Kotlin version and then fails
                    // the build (google/dagger#5415). Keep it at our Kotlin version; a
                    // constraint only raises what hilt-compiler pulls in anyway.
                    addProvider("ksp", libs.library("kotlin-metadata-jvm"))
                }
            }
        }
    }
}
