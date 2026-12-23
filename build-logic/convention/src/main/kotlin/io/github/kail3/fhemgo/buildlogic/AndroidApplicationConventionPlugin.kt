package io.github.kail3.fhemgo.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** The app module: Android application with Compose. Kotlin is built into AGP 9. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("com.android.application")
                apply("org.jetbrains.kotlin.plugin.compose")
            }
            extensions.configure<ApplicationExtension> {
                compileSdk {
                    version = release(AndroidSdk.COMPILE) { minorApiLevel = AndroidSdk.COMPILE_MINOR }
                }
                defaultConfig {
                    minSdk = AndroidSdk.MIN
                    targetSdk = AndroidSdk.TARGET
                    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                }
                compileOptions {
                    sourceCompatibility = JAVA_VERSION
                    targetCompatibility = JAVA_VERSION
                }
                buildFeatures {
                    compose = true
                    buildConfig = true
                }
                // F-Droid: no dependency metadata blob (encrypted with a Google key) in APK or bundle.
                dependenciesInfo {
                    includeInApk = false
                    includeInBundle = false
                }
            }
            forbidNonFreeDependencies()
            raiseBuildToolLibraries()
            addComposeDependencies()
            dependencies {
                add("testImplementation", libs.library("junit4"))
            }
        }
    }
}
