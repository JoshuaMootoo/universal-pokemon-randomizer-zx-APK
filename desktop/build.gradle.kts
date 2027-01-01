// :desktop - the Windows app: a window around the same screens and logic as :app (shared/), on the same :core.
//   gradlew :desktop:run                 starts it from the source
//   gradlew :desktop:createDistributable makes build/compose/binaries/main/app/UPR ZX with an .exe and its own Java (on Windows)
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
}

// One version number for both apps: it is set in app/build.gradle.kts.
val appVersion = Regex("versionName = \"(([0-9.]+)[^\"]*)\"").find(rootProject.file("app/build.gradle.kts").readText())!!

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

sourceSets {
    main {
        java.srcDirs("../shared/src/main/java", "../tools/golden/shared")
        kotlin.srcDirs("../shared/src/main/java")
    }
    test {
        kotlin.srcDirs("../shared/src/test/java")
    }
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.desktop.material3)
    implementation(libs.coroutines.swing)
    implementation(libs.filekit.dialogs) {
        exclude(group = "com.github.hypfvieh") // Linux only
    }
    testImplementation(libs.junit4)
    testImplementation(libs.compose.desktop.uitest)
}

tasks.processResources {
    from("../app/src/main/res/font") { into("uprzx/font") }
}

compose.desktop {
    application {
        mainClass = "com.joshuamootoo.uprzx.MainKt"
        // The engine wants at most about 0.5 GB for the largest 3DS games; desktop UPR asks for 4 GB too.
        jvmArgs += listOf("-Xmx4g", "-Dfile.encoding=UTF-8", "-Duprzx.version=${appVersion.groupValues[1]}")
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "UPR ZX"
            packageVersion = appVersion.groupValues[2]
            description = "UPR ZX for Windows (unofficial)"
            vendor = "Joshua Mootoo"
            licenseFile.set(rootProject.file("LICENSE.txt"))
            modules("java.instrument", "java.logging", "java.management", "java.naming", "java.prefs", "jdk.unsupported", "jdk.charsets")
            windows {
                iconFile.set(file("icon/uprzx.ico"))
                menu = true
                menuGroup = "UPR ZX" // its Start menu folder, "Unknown" otherwise
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6f0f6b63-0d0c-4d4b-9c0f-2f6f4f6d1b57"
            }
        }
        buildTypes.release.proguard { isEnabled.set(false) } // as on Android: the engine looks resources up by name
    }
}

tasks.test {
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "4g"
    setForkEvery(1) // the engine keeps its working folder for the life of a process
    // FlowTest: -Prom=<part of a name> and -Pprofiles=none,typical,max choose what is run.
    listOf("rom", "profiles").forEach { n -> findProperty(n)?.let { systemProperty("uprzx.test.$n", it) } }
    testLogging { events("passed", "skipped", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
