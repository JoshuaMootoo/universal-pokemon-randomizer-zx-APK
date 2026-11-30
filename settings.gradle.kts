// UPR ZX for Android (unofficial) - Gradle build (BUILD_SPEC section 3).
// :core is a plain JVM library built from the existing engine in ../src; :app is the Android app.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "uprzx-android"

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

include(":core")
include(":app")
