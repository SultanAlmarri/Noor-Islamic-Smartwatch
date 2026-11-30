package com.noor.app.perf

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.experimental.LazyApplication

/**
 * (0.33) The start never waits for the disk on the main thread: not while the app's parts are made
 * ([NoorApplication.onCreate]), and not from the launch to the home screen with its opening played. Until 0.32 Android's
 * StrictMode counted disk reads and writes there at every start (the timetable updater's preference file, the imported
 * sounds' folder, the home sky's preference file read while the first frame was composed, and WorkManager's own start,
 * with its database, before the app's). Each is a moment the first frame may wait for a slow or busy disk.
 *
 * How: the app is made by the test itself, after a watch on every file the main thread touches is in place
 * ([MainThreadFiles]; Robolectric's lazy application). The app's real code on a desktop JVM, Android 14's own
 * `ContextImpl` under it: what is counted here is what StrictMode counts on a phone, but it is not a phone
 * (tools/devicetest/smooth.sh lists StrictMode's own count on an emulator). One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
@LazyApplication(LazyApplication.LazyLoad.ON)
class ColdStartMainThreadTest {
    @get:Rule(order = 0) val probes = ProbesRule()
    @get:Rule(order = 1) val rule = createEmptyComposeRule()

    private fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun list(touches: List<FileTouch>) = touches.groupingBy { it.toString() }.eachCount().entries.joinToString("\n") { "  ${it.value} × ${it.key}" }

    @Test fun theStartNeverTouchesTheDiskOnTheMainThread() {
        com.noor.app.sky.RealSky.forceOff = true
        Opening.playedInThisProcess = false
        val report = StringBuilder()

        // 1. The app's own start. (Everything the watch has seen so far is counted: were the app made earlier than
        // here, by a test rule, its start would still be in the count.)
        val began = System.nanoTime()
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val startMs = (System.nanoTime() - began) / 1e6
        val atStart = MainThreadFiles.take()
        assertTrue("The app was made before the watch was in place: its start was not seen", MainThreadFiles.sawTheAppStart)
        report.append("Application.onCreate: %.0f ms on a desktop JVM; files touched on the main thread: the app's %d, libraries' %d\n".format(
            startMs, MainThreadFiles.ours(atStart).size, atStart.size - MainThreadFiles.ours(atStart).size)).append(list(atStart)).append('\n')
        assertEquals("The app's start touched the disk on the main thread:\n" + list(MainThreadFiles.ours(atStart)), 0, MainThreadFiles.ours(atStart).size)
        // WorkManager is no longer made ready on the main thread before the app (nor by the app's own start).
        val work = atStart.filter { "androidx.work." in it.trace }
        assertEquals("WorkManager was made ready on the main thread at the start:\n" + list(work), 0, work.size)

        // (Its entry is out of the start-up provider; the other libraries' entries are still there.)
        val startup = app.packageManager.getProviderInfo(android.content.ComponentName(app, "androidx.startup.InitializationProvider"), android.content.pm.PackageManager.GET_META_DATA).metaData
        assertFalse("WorkManager is still made ready by the start-up provider", startup.containsKey("androidx.work.WorkManagerInitializer"))
        assertTrue("the profile installer's entry was lost: ${startup.keySet()}", startup.containsKey("androidx.profileinstaller.ProfileInstallerInitializer"))
        assertTrue("the lifecycle's entry was lost: ${startup.keySet()}", startup.containsKey("androidx.lifecycle.ProcessLifecycleInitializer"))

        // 2. From the launch to the home screen, its opening played.
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        MainThreadFiles.take()
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(60_000) {
                rule.onAllNodes(hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isNotEmpty() && seen("Maghrib")
            }
            rule.mainClock.advanceTimeBy(5_000); rule.waitForIdle()
            val atHome = MainThreadFiles.take()
            report.append("The launch to the home screen: files touched on the main thread: the app's %d, libraries' %d\n".format(
                MainThreadFiles.ours(atHome).size, atHome.size - MainThreadFiles.ours(atHome).size)).append(list(atHome)).append('\n')
            // The app's own files (preferences, its folders): never. The pictures and tables the sky itself reads from the
            // app's assets as it first draws are listed in the report (they are the renderer's, read once and kept).
            val files = atHome.filter { it.kind == "file" }
            assertEquals("The launch to the home screen touched the app's files on the main thread:\n" + list(files), 0, files.size)
        }

        // 3. WorkManager is still made ready, a moment after the start, off the main thread (the six-hourly location
        // refresh is scheduled or cancelled at every start, as before).
        val until = System.currentTimeMillis() + 20_000
        while (!androidx.work.WorkManager.isInitialized() && System.currentTimeMillis() < until) Thread.sleep(50)
        assertTrue("WorkManager was never made ready", androidx.work.WorkManager.isInitialized())
        val late = MainThreadFiles.take().filter { "androidx.work." in it.trace }
        assertEquals("WorkManager was made ready on the main thread:\n" + list(late), 0, late.size)

        PerfReport.write("cold-start", report.toString())
    }
}
