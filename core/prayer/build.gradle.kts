plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    // (Round 11) On a machine with many cores, -PtestForks=N runs N test classes at once, as in the apps (tools/pc/gradle.sh).
    providers.gradleProperty("testForks").orNull?.toIntOrNull()?.let { maxParallelForks = it }
    useJUnitPlatform()
    // (26 December 2026) OneClockTest reads the sources of all five modules: these tests run again when one of them has changed.
    inputs.files(listOf("core/prayer", "alerts", "shared", "app", "wear").map { rootProject.fileTree("$it/src") { include("**/*.kt", "**/*.java") } }).withPropertyName("sources").withPathSensitivity(PathSensitivity.RELATIVE)
    testLogging { events("passed", "failed"); showStandardStreams = true }
    // Research tools (accuracy fits against official timetables) run only on request: -Pnoor.research=true
    providers.gradleProperty("noor.research").orNull?.let { systemProperty("noor.research", it) }
}
