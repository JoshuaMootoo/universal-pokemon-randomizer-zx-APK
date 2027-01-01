// :app - the Android app (BUILD_SPEC 3) and its on-device tests.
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
        versionCode = 19
        versionName = "1.7.0 (engine 4.6.1)"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    buildTypes {
        debug {
            // -PsideBySide: a test build that installs next to the release app (own app ID, own data), so testing
            // never needs the release app uninstalled. Device golden scripts use the normal debug build.
            if (project.hasProperty("sideBySide")) {
                applicationIdSuffix = ".test"
                versionNameSuffix = " test"
                manifestPlaceholders["appLabel"] = "UPR ZX test build"
            }
        }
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
        // Screens and logic, also compiled by :desktop.
        getByName("main").kotlin.directories += "../shared/src/main/java"
        getByName("test").kotlin.directories += "../shared/src/test/java"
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
