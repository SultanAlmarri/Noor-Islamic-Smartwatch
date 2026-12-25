package com.noor.alerts

import android.app.Notification
import android.app.NotificationManager
import android.content.res.Configuration
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.SoundIds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * (25 December 2026) A test alert says that it is one on its folded notification and as it comes down over an app, before
 * anything else on its line: "Time for Asr", at a time that is not Asr's, was taken for the prayer by whoever saw it. The
 * real alert is word for word as it was, and the ringing screen reads the same line for both.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class TestAlertSaysSoTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val shade get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val at = Instant.parse("2026-12-28T08:30:00Z")
    private val date = LocalDate.of(2026, 12, 28)
    private val words = mapOf("en" to "Test alert", "ar" to "تنبيه تجريبي", "bn" to "পরীক্ষামূলক অ্যালার্ট", "de" to "Testhinweis", "es" to "Aviso de prueba",
        "fr" to "Alerte de test", "in" to "Peringatan uji", "ms" to "Amaran ujian", "ru" to "Пробное оповещение", "tr" to "Deneme uyarısı", "ur" to "آزمائشی الرٹ")

    private fun dubai(tag: String) = WatchConfig(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", false, Profiles.DUBAI_IACAD.id, null,
        HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, tag, false, false, 0L)

    @Before fun library() = SoundLibrary.replaceForTests(SoundLibrary(listOf(SoundEntry(SoundIds.DEFAULT_ADHAN, SoundKind.ADHAN, "Makkah", "مكة", null, null, emptySet(), false,
        "sounds/full.ogg", 176.0, "sounds/short.ogg", 16.0, null)), { true }, null))

    @After fun end() = SoundLibrary.replaceForTests(null)

    private fun send(tag: String, mode: AlertMode, test: Boolean, p: Prayer = Prayer.ASR) {
        val s = AlertSettings(enabled = true).let { it.with(p, it.alert(p).copy(mode = mode, soundId = if (mode == AlertMode.ADHAN) SoundIds.DEFAULT_ADHAN else null)) }
        AlertDispatcher.dispatch(app, dubai(tag), s, p, date, at, s.alert(p), test = test, firedAtMs = at.toEpochMilli())
    }

    private fun line(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun opened(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()

    /** The notification while [req] sounds, made as the service makes it, and its folded card's two lines. */
    private fun sounding(req: PlayRequest) = AlertNotifications.playing(app, req.title, req.body, Instant.ofEpochMilli(req.atMs), req.detail, req.stopLabel, test = req.test)
    private fun folded(n: Notification) = n.contentView.apply(app, FrameLayout(app)).let { v ->
        listOf(R.id.ringing_title, R.id.ringing_body).map { v.findViewById<TextView>(it).text.toString() } }

    @Test fun aTestSaysSoFirstInEveryLanguage() {
        for ((tag, word) in words) {
            val text = AlertText(app, dubai(tag)); val said = "$word · ${text.body(Prayer.ASR, at)}"
            send(tag, AlertMode.ADHAN, test = true)
            val req = PlayRequest.from(shadowOf(app).nextStartedService!!)!!
            val n = sounding(req)
            assertEquals(tag, listOf(text.title(Prayer.ASR, date), said), folded(n))
            assertEquals("$tag, over an app", said, line(n))
            assertEquals("$tag, opened: once", 1, opened(n)!!.split(word).size - 1)
            for (mode in listOf(AlertMode.NOTIFICATION, AlertMode.SILENT)) {
                shade.setNotificationsEnabled(true); send(tag, mode, test = true)
                val quiet = shade.getNotification(AlertNotifications.idFor(Prayer.ASR))
                assertEquals("$tag $mode", listOf(text.title(Prayer.ASR, date), said), listOf(title(quiet), line(quiet)))
            }
        }
    }

    /** The word of [words] that says "test". */
    private val tells = mapOf("en" to "Test", "ar" to "تجريبي", "bn" to "পরীক্ষামূলক", "de" to "Test", "es" to "prueba", "fr" to "test", "in" to "uji", "ms" to "ujian",
        "ru" to "Пробное", "tr" to "Deneme", "ur" to "آزمائشی")

    /** On the folded card of a phone 360 dp wide the word that says "test" stands whole in every language, also in large text; what follows it may be cut. */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun theWordForTestIsWholeOnTheFoldedCard() {
        val cut = mutableListOf<String>()
        for (scale in listOf(1f, 1.3f, 2f)) {
            val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
            for ((tag, word) in words) {
                val text = AlertText(ctx, dubai(tag))
                val n = AlertNotifications.playing(ctx, text.title(Prayer.ASR, date), "$word · ${text.body(Prayer.ASR, at)}", at, null, text.string(R.string.noor_alert_stop), test = true)
                val v = n.contentView.apply(ctx, FrameLayout(ctx)); val d = ctx.resources.displayMetrics.density
                v.measure(View.MeasureSpec.makeMeasureSpec(((360 - 140) * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((48 * scale * d).toInt(), View.MeasureSpec.AT_MOST))
                v.layout(0, 0, v.measuredWidth, v.measuredHeight)
                val line = v.findViewById<TextView>(R.id.ringing_body)
                val shown = if (line.layout.getEllipsisCount(0) > 0) line.layout.getEllipsisStart(0) else line.text.length
                val needed = tells.getValue(tag).let { word.indexOf(it) + it.length }
                if (shown < needed) cut += "$tag, text $scale: \"${line.text}\" after $shown of $needed letters"
            }
        }
        assertEquals("cut", emptyList<String>(), cut)
    }

    @Test fun theRealAlertIsAsItWas() {
        for (tag in words.keys) for (p in Prayer.entries) {
            val text = AlertText(app, dubai(tag)); val said = listOf(text.title(p, date), text.body(p, at))
            for (mode in listOf(AlertMode.NOTIFICATION, AlertMode.SILENT)) {
                send(tag, mode, test = false, p = p)
                val n = shade.getNotification(AlertNotifications.idFor(p))
                assertEquals("$tag $p $mode", said + null, listOf(title(n), line(n), opened(n)))
            }
        }
        send("en", AlertMode.ADHAN, test = false)
        val n = sounding(PlayRequest.from(shadowOf(app).nextStartedService!!)!!)
        assertEquals(listOf("Time for Asr", "12:30 PM · Dubai"), folded(n))
        assertEquals(listOf("Time for Asr", "12:30 PM · Dubai", "12:30 PM · Dubai\nMakkah"), listOf(title(n), line(n), opened(n)))
    }

    /** The ringing screen drops the line's first part (the time: its own clock says it) and shows the rest: the same for a test. */
    @Test fun theRingingScreenReadsTheSameLine() {
        val file = File("/data/ok/adhan_makkah.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        for (test in listOf(false, true)) {
            send("en", AlertMode.ADHAN, test)
            // (The library's recording is not in this test's app: a file stands for it.)
            val req = PlayRequest.from(shadowOf(app).nextStartedService!!)!!.copy(source = SoundSource.LocalFile(file))
            val service = Robolectric.buildService(AdhanService::class.java, req.toIntent(app)).create().startCommand(0, 1)
            val p = AdhanService.nowPlaying.value!!
            assertEquals("test $test", listOf("Time for Asr", "12:30 PM · Dubai"), listOf(p.title, p.body))
            service.destroy()
        }
    }
}
