package com.noor.wear

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
import com.noor.prayer.HijriDate
import com.noor.wear.data.ConfigRepository
import com.noor.wear.tile.ToolsTileService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 0.32, the watch's bug hunt (docs/BUGS_032_WATCH.md): the tiles and complications. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class Bugs032SurfacesTest {

    /**
     * Every complication the watch app declares is asked to redraw when the settings change. The Qibla's was not, and
     * it has no refresh period: a new place left the old place's bearing on the watch face.
     */
    @Test fun everyComplicationIsRefreshed() {
        val app = RuntimeEnvironment.getApplication()
        val declared = app.packageManager.queryIntentServices(
            Intent("android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST").setPackage(app.packageName),
            PackageManager.GET_META_DATA,
        ).map { it.serviceInfo.name }.toSet()
        assertTrue("the manifest declares the Qibla complication", "com.noor.wear.complication.QiblaComplicationService" in declared)
        assertEquals(declared, ConfigRepository.COMPLICATIONS.map { it.name }.toSet())
    }

    /**
     * The Minhad tile's Hijri date is whole for every month and day: "19 Jumada al-Akhirah" was cut to
     * "19 Jumada al-Akh…" on the Galaxy Watch 5 Pro's screen. Measured against what was seen to fit there.
     */
    @Test fun theTilesHijriDateFits() {
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.scaledDensity
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
        fun width(text: String, sp: Float) = paint.apply { textSize = sp * density }.measureText(text)
        for (small in listOf(false, true)) {
            val full = if (small) 17f else 20f
            // On the emulator's 450 px screen the line held "19 Jumada al-Akh…" at 20 sp, and no more.
            val room = width("19 Jumada al-Akh…", full)
            for (month in HijriDate.MONTHS_EN + HijriDate.MONTHS_AR) for (day in listOf(1, 19, 30)) {
                val text = "$day $month"
                val size = ToolsTileService.hijriSize(text, small)
                assertTrue("$text at $size sp (small=$small) fits", width(text, size) <= room)
                // Short dates keep the full size.
                if (text.length <= 15) assertEquals(full, size)
            }
        }
    }
}
