package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.Dependency
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

/** SDK levels shared by all Android modules. */
internal object AndroidSdk {
    /** Compiles against platform 37.2 (`platforms;android-37.2`); Compose 1.13 needs at least 37.1. */
    const val COMPILE = 37
    const val COMPILE_MINOR = 2

    const val TARGET = 37

    /**
     * Android 13: per-app language, recents screenshot protection, Quick Settings
     * tile request, Dynamic Color everywhere (docs/README.md).
     */
    const val MIN = 33
}

/** Java/Kotlin bytecode level for all modules. */
internal val JAVA_VERSION = JavaVersion.VERSION_17

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.library(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { IllegalStateException("Missing library '$alias' in libs.versions.toml") }

internal fun Project.projectDependency(path: String): Dependency =
    dependencies.project(mapOf("path" to path))
