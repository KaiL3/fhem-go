package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType

/**
 * Pure Kotlin/JVM module without Android dependencies (core:model, core:fhem).
 * Tests run on JUnit Jupiter.
 */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            extensions.configure<JavaPluginExtension> {
                sourceCompatibility = JAVA_VERSION
                targetCompatibility = JAVA_VERSION
            }
            configureKotlinJvm()
            raiseBuildToolLibraries()
            tasks.withType<Test>().configureEach {
                useJUnitPlatform()
                // Jupiter skips a @Test method that returns a value (for example
                // `= runBlocking { assertIs<...>(...) }`) and only warns about it.
                // Treat such discovery warnings as errors so no test is lost silently.
                systemProperty("junit.platform.discovery.issue.severity.critical", "WARNING")
            }
            dependencies {
                add("testImplementation", platform(libs.library("junit-bom")))
                add("testImplementation", libs.library("junit-jupiter"))
                add("testRuntimeOnly", libs.library("junit-platformLauncher"))
            }
        }
    }
}
