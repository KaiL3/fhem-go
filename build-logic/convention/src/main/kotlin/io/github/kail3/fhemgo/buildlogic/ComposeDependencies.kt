package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Compose libraries every Compose module needs; versions come from the Compose BOM. */
internal fun Project.addComposeDependencies() {
    dependencies {
        val bom = platform(libs.library("androidx-compose-bom"))
        add("implementation", bom)
        add("androidTestImplementation", bom)
        add("testImplementation", bom)
        add("implementation", libs.library("androidx-compose-ui"))
        add("implementation", libs.library("androidx-compose-ui-tooling-preview"))
        add("implementation", libs.library("androidx-compose-material3"))
        add("debugImplementation", libs.library("androidx-compose-ui-tooling"))
    }
}
