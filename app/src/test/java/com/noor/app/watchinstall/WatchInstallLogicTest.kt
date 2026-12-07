package com.noor.app.watchinstall

import com.noor.app.data.WatchNode
import com.noor.app.data.WatchSetupState
import com.noor.app.ui.watch.InstallOffers
import com.noor.app.ui.watch.WifiOffer
import com.noor.prayer.WatchReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.35: the phone's side of putting Minhad on the watch, apart from the network: what it carries, offers, and finds. */
class WatchInstallLogicTest {
    private val sha = "ab".repeat(32)
    private val carried = CarriedWatchApp("com.noor.smartwatch", 42, "0.35.0", 12_000_000, sha)

    @Test fun theCarriedWatchAppIsDescribedInFull() {
        val text = "package=com.noor.smartwatch\nversionCode=42\nversionName=0.35.0\nsize=12000000\nsha256=$sha\n"
        assertEquals(carried, CarriedWatchApp.parse(text))
        // Anything missing or wrong: none (the page then offers nothing rather than a broken file).
        assertNull(CarriedWatchApp.parse(text.replace("package=com.noor.smartwatch", "package=")))
        assertNull(CarriedWatchApp.parse(text.replace("versionCode=42", "versionCode=x")))
        assertNull(CarriedWatchApp.parse(text.replace("size=12000000", "size=0")))
        assertNull(CarriedWatchApp.parse(text.replace(sha, sha.drop(2))))
        assertNull(CarriedWatchApp.parse(""))
    }

    @Test fun aChosenFileIsMinhadsWatchAppOrNothing() {
        val key = setOf("k".repeat(64)); val watch = setOf("android.hardware.type.watch")
        assertTrue(PickedWatchApp.accept("com.noor.smartwatch", "com.noor.smartwatch", watch, key, key))
        // Noor-phone.apk: the same package and key, but not for watches.
        assertFalse(PickedWatchApp.accept("com.noor.smartwatch", "com.noor.smartwatch", emptySet(), key, key))
        // Another app, another key, no key, or not readable.
        assertFalse(PickedWatchApp.accept("com.example.watch", "com.noor.smartwatch", watch, key, key))
        assertFalse(PickedWatchApp.accept("com.noor.smartwatch", "com.noor.smartwatch", watch, setOf("x".repeat(64)), key))
        assertFalse(PickedWatchApp.accept("com.noor.smartwatch", "com.noor.smartwatch", watch, emptySet(), emptySet()))
        assertFalse(PickedWatchApp.accept(null, "com.noor.smartwatch", watch, key, key))
    }

    @Test fun addressesAsTheWatchShowsThem() {
        assertEquals(HostPort("192.168.1.23", 37159), HostPort.parse("192.168.1.23:37159"))
        assertEquals(HostPort("192.168.1.23", 37159), HostPort.parse(" 192.168.1.23 : 37159 "))
        // Typed with Arabic-Indic digits and an Arabic decimal sign.
        assertEquals(HostPort("192.168.1.23", 37159), HostPort.parse("١٩٢٫١٦٨٫١٫٢٣:٣٧١٥٩"))
        assertEquals(HostPort("fe80::1%wlan0", 5555), HostPort.parse("[fe80::1%wlan0]:5555"))
        for (bad in listOf("", "192.168.1.23", "192.168.1.300:5555", "192.168.1.23:0", "192.168.1.23:70000", "watch:5555", "1.2.3:5555")) {
            assertNull(bad, HostPort.parse(bad))
        }
    }

    @Test fun thePairingAndConnectServicesOfOneWatch() {
        val pair = WatchFinder.Found(WatchFinder.Kind.PAIRING, "adb-x", HostPort("192.168.1.23", 41111))
        val connect = WatchFinder.Found(WatchFinder.Kind.CONNECT, "adb-x", HostPort("192.168.1.23", 37159))
        val other = WatchFinder.Found(WatchFinder.Kind.CONNECT, "adb-y", HostPort("192.168.1.40", 5555))
        assertEquals(pair.at to connect.at, WatchFinder.choose(listOf(other, connect, pair)))
        // Pairing in sight, its connect service not yet: no guess at another device's.
        assertEquals(pair.at to null, WatchFinder.choose(listOf(pair, other)))
        // Paired before (no pairing service): the only connect service there is, never one of two.
        assertEquals(null to connect.at, WatchFinder.choose(listOf(connect)))
        assertEquals(null to null, WatchFinder.choose(listOf(connect, other)))
        assertEquals(null to null, WatchFinder.choose(emptyList()))
    }

    private fun report(code: Long, level: Int?) = WatchReport(
        appVersionCode = code, appVersionName = "0.$code.0", sdkInt = 34, facePushSupported = false, faceBundledVersion = 0,
        faceInstalledVersion = null, faceActive = false, configReceivedAtMs = null, updatedAtMs = 1, updateLevel = level,
    )

    @Test fun whatThePageOffers() {
        val watch = WatchNode("n1", "Galaxy Watch5 Pro")
        fun state(withNoor: Set<String>, reports: Map<String, WatchReport>, connected: List<WatchNode> = listOf(watch)) =
            WatchSetupState(wearUnavailable = false, connected = connected, withNoor = withNoor, reports = reports)

        // Nothing carried (a debug build) or nothing known yet: nothing.
        assertEquals(InstallOffers.NONE, InstallOffers.of(state(setOf("n1"), mapOf("n1" to report(41, 1))), null))
        assertEquals(InstallOffers.NONE, InstallOffers.of(null, carried))
        // A watch in reach without Minhad: install over Wi-Fi.
        assertEquals(InstallOffers(emptyList(), WifiOffer(update = false, watchVersion = null)), InstallOffers.of(state(emptySet(), emptyMap()), carried))
        // Minhad 0.34 on it (no update level): only Wi-Fi can update it.
        assertEquals(InstallOffers(emptyList(), WifiOffer(update = true, watchVersion = "0.41.0")), InstallOffers.of(state(setOf("n1"), mapOf("n1" to report(41, null))), carried))
        // Minhad 0.35 or later, older than the phone's: over Bluetooth.
        val bt = InstallOffers.of(state(setOf("n1"), mapOf("n1" to report(41, 1))), carried)
        assertEquals(listOf("n1"), bt.bluetooth.map { it.nodeId }); assertNull(bt.wifi)
        // Up to date: nothing.
        assertEquals(InstallOffers(emptyList(), null), InstallOffers.of(state(setOf("n1"), mapOf("n1" to report(42, 1))), carried))
        // No watch in reach and none known: Wi-Fi is offered (the phone cannot tell whether a watch is near).
        assertTrue(InstallOffers.of(state(emptySet(), emptyMap(), connected = emptyList()), carried).wifi != null)
    }
}
