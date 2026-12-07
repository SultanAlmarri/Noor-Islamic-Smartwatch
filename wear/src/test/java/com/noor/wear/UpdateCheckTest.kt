package com.noor.wear

import com.noor.prayer.WatchUpdate
import com.noor.wear.update.ApkCheck
import com.noor.wear.update.ApkCheck.Verdict
import com.noor.wear.update.UpdateView
import org.junit.Assert.assertEquals
import org.junit.Test

/** 0.35: what the watch accepts from the phone as an update of itself, and what its update screen then shows. */
class UpdateCheckTest {
    private val key = setOf("a".repeat(64))
    private val running = ApkCheck.App("com.noor.smartwatch", 41, key)

    @Test fun onlyANewerMinhadSignedWithItsKey() {
        assertEquals(Verdict.OK, ApkCheck.verdict(running, running.copy(versionCode = 42), announced = 42))
        // Android could not read it (cut short, not an app).
        assertEquals(Verdict.UNREADABLE, ApkCheck.verdict(running, null, 42))
        // Another app, whatever else it is.
        assertEquals(Verdict.OTHER_APP, ApkCheck.verdict(running, running.copy(packageName = "com.example.x", versionCode = 42), 42))
        // Minhad's name with another key (or none, or one more).
        assertEquals(Verdict.OTHER_SIGNATURE, ApkCheck.verdict(running, running.copy(versionCode = 42, signers = setOf("b".repeat(64))), 42))
        assertEquals(Verdict.OTHER_SIGNATURE, ApkCheck.verdict(running, running.copy(versionCode = 42, signers = emptySet()), 42))
        assertEquals(Verdict.OTHER_SIGNATURE, ApkCheck.verdict(running, running.copy(versionCode = 42, signers = key + "c".repeat(64)), 42))
        // Not newer: the same version or an older one is never installed over this one.
        assertEquals(Verdict.NOT_NEWER, ApkCheck.verdict(running, running, 41))
        assertEquals(Verdict.NOT_NEWER, ApkCheck.verdict(running, running.copy(versionCode = 40), 40))
        // Newer, but not the version the phone announced.
        assertEquals(Verdict.NOT_ANNOUNCED, ApkCheck.verdict(running, running.copy(versionCode = 43), 42))
    }

    @Test fun theScreenShowsOneThingToDo() {
        assertEquals(UpdateView.NOTHING, UpdateView.of(null, waiting = false, canInstall = true))
        assertEquals(UpdateView.CONSENT, UpdateView.of(WatchUpdate.CONSENT, waiting = true, canInstall = false))
        // Leave given since: ready (the screen then installs at once).
        assertEquals(UpdateView.READY, UpdateView.of(WatchUpdate.CONSENT, waiting = true, canInstall = true))
        assertEquals(UpdateView.READY, UpdateView.of(WatchUpdate.CONFIRM, waiting = true, canInstall = true))
        assertEquals(UpdateView.FAILED, UpdateView.of(WatchUpdate.FAILED, waiting = true, canInstall = true))
        // The leave taken back after a failure: asked for again before anything else.
        assertEquals(UpdateView.CONSENT, UpdateView.of(WatchUpdate.FAILED, waiting = true, canInstall = false))
        assertEquals(UpdateView.INSTALLING, UpdateView.of(WatchUpdate.INSTALLING, waiting = true, canInstall = true))
        assertEquals(UpdateView.REFUSED, UpdateView.of(WatchUpdate.REFUSED, waiting = false, canInstall = true))
        // A failed receive leaves no file: nothing to install (the phone offers to send it again).
        assertEquals(UpdateView.NOTHING, UpdateView.of(WatchUpdate.FAILED, waiting = false, canInstall = true))
    }
}
