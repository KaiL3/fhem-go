import java.util.Properties

plugins {
    alias(libs.plugins.fhem.android.application)
    alias(libs.plugins.fhem.hilt)
}

/**
 * Signing data for local release builds, read from `keystore.properties` in
 * the project root (ignored by git): `storeFile`, `storePassword`, `keyAlias`,
 * `keyPassword`. Without the file the release build stays unsigned, which is
 * what F-Droid expects (README, section "Release build").
 */
val releaseSigning: Properties? = rootProject.file("keystore.properties")
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

android {
    namespace = "de.kail3.fhem.app"

    defaultConfig {
        // The ID follows the app name "FHEM Go" and is fixed once published; the code
        // packages and the namespace keep "de.kail3.fhem.app", users never see them.
        applicationId = "de.kail3.fhem.go"
        versionCode = 1
        versionName = "0.1.0"
    }

    androidResources {
        // Per-app language in the system settings; the locales come from the
        // values-* folders, the default locale from res/resources.properties.
        generateLocaleConfig = true
    }

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    dependenciesInfo {
        // The dependency block is encrypted for Google Play; F-Droid rejects what it cannot read.
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        debug {
            // Lets a debug build live next to a release build on the same phone.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:charts"))
    implementation(project(":feature:device"))
    implementation(project(":feature:instances"))
    implementation(project(":feature:rooms"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3.navigationSuite)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
