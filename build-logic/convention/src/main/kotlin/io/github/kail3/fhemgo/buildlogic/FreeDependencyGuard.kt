package io.github.kail3.fhemgo.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project

/**
 * Group ids of proprietary libraries. The app is published on F-Droid and must
 * not contain them, not even as a transitive dependency.
 */
private val NON_FREE_GROUPS = listOf(
    "com.crashlytics.sdk.android",
    "com.google.android.ads",
    "com.google.android.gms",
    "com.google.android.play",
    "com.google.android.ump",
    "com.google.firebase",
    "com.google.mlkit",
    "com.huawei.hms",
    "io.fabric.sdk.android",
)

/** Fails dependency resolution as soon as a non-free library appears on a runtime classpath. */
internal fun Project.forbidNonFreeDependencies() {
    configurations.configureEach {
        if (name.endsWith("RuntimeClasspath")) {
            resolutionStrategy.eachDependency {
                val group = requested.group
                if (NON_FREE_GROUPS.any { group == it || group.startsWith("$it.") }) {
                    throw GradleException(
                        "Non-free dependency $group:${requested.name} is not allowed " +
                            "(F-Droid, see docs/03-architecture.md).",
                    )
                }
            }
        }
    }
}
