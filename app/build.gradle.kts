// :app - the Android app (BUILD_SPEC 3). Phase 3: a bare feasibility-spike screen plus an on-device golden test.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.joshuamootoo.uprzx"
    // Compose 1.13 needs API 37.1 (Android 17 minor release) to compile against.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.joshuamootoo.uprzx"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-spike (engine 4.6.1)"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // BUILD_SPEC 3: R8 stays off until every generation passes on a device (resources are looked up by name).
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        // The on-device golden test reuses the desktop GUI visibility rules from the harness.
        getByName("androidTest").java.directories += "../tools/golden/shared"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.junit4)
}
