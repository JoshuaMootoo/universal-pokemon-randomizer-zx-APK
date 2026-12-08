// :core - the randomizer engine as a plain JVM library (BUILD_SPEC 3).
// The engine source stays where it is (../src); the Swing GUI and desktop launcher are excluded.
plugins {
    `java-library`
}

sourceSets {
    main {
        java {
            srcDir("src/main/java")      // facade (uprzx.core)
            srcDir("../src")             // engine, unchanged location
            exclude("com/dabomstew/pkrandom/newgui/**/*.java", "launcher/**")
        }
        resources {
            srcDir("../src")             // config/, patches/, newgui/Bundle.properties at their package paths
            exclude("**/*.java", "**/*.form", "launcher/**")
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"           // required: engine string literals with non-ASCII text end up in ROMs
}

tasks.named<JavaCompile>("compileJava") {
    // Java 8 API linkage for Android: compiled against Java 9+, calls like ByteBuffer.flip() link to methods
    // that return ByteBuffer, which no Android API level declares (NoSuchMethodError on older phones).
    // tools/check-android-api.py checks core.jar against android-26 (BUILD_SPEC 7.2).
    options.release.set(8)
    options.compilerArgs.add("-Xlint:-options") // no "source value 8 is obsolete" warnings
}

tasks.named<JavaCompile>("compileTestJava") {
    options.release.set(17) // JUnit 6 needs Java 17
}

dependencies {
    implementation(libs.xz) // xdelta patches with LZMA secondary compression (0BSD licence)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    from("../LICENSE.txt") { into("uprzx/licences") } // shown in the app's About page
}

tasks.test {
    useJUnitPlatform()
    // The engine reads SysConstants.ROOT_PATH from this property; tests use a fresh folder under build/.
    val root = layout.buildDirectory.dir("test-root").get().asFile
    doFirst { root.mkdirs() }
    systemProperty("uprzx.rootPath", root.absolutePath)
    systemProperty("java.awt.headless", "true")
}
