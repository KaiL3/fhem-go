plugins {
    alias(libs.plugins.fhem.android.application)
    alias(libs.plugins.fhem.hilt)
}

android {
    namespace = "de.kail3.fhem.app"

    defaultConfig {
        applicationId = "de.kail3.fhem.app"
        versionCode = 1
        versionName = "0.1.0"
    }

    androidResources {
        // Per-app language in the system settings; the locales come from the
        // values-* folders, the default locale from res/resources.properties.
        generateLocaleConfig = true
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
        }
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:charts"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:device"))
    implementation(project(":feature:events"))
    implementation(project(":feature:instances"))
    implementation(project(":feature:rooms"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3.navigationSuite)
    implementation(libs.androidx.core.ktx)
}
