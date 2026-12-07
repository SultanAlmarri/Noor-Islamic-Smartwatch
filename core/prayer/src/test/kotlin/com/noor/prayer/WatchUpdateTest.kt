package com.noor.prayer

import com.noor.prayer.WatchUpdate.Offer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 0.35: when the phone offers to install or update Minhad on a watch, and how the watch reports it. */
class WatchUpdateTest {
    @Test fun offer() {
        // The phone carries no watch app (a debug build, a build from Google Play): nothing.
        assertEquals(Offer.NONE, WatchUpdate.offer(hasMinhad = false, watchCode = null, watchLevel = null, carriedCode = null))
        assertEquals(Offer.NONE, WatchUpdate.offer(true, 41, null, null))
        // No Minhad on the watch: installed over Wi-Fi.
        assertEquals(Offer.WIFI, WatchUpdate.offer(false, null, null, 42))
        // Minhad there, but its report not seen yet: wait for it (never offer on a guess).
        assertEquals(Offer.NONE, WatchUpdate.offer(true, null, null, 42))
        // Up to date, or newer than the phone's (a newer watch app from elsewhere is never replaced by an older one).
        assertEquals(Offer.NONE, WatchUpdate.offer(true, 42, 1, 42))
        assertEquals(Offer.NONE, WatchUpdate.offer(true, 43, 1, 42))
        // Older, and it takes updates from the phone: over Bluetooth.
        assertEquals(Offer.BLUETOOTH, WatchUpdate.offer(true, 41, 1, 42))
        assertEquals(Offer.BLUETOOTH, WatchUpdate.offer(true, 41, 2, 42))
        // Older, and from before 0.35 (no level reported): only Wi-Fi can put the new one on.
        assertEquals(Offer.WIFI, WatchUpdate.offer(true, 41, null, 42))
        assertEquals(Offer.WIFI, WatchUpdate.offer(true, 41, 0, 42))
    }

    @Test fun channelPath() {
        val sha = "0123456789abcdef".repeat(4)
        assertEquals("/noor/apk/42/$sha", WatchUpdate.channelPath(42, sha.uppercase()))
        assertEquals(42L, WatchUpdate.versionOf("/noor/apk/42/$sha"))
        assertEquals(sha, WatchUpdate.sha256Of("/noor/apk/42/$sha"))
        assertNull(WatchUpdate.versionOf("/noor/sound/x/ogg"))
        assertNull(WatchUpdate.versionOf("/noor/apk/"))
        // Without the file's digest, or with a broken one, it is not an update (the watch could not tell it whole).
        assertNull(WatchUpdate.versionOf("/noor/apk/42"))
        assertNull(WatchUpdate.versionOf("/noor/apk/42/" + sha.dropLast(1)))
        assertNull(WatchUpdate.versionOf("/noor/apk/42/" + sha.uppercase()))
        assertNull(WatchUpdate.versionOf("/noor/apk/42/$sha/x"))
        assertNull(WatchUpdate.versionOf("/noor/apk/-3/$sha"))
        assertNull(WatchUpdate.versionOf("/noor/apk/x/$sha"))
    }

    @Test fun reportCarriesTheUpdate() {
        val r = WatchReport(41, "0.35.0", 34, false, 0, null, false, null, 1, updateLevel = 1, updateState = WatchUpdate.CONSENT, updateVersion = 42)
        val back = WatchReport.decode(r.encode())!!
        assertEquals(1, back.updateLevel)
        assertEquals(WatchUpdate.CONSENT, back.updateState)
        assertEquals(42L, back.updateVersion)
        // A report from a watch app of 0.34 says nothing of updates.
        val old = WatchReport.decode(WatchReport(41, "0.34.0", 34, false, 0, null, false, null, 1).encode())!!
        assertNull(old.updateLevel); assertNull(old.updateState); assertNull(old.updateVersion)
        // An unknown state is dropped, not shown.
        assertNull(WatchReport.decode(r.encode().replace("updState=consent", "updState=whatever"))!!.updateState)
    }
}
