import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "io.github.kail3.fhemgo.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Only plugins whose types the convention code uses. Compose, KSP, Hilt and
    // Room are applied by id and come from the root build's plugin declarations.
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "fhem.android.application"
            implementationClass = "io.github.kail3.fhemgo.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "fhem.android.library"
            implementationClass = "io.github.kail3.fhemgo.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidLibraryCompose") {
            id = "fhem.android.library.compose"
            implementationClass = "io.github.kail3.fhemgo.buildlogic.AndroidLibraryComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "fhem.android.feature"
            implementationClass = "io.github.kail3.fhemgo.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("hilt") {
            id = "fhem.hilt"
            implementationClass = "io.github.kail3.fhemgo.buildlogic.HiltConventionPlugin"
        }
        register("jvmLibrary") {
            id = "fhem.jvm.library"
            implementationClass = "io.github.kail3.fhemgo.buildlogic.JvmLibraryConventionPlugin"
        }
    }
}
