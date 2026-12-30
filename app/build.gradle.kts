plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "shop.mashhad.home"
    compileSdk = 35

    defaultConfig {
        applicationId = "shop.mashhad.home"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        versionName = "0.6.5"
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
