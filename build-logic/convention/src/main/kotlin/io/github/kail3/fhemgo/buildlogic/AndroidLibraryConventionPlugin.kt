package io.github.kail3.fhemgo.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Android library without Compose (e.g. core:data, core:security). Kotlin is built into AGP 9. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")
            extensions.configure<LibraryExtension> {
                compileSdk {
                    version = release(AndroidSdk.COMPILE) { minorApiLevel = AndroidSdk.COMPILE_MINOR }
                }
                defaultConfig {
                    minSdk = AndroidSdk.MIN
                    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                }
                compileOptions {
                    sourceCompatibility = JAVA_VERSION
                    targetCompatibility = JAVA_VERSION
                }
            }
            raiseBuildToolLibraries()
            dependencies {
                // Local unit tests in Android modules use JUnit 4 (Robolectric compatible).
                add("testImplementation", libs.library("junit4"))
            }
        }
    }
}
