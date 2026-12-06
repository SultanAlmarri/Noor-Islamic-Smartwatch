package com.noor.app.perf

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import java.io.FileDescriptor

/**
 * (0.33) What the phone app's main thread does, counted, for the tests that keep it light (no phone here: Robolectric
 * runs the app's real code on a desktop JVM; the counts are exact, the times are a desktop's and only compare builds).
 *
 * - [Compositions]: every composable function and composable lambda whose body runs, by name. The Compose compiler
 *   puts a trace marker at the head of each one ("com.noor.app.ui.today.LiveCountdown (TodayScreen.kt:812)"), which is
 *   not reached when the function is skipped: the names counted are exactly what was composed again.
 * - [MainThreadFiles]: every file the main thread opens, asks about, lists, writes or deletes, with the app's own
 *   code that asked: what Android's StrictMode reports on a phone as a disk read or write on the main thread.
 */
@OptIn(InternalComposeTracingApi::class)
object Compositions : CompositionTracer {
    @Volatile private var on = false
    private val counts = LinkedHashMap<String, Int>()

    override fun isTraceInProgress(): Boolean = on
    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { synchronized(counts) { counts[info] = (counts[info] ?: 0) + 1 } }
    override fun traceEventEnd() {}

    fun install() { Composer.setTracer(this); on = true }

    /** What was composed since the last call (name → times), and starts counting afresh. */
    fun take(): Map<String, Int> = synchronized(counts) { LinkedHashMap(counts).also { counts.clear() } }

    /** The marker without its file and line: "com.noor.app.ui.today.LiveCountdown". */
    fun name(info: String): String = info.substringBefore(" (")
    /** Whether a marker is the app's own code (not Compose's, Material's or AndroidX's). */
    fun ours(info: String): Boolean = info.startsWith("com.noor.")
}

/** One file the main thread touched. */
data class FileTouch(
    /** "file": a file of the app's own storage; "asset": an asset opened by the app's code; "library": no code of the app in the stack. */
    val kind: String,
    val write: Boolean,
    val path: String,
    /** The app's code nearest to the disk ("com.noor.app.data.TimetableUpdater.<init>:26"), or the library's. */
    val by: String,
    /** Android's or Java's call it went through ("android.app.ContextImpl.getSharedPreferences"). */
    val through: String,
    /** Every class on the way, from the disk outwards (to ask "did WorkManager do this?"). */
    val trace: String = "",
) {
    override fun toString() = "${if (write) "write" else "read"} [$kind] $by → $through  ($path)"
}

/**
 * The main thread's use of the disk, seen through Java's security manager (every way of opening, asking about, listing,
 * writing or deleting a file passes it). Not counted, as StrictMode does not count them on a phone either or as they do
 * not exist there: the loading of classes (a desktop JVM reads them from jars), Android's resources (strings, drawables,
 * fonts: every app reads those on the main thread, from the APK already mapped into memory) and Robolectric's own files.
 */
@Suppress("DEPRECATION", "removal")
object MainThreadFiles : SecurityManager() {
    @Volatile private var main: Thread? = null
    @Volatile var watching = false
    /**
     * Whether [com.noor.app.NoorApplication.onCreate] was seen at work (it loads its classes, which a desktop JVM reads
     * from files): the proof that the watch was in place before the app started, not after.
     */
    @Volatile var sawTheAppStart = false
        private set
    private val busy = ThreadLocal<Boolean>()
    private val seen = ArrayList<FileTouch>()

    fun install(mainThread: Thread = Thread.currentThread()) {
        main = mainThread
        if (System.getSecurityManager() !== this) System.setSecurityManager(this)
        watching = true
    }

    fun take(): List<FileTouch> = synchronized(seen) { ArrayList(seen).also { seen.clear() } }

    /** The touches that are the app's own doing: its files and the assets its code opens. */
    fun ours(all: List<FileTouch>): List<FileTouch> = all.filter { it.kind == "file" || it.kind == "asset" }

    override fun checkPermission(perm: java.security.Permission?) {}
    override fun checkPermission(perm: java.security.Permission?, context: Any?) {}
    override fun checkRead(file: String?) = note(file, false)
    override fun checkRead(file: String?, context: Any?) = note(file, false)
    override fun checkRead(fd: FileDescriptor?) {}
    override fun checkWrite(file: String?) = note(file, true)
    override fun checkWrite(fd: FileDescriptor?) {}
    override fun checkDelete(file: String?) = note(file, true)

    private val loaders = arrayOf(
        "java.lang.ClassLoader", "java.net.URLClassLoader", "jdk.internal.loader.", "org.robolectric.internal.bytecode.",
        "java.lang.Class.", "java.util.ServiceLoader", "java.lang.invoke.", "java.util.ResourceBundle", "sun.util.", "java.util.zip.", "java.util.jar.",
        "java.lang.Runtime.load", "java.lang.System.load", "org.robolectric.nativeruntime.", "org.robolectric.util.TempDirectory", "org.conscrypt.",
    )
    private val resources = arrayOf(
        "android.content.res.Resources", "android.content.res.ResourcesImpl", "android.content.res.TypedArray", "android.graphics.Typeface",
        "android.graphics.fonts.", "android.graphics.text.", "androidx.compose.ui.res.", "androidx.compose.ui.text.font.", "androidx.core.content.res.",
        "android.app.ResourcesManager", "android.app.LoadedApk", "android.content.res.ApkAssets", "android.view.LayoutInflater", "android.graphics.drawable.",
    )

    private fun note(path: String?, write: Boolean) {
        if (!watching || path == null || Thread.currentThread() !== main || busy.get() == true) return
        busy.set(true)
        try {
            val stack = Throwable().stackTrace
            if (!sawTheAppStart && stack.any { it.className == "com.noor.app.NoorApplication" && it.methodName == "onCreate" }) sawTheAppStart = true
            var through: String? = null
            var by: String? = null
            var library: String? = null
            var asset = false
            for (e in stack) {
                val c = e.className
                val at = "$c.${e.methodName}"
                if (c == MainThreadFiles::class.java.name || c.startsWith("java.lang.SecurityManager")) continue
                if (loaders.any { at.startsWith(it) }) return
                if (resources.any { c.startsWith(it) }) return
                if (c.startsWith("com.noor.")) {
                    // (The tests' own setting up is not the app's doing.)
                    if (c.contains(".perf.") || c.substringAfterLast('.').substringBefore('$').endsWith("Test")) return
                    by = "$at:${e.lineNumber}"; break
                }
                if (c == "android.content.res.AssetManager" && e.methodName.startsWith("open")) asset = true
                if (through == null && (c.startsWith("android.") || c.startsWith("androidx.") || c.startsWith("com.google.") || c.startsWith("kotlinx."))) through = at
                if (library == null && (c.startsWith("androidx.") || c.startsWith("com.google.android.") || c.startsWith("kotlinx."))) library = "$at:${e.lineNumber}"
                // (Robolectric's own workings and the test's: the rule's set-up, the activity scenario, the looper.)
                if (c.startsWith("org.junit.") || c.startsWith("org.robolectric.internal.") || c.startsWith("org.robolectric.RobolectricTestRunner")) break
            }
            if (by == null && library == null) return
            val t = FileTouch(if (by == null) "library" else if (asset) "asset" else "file", write, path, by ?: library!!, through ?: "java.io",
                stack.asSequence().map { it.className }.distinct().take(60).joinToString(" "))
            synchronized(seen) { seen += t }
        } finally {
            busy.set(false)
        }
    }
}

/**
 * Puts the counters in place before anything of the app runs (ordered before the Compose rule: with Robolectric's lazy
 * application, before [com.noor.app.NoorApplication.onCreate] too).
 */
class ProbesRule(private val files: Boolean = true) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            Compositions.install()
            if (files) MainThreadFiles.install()
            try { base.evaluate() } finally { MainThreadFiles.watching = false }
        }
    }
}

/** Where the measured numbers are written (app/build/perf), one file per test, for the notes. */
object PerfReport {
    private val dir = File("build/perf").apply { mkdirs() }
    fun write(name: String, text: String) { File(dir, "$name.txt").writeText(text); println(text) }
}

/** The app's composables among [counts], most often first, as lines of text. */
fun describe(counts: Map<String, Int>, oursOnly: Boolean = true): String =
    counts.entries.filter { !oursOnly || Compositions.ours(it.key) }.sortedByDescending { it.value }.joinToString("\n") { "    ${it.value} × ${it.key}" }

/**
 * The CPU time the calling thread has used (ns): what the thread itself worked, without its waits. (Through reflection:
 * the unit tests are compiled against Android's classes, which have no java.lang.management; the JVM they run on has.)
 */
class MainThreadCpu {
    private val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
    private val read = Class.forName("java.lang.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime")
    fun nanos(): Long = read.invoke(bean) as Long
}
