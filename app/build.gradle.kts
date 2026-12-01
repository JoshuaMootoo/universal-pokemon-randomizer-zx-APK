// :app - the Android app (BUILD_SPEC 3). Phase 4: first usable app (Gen 1 to 5) plus on-device golden tests.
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
        versionCode = 10
        versionName = "0.8.0 (engine 4.6.1)"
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
        // Desktop GUI visibility rules, shared with the golden harness: options desktop hides must not reach the engine.
        getByName("main").java.directories += "../tools/golden/shared"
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

    testImplementation(libs.junit4)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.junit4)
}
