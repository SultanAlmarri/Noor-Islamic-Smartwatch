package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.watch.BluetoothOffer
import com.noor.app.ui.watch.BluetoothSend
import com.noor.app.ui.watch.WatchFileCard
import com.noor.app.ui.watch.WatchUpdateCard
import com.noor.app.ui.watch.WifiInstallCard
import com.noor.app.ui.watch.WifiInstallContent
import com.noor.app.ui.watch.WifiOffer
import com.noor.app.ui.watch.WifiState
import com.noor.app.ui.watch.WifiStep
import com.noor.app.util.Formatter
import com.noor.app.watchinstall.CarriedWatchApp
import com.noor.app.watchinstall.HostPort
import com.noor.app.watchinstall.WifiInstaller
import com.noor.prayer.WatchReport
import com.noor.prayer.WatchUpdate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.35) "Install on watch" and "Update watch" on the Watch page: its cards and the Wi-Fi install's steps, in English and
 * Arabic, to `build/design/watch_install_*.png` (software renders, for the layout; nothing here talks to a watch).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WatchInstallDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun installAndUpdate() {
        val app = CarriedWatchApp("com.noor.smartwatch", 42, "0.35.0", 12_400_000, "ab".repeat(32))
        fun report(state: String? = null) = WatchReport(
            appVersionCode = 41, appVersionName = "0.34.0", sdkInt = 34, facePushSupported = true, faceBundledVersion = 0,
            faceInstalledVersion = null, faceActive = false, configReceivedAtMs = null, updatedAtMs = 1,
            updateLevel = 1, updateState = state, updateVersion = 42,
        )
        val h = RenderHarness(rule)
        // The cards, one under another: every state the page can show for one watch.
        h.screen = { pad ->
            val f = Formatter(isArabicUi(), Numerals.WESTERN, TimeFormat.H12, uiWords())
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val o = BluetoothOffer("n1", "Galaxy Watch5 Pro", report())
                WatchUpdateCard(o, app, null, f, 0, {}, {})
                WatchUpdateCard(o, app, BluetoothSend.Sending(0.4f), f, 0, {}, {})
                WatchUpdateCard(o.copy(report = report(WatchUpdate.CONSENT)), app, BluetoothSend.Sent(0), f, 0, {}, {})
                WifiInstallCard(WifiOffer(update = false, watchVersion = null), app, f, oldPhone = false, {}, {})
                WifiInstallCard(WifiOffer(update = true, watchVersion = "0.34.0"), app, f, oldPhone = false, {}, {})
            }
        }
        h.start()
        h.shot("watch_install_cards_en", "Show on watch")
        h.arabic = true; h.shot("watch_install_cards_ar")

        // A phone app that carries no watch app: the file the user downloads and chooses.
        h.screen = { pad ->
            val f = Formatter(isArabicUi(), Numerals.WESTERN, TimeFormat.H12, uiWords())
            Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WatchFileCard(null, wrong = false, f) {}
                WatchFileCard(null, wrong = true, f) {}
                WatchFileCard(app, wrong = false, f) {}
            }
        }
        h.arabic = false; h.shot("watch_install_file_en", "Choose Noor-watch.apk")
        h.arabic = true; h.shot("watch_install_file_ar")

        // The Wi-Fi install's steps: ready (the watch found), sending, failed, done.
        val steps = listOf(
            "ready" to (WifiState(pairAt = HostPort("192.168.1.23", 41111)) to false),
            // Paired before, Wireless debugging in sight: no code.
            "paired" to (WifiState(connectAt = HostPort("192.168.1.23", 37159)) to true),
            "sending" to (WifiState(step = WifiStep.Working(WifiInstaller.Step.Sending(0.62f))) to false),
            "wrong_code" to (WifiState(step = WifiStep.Failed(WifiInstaller.Failure.WRONG_CODE, "")) to false),
            "forgotten" to (WifiState(step = WifiStep.Failed(WifiInstaller.Failure.NOT_PAIRED, "", wasPaired = true)) to false),
            "done" to (WifiState(step = WifiStep.Done) to true),
        )
        for (arabic in listOf(false, true)) {
            h.arabic = arabic
            for ((name, sp) in steps) {
                val (s, paired) = sp
                h.screen = { pad ->
                    val f = Formatter(isArabicUi(), Numerals.WESTERN, TimeFormat.H12, uiWords())
                    Column(Modifier.fillMaxSize().padding(pad)) { WifiInstallContent(s, f, paired, { _, _, _ -> }, {}, {}, {}) }
                }
                h.shot("watch_install_wifi_${name}_${if (arabic) "ar" else "en"}")
            }
        }
    }
}
