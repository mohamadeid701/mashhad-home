plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "shop.mashhad.home"
    compileSdk = 35

    defaultConfig {
        applicationId = "shop.mashhad.home"
        // Android 5.0. Satellite receivers and cheap boxes often run Android 7 or older.
        minSdk = 21
        targetSdk = 35
        versionCode = 27
        versionName = "0.7.8"
    }

    buildTypes {
        debug {
            // Trial builds install beside older ones, whatever key signed those.
            applicationIdSuffix = ".test"
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        // Dates and time zones (java.time) exist on the box only from Android 8. This brings them to older ones.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    testImplementation("junit:junit:4.13.2")
}
