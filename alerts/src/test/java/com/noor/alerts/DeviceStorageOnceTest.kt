package com.noor.alerts

import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (Alerts audit, 16 December 2026) The alerts' preference files are opened through the app's device-protected storage
 * ([AlertStore.deviceContext]) made once per process. Made afresh at every call, as until then, every opening looked for
 * the folder on the disk again (`File.exists`), on the main thread too: in AlertReceiver.onReceive's claims, at the
 * player's start and at its end. StrictMode on the bench build counted some twenty such reads in each Adhan, 1 to 80 ms
 * each on a busy emulator (an ANR there was looked into: the system itself was frozen, but each read is a wait the main
 * thread need not have).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class DeviceStorageOnceTest {
    private val app get() = RuntimeEnvironment.getApplication() as TestHostApp

    /** Counts the files this thread looks at (Android's own code does it through java.io.File, as on a phone). */
    private class Looks : SecurityManager() {
        val thread: Thread = Thread.currentThread()
        @Volatile var on = false
        val paths = ArrayList<String>()
        override fun checkRead(file: String) { if (on && Thread.currentThread() === thread) synchronized(paths) { paths += file } }
        override fun checkPermission(perm: java.security.Permission) {}
        override fun checkPermission(perm: java.security.Permission, context: Any?) {}
    }

    @Suppress("DEPRECATION")
    @Test fun thePreferencesFolderIsLookedForOnce() {
        assertSame("one device-protected storage per process", AlertStore.deviceContext(app), AlertStore.deviceContext(app))
        assertTrue(AlertStore.deviceContext(app).isDeviceProtectedStorage)
        val today = LocalDate.now()
        // Opened once (the file read into memory, as Android does once per process).
        AlertStore.isHandled(app, Prayer.FAJR, today)
        val looks = Looks()
        val before = System.getSecurityManager()
        System.setSecurityManager(looks)
        try {
            looks.on = true
            // What the receiver and the player do at each alert: the store looked at again and again.
            repeat(10) { AlertStore.isHandled(app, Prayer.FAJR, today); AlertStore.inFlight(Prayer.FAJR, today) }
            looks.on = false
        } finally {
            System.setSecurityManager(before)
        }
        val seen = synchronized(looks.paths) { looks.paths.toList() }
        assertEquals("files looked at on this thread, ten readings of the store after the first:\n" + seen.groupingBy { it }.eachCount().entries.joinToString("\n"), 0, seen.size)
    }
}
