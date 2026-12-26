import java.io.ByteArrayOutputStream
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.noor.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.noor.smartwatch"
        minSdk = 26
        targetSdk = 35
        versionCode = 60
        versionName = "0.36.0"
    }

    signingConfigs {
        // Shared with the watch app: the Wear OS Data Layer only connects apps with the same id and signature.
        create("dev") {
            storeFile = rootProject.file("signing/noor-dev.keystore")
            storePassword = "noor-dev-key"
            keyAlias = "noor-dev"
            keyPassword = "noor-dev-key"
        }
    }

    buildTypes {
        // (TEST_ROUTES: a page opened directly from the command line, `--es noor.route cities`, for the device tests
        // and the smoothness measurements; never in the release build.)
        debug { signingConfig = signingConfigs.getByName("dev"); buildConfigField("boolean", "TEST_ROUTES", "true") }
        release {
            buildConfigField("boolean", "TEST_ROUTES", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Test builds use the public development key (signing/README.md); Play releases need a private key.
            signingConfig = signingConfigs.getByName("dev")
        }
        // (0.18.2) For measuring smoothness on an emulator (tools/devicetest/smooth.sh): the release build exactly as
        // the owner installs it (R8, shrunk, not debuggable), plus the debug test hooks to set it up from adb, Android's
        // StrictMode logging any disk access on the main thread, and profileable for the frame statistics. Never given
        // to users.
        create("bench") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("dev")
            proguardFiles("bench-rules.pro")
            // (0.33) So that smooth.sh can open each page by itself, as the debug build's tests do.
            buildConfigField("boolean", "TEST_ROUTES", "true")
        }
    }
    sourceSets {
        // The tests' own Compose rule, one for the phone and the watch (its SteadyRuleTest runs in both).
        getByName("test") { java.srcDir("../shared/src/testSteady/java") }
        getByName("bench") {
            java.srcDir("src/debug/java")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    // (0.35) The watch app the phone carries (assets/watch, release builds only) is itself a zip: stored, not squeezed again.
    androidResources { generateLocaleConfig = true; noCompress += "apk" }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
            // Optional mirror for Robolectric's Android jars (-Probolectric.repo=<url>) where Maven Central is rate-limited.
            all { t ->
                providers.gradleProperty("robolectric.repo").orNull?.let { t.systemProperty("robolectric.dependency.repo.url", it) }
                // Each test class in its own JVM: DataStore keeps one instance per file for the whole process.
                t.forkEvery = 1
                // (26 December 2026) Such a process lives some 15 seconds, and two fifths of all processor time went into the JVM's second
                // compiler, which only pays in long runs. Without it, and with the simple collector, 32 classes took 534 s of it, not 954 to 1,204.
                t.jvmArgs("-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC")
                // (0.31) On a machine with many cores, -PtestForks=N runs N test classes at once (the owner's PC:
                // tools/pc/gradle.sh). Unset, as on GitHub's small machines, one at a time.
                providers.gradleProperty("testForks").orNull?.toIntOrNull()?.let { t.maxParallelForks = it }
                // (26 December 2026) The drawings of ideas never built and of rules the app no longer has (test-drawings.txt) run only with
                // -Pdrawings: nobody looks at them after each change. All that asserts anything runs always.
                if (!providers.gradleProperty("drawings").isPresent) {
                    val old = file("test-drawings.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.replace('.', '/') }.toSet()
                    t.exclude { e -> e.path.substringBefore('$').removeSuffix(".class") in old }
                    t.doFirst { logger.lifecycle("${old.size} drawings of old ideas left out (-Pdrawings runs them)") }
                }
                // (10 December 2026, the owner: "make sure GitHub is not a bottleneck") -PtestShard=i/n runs only the test
                // classes that fall in share i of n (GitHub runs the n shares on n machines at once). Every class falls in
                // exactly one share (testShare below); a class's inner classes go with it.
                providers.gradleProperty("testShard").orNull?.split("/")?.map { it.trim().toInt() }?.let { (i, n) ->
                    val share = testShare(n)
                    t.exclude { e -> !e.isDirectory && e.name.endsWith(".class") && share(e.path.substringBefore('$').removeSuffix(".class")) != i }
                }
                // (0.34) The languages LanguageScreensTest draws: -Pnoor.langs=tr,ur or all (default: one per kind of writing).
                providers.gradleProperty("noor.langs").orNull?.let { t.systemProperty("noor.langs", it) }
                // (0.35) Conscrypt (the TLS keying material the adb pairing tests need on the JVM) reads a socket's host
                // through java.net's internals.
                t.jvmArgs("--add-opens=java.base/java.net=ALL-UNNAMED")
            }
        }
    }
}

kotlin { jvmToolchain(17) }

/**
 * (26 December 2026) Which share of [n] runs a test class ("com/noor/app/MainFlowTest"). By the name alone the shares' tests took
 * between 11 and 18 minutes, and everyone waits for the slowest. Now the classes go out by the seconds each took in a finished
 * run (test-seconds.txt; `tools/ci/phone_parts.py seconds` renews it): the longest first, always to the share that has the least
 * so far. A class that is not in the list goes by its name, as all did before. The same on every machine, and one share for each
 * class; `tools/ci/phone_parts.py check` holds that against what really ran.
 */
fun testShare(n: Int): (String) -> Int {
    val load = DoubleArray(n)
    val known = file("test-seconds.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(" ") }
        .sortedWith(compareByDescending<List<String>> { it[1].toDouble() }.thenBy { it[0] })
        // (Two seconds more for each: its own process has to start and end.)
        .associate { (c, s) -> val least = load.indices.minBy { load[it] }; load[least] += s.toDouble() + 2; c.replace('.', '/') to least }
    return { c -> known[c] ?: Math.floorMod(c.hashCode(), n) }
}

// (0.33) The Compose compiler's own account of the app (which classes it takes as stable, which composables it can
// skip), written to app/build/compose_compiler when asked for: -PcomposeReports=1. Changes nothing in the build.
composeCompiler {
    // (0.33) Immutable classes of Java and of the prayer engine that the compiler may take as stable (see the file).
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-stability.conf"))
    if (providers.gradleProperty("composeReports").isPresent) {
        reportsDestination = layout.buildDirectory.dir("compose_compiler")
        metricsDestination = layout.buildDirectory.dir("compose_compiler")
    }
}

/**
 * (0.27) The privacy policy the app shows (Settings → About Minhad → Privacy policy) is docs/PRIVACY.md itself, put into
 * the app's assets as `privacy/privacy.md` when the app is built: the page and the published policy cannot differ.
 */
abstract class PrivacyPolicyAsset : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val policy: RegularFileProperty
    @get:OutputDirectory abstract val out: DirectoryProperty
    @TaskAction fun copy() {
        val dir = out.get().asFile
        dir.deleteRecursively()
        policy.get().asFile.copyTo(dir.resolve("privacy/privacy.md"), overwrite = true)
    }
}
val privacyPolicyAsset = tasks.register<PrivacyPolicyAsset>("privacyPolicyAsset") {
    policy.set(rootProject.layout.projectDirectory.file("docs/PRIVACY.md"))
}
androidComponents {
    onVariants { v -> v.sources.assets?.addGeneratedSourceDirectory(privacyPolicyAsset, PrivacyPolicyAsset::out) }
    // (0.35) The release build carries the watch app (WatchApkAsset, below), which adds the watch APK's size to the phone
    // app: the owner's choice ("click one button ... even from the first time"). -Pminhad.carryWatchApp=false leaves it
    // out: the Watch page then takes the watch app from a Noor-watch.apk the user downloaded and picks (PickedWatchApp).
    // Debug and bench builds never carry it (their tests would otherwise build the watch's release first).
    if (providers.gradleProperty("minhad.carryWatchApp").orNull != "false")
        onVariants(selector().withBuildType("release")) { v -> v.sources.assets?.addGeneratedSourceDirectory(watchApkAsset, WatchApkAsset::out) }
}

/**
 * (0.35) The watch app, carried inside the phone app (the repository is private: the phone cannot download it), so the
 * phone can install it on the watch over Wi-Fi and update it over Bluetooth (docs/WATCH.md, "Installed from the
 * phone"). The watch's release build is copied to assets/watch/minhad-watch.apk with what the phone needs to know of it
 * without opening it (its package, version and SHA-256), read from the APK itself with the SDK's aapt2.
 */
abstract class WatchApkAsset : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val apk: RegularFileProperty
    @get:Input abstract val aapt2: Property<String>
    @get:Input abstract val expectedPackage: Property<String>
    @get:OutputDirectory abstract val out: DirectoryProperty
    @get:javax.inject.Inject abstract val exec: org.gradle.process.ExecOperations
    @TaskAction fun copy() {
        val dir = out.get().asFile
        dir.deleteRecursively()
        val w = dir.resolve("watch").apply { mkdirs() }
        val src = apk.get().asFile
        val badging = ByteArrayOutputStream()
        exec.exec { commandLine(aapt2.get(), "dump", "badging", src.absolutePath); standardOutput = badging }
        val line = badging.toString().lineSequence().first { it.startsWith("package:") }
        fun attr(n: String) = Regex("\\b$n='([^']*)'").find(line)?.groupValues?.get(1) ?: throw GradleException("aapt2 gave no $n for $src: $line")
        val pkg = attr("name")
        if (pkg != expectedPackage.get()) throw GradleException("The watch app is $pkg, not ${expectedPackage.get()}")
        val sha = MessageDigest.getInstance("SHA-256").let { md ->
            src.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
            md.digest().joinToString("") { "%02x".format(it) }
        }
        src.copyTo(w.resolve("minhad-watch.apk"), overwrite = true)
        w.resolve("minhad-watch.properties").writeText(
            "package=$pkg\nversionCode=${attr("versionCode")}\nversionName=${attr("versionName")}\nsize=${src.length()}\nsha256=$sha\n")
    }
}
val watchApkAsset = tasks.register<WatchApkAsset>("watchApkAsset") {
    dependsOn(":wear:assembleRelease")
    apk.set(rootProject.layout.projectDirectory.file("wear/build/outputs/apk/release/wear-release.apk"))
    expectedPackage.set("com.noor.smartwatch")
    aapt2.set(provider {
        val tools = android.sdkDirectory.resolve("build-tools").listFiles().orEmpty().filter { it.resolve("aapt2").isFile || it.resolve("aapt2.exe").isFile }
        val best = tools.maxByOrNull { d -> d.name.split('.', '-').map { it.toIntOrNull() ?: 0 }.fold(0L) { a, n -> a * 1000 + n } }
            ?: throw GradleException("No aapt2 in ${android.sdkDirectory}/build-tools")
        (best.resolve("aapt2").takeIf { it.isFile } ?: best.resolve("aapt2.exe")).absolutePath
    })
}

dependencies {
    implementation(project(":core:prayer"))
    implementation(project(":alerts"))
    implementation(project(":shared"))
    implementation(project(":face"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.splashscreen)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.play.services.wearable)
    implementation(libs.wear.remote.interactions)
    implementation(libs.androidx.concurrent.futures)
    // (0.18) Installs the baseline profile (src/main/baseline-prof.txt and the libraries' own) on phones the APK is
    // installed on by hand, so the code of the start and of the home screen is compiled ahead rather than interpreted.
    implementation(libs.androidx.profileinstaller)
    // (0.34) Support Minhad: Google Play's billing, used only by app/.../support (docs/SUPPORT_034_NOTES.md). The Java
    // library alone (its Kotlin extensions are built with a newer Kotlin than this project's).
    implementation(libs.play.billing)
    // (0.36) The weather map: MapLibre (BSD-2), drawing OpenFreeMap's vector tiles (docs/PRIVACY.md); the weather layers
    // on it are drawn by Minhad itself from Open-Meteo's grid (ui/weather/map).
    implementation(libs.maplibre)
    implementation(libs.okhttp)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.conscrypt.openjdk)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
