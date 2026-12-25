package com.noor.app.ui.watch

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.data.WatchNode
import com.noor.app.data.WatchSetupState
import com.noor.app.watchinstall.CarriedWatchApp
import com.noor.app.watchinstall.HostPort
import com.noor.app.watchinstall.WifiPairing
import com.noor.prayer.WatchReport
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * (25 December 2026) "Update" on a watch's card updates that watch. The quiet way over Wi-Fi goes to the one watch this phone
 * is paired with, and nothing says which of two that is: "Update" on the second watch's card installed Minhad on the first
 * one again, and the card said it was sent. Here the paired watch is a server that only counts who calls.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class UpdateTheTappedWatchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val calls = AtomicInteger()
    private lateinit var paired: ServerSocket

    @Before fun aPairedWatchOnTheWifi() {
        paired = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { runCatching { while (true) { paired.accept().close(); calls.incrementAndGet() } } }
    }
    @After fun end() { paired.close() }

    private fun report() = WatchReport(
        appVersionCode = 41, appVersionName = "0.34.0", sdkInt = 34, facePushSupported = true, faceBundledVersion = 0,
        faceInstalledVersion = null, faceActive = false, configReceivedAtMs = null, updatedAtMs = 1, updateLevel = 1,
    )

    /** Taps "Update" on the card of the last of [watches]; how often the paired watch was called for it. */
    private fun callsAfterUpdate(watches: List<WatchNode>): Int {
        val at = HostPort("127.0.0.1", paired.localPort)
        WifiPairing(rule.activity).remember(at)
        val vm = ViewModelProvider(rule.activity)[WatchInstallViewModel::class.java]
        @Suppress("UNCHECKED_CAST")
        fun <T> set(name: String, value: T) { (WatchInstallViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }.get(vm) as MutableStateFlow<T>).value = value }
        fun settle(ms: Long, until: () -> Boolean = { false }) {
            val end = System.nanoTime() + ms * 1_000_000
            while (System.nanoTime() < end && !until()) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(20) }
        }
        // (The page's own start ends first: it reads whether a watch is paired and which watch app the phone carries (a test
        // build carries none), and would put its answer over the one below.)
        settle(10_000) { vm.paired.value && (vm.fromFile.value || vm.carried.value != null) }
        assertEquals("paired, and the carried app looked for", true to true, vm.paired.value to (vm.fromFile.value || vm.carried.value != null))
        set("_carried", CarriedWatchApp("com.noor.smartwatch", 42, "0.35.0", 12_400_000, "ab".repeat(32)))
        set("_wifi", WifiState(connectAt = at))
        val state = WatchSetupState(wearUnavailable = false, connected = watches, withNoor = watches.map { it.id }.toSet(), reports = watches.associate { it.id to report() })
        rule.setContent { NoorTheme(ThemeMode.DARK) { Column { WatchInstallSection(state, Formatter(false, Numerals.WESTERN, TimeFormat.H12, uiWords())) {} } } }
        settle(300)
        val buttons = rule.onAllNodesWithText(rule.activity.getString(R.string.wi_bt_button))
        assertEquals("one Update for each watch", watches.size, buttons.fetchSemanticsNodes().size)
        buttons[watches.size - 1].performClick()
        settle(8_000) { vm.sends.value[watches.last().id].let { it is BluetoothSend.Failed || it is BluetoothSend.Sent } }
        assertEquals("only the tapped watch is spoken of", setOf(watches.last().id), vm.sends.value.keys)
        return calls.get()
    }

    @Test fun theOnlyWatchIsUpdatedTheQuietWay() {
        assertEquals(1, callsAfterUpdate(listOf(WatchNode("n1", "Galaxy Watch7"))))
    }

    @Test fun theSecondWatchsUpdateDoesNotGoToThePairedOne() {
        assertEquals("the paired watch was called for the other's update", 0, callsAfterUpdate(listOf(WatchNode("n1", "Galaxy Watch7"), WatchNode("n2", "Galaxy Watch5 Pro"))))
    }
}
