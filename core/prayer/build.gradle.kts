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
    testLogging { events("passed", "failed"); showStandardStreams = true }
    // Research tools (accuracy fits against official timetables) run only on request: -Pnoor.research=true
    providers.gradleProperty("noor.research").orNull?.let { systemProperty("noor.research", it) }
}
