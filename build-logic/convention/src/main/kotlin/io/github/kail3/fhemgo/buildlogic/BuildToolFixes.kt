package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.Project

/**
 * Raises the libraries of the catalog bundle `buildtool-fixes` wherever a
 * classpath of this module pulls them in, in practice Android Lint and the KSP
 * and Hilt processors. The build tools bring these libraries along in versions
 * with known vulnerabilities (GitHub's security alerts); they run only while
 * building. A constraint only raises a version that is used anyway and adds no
 * dependency. The root build.gradle.kts does the same for the build's own
 * classpath (AGP). See docs/03-architecture.md, 3.14.
 */
internal fun Project.raiseBuildToolLibraries() {
    val fixes = libs.findBundle("buildtool-fixes")
        .orElseThrow { IllegalStateException("Missing bundle 'buildtool-fixes' in libs.versions.toml") }
    val constraints = dependencies.constraints
    configurations.configureEach {
        if (isCanBeDeclared) {
            fixes.get().forEach { library ->
                constraints.add(name, "${library.module}:${library.versionConstraint.requiredVersion}")
            }
        }
    }
}
