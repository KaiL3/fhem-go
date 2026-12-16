pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "fhem-go"

include(":app")

include(":core:charts")
include(":core:data")
include(":core:demo")
include(":core:designsystem")
include(":core:fhem")
include(":core:model")
include(":core:security")
include(":core:testing")

include(":feature:charts")
include(":feature:dashboard")
include(":feature:device")
include(":feature:events")
include(":feature:instances")
include(":feature:rooms")
include(":feature:search")
include(":feature:settings")
