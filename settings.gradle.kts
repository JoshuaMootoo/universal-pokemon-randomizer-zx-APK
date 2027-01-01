// UPR ZX for Android (unofficial) - Gradle build (BUILD_SPEC section 3).
// :core is a plain JVM library built from the existing engine in ../src; :app is the Android app, :desktop the Windows app.
// shared/ holds the screens and logic both apps compile (no module of its own, like a Shared Project in Visual Studio).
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
include(":desktop")
