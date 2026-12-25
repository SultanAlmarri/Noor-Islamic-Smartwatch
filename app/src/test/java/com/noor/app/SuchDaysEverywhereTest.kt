package com.noor.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.data.WearSync
import com.noor.app.design.RenderHarness
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.ui.timetable.TimetableText
import com.noor.app.ui.timetable.Timetables
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.util.Formatter
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.geo.KnownZones
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) The days whose times the owner agreed to change: by the date line (a day that had no Fajr and no
 * Asr), the north's night of the clock change, and Kyiv on a phone that has no "Europe/Kyiv". Home, the month's
 * timetable, the notification, the widgets, the watch (its settings as they arrive, and its face) and the alarms: one and
 * the same six times, and those are the Sun's by Meeus' formulas (worked out apart from the app, 25 December 2026),
 * Dhuhr with the Muslim World League's minute after noon.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SuchDaysEverywhereTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val before = java.util.TimeZone.getDefault()
    @After fun back() { java.util.TimeZone.setDefault(before); KnownZones.knows = { runCatching { ZoneId.of(it) }.isSuccess } }

    private class Case(val name: String, val lat: Double, val lon: Double, val zone: String, val cc: String, val date: LocalDate, val times: String)

    private val cases = listOf(
        Case("Suva", -18.1416, 178.4415, "Pacific/Fiji", "FJ", LocalDate.of(2027, 9, 20), "04:46 05:58 12:01 15:23 18:02 19:10"),
        Case("Labasa", -16.4332, 179.3645, "Pacific/Fiji", "FJ", LocalDate.of(2027, 4, 29), "05:00 06:14 12:01 15:19 17:46 18:55"),
        Case("Tromsø", 69.6489, 18.9551, "Europe/Oslo", "NO", LocalDate.of(2027, 3, 28), "01:58 06:09 12:50 15:55 19:33 22:33"),
        Case("Nuuk", 64.1835, -51.7216, "America/Nuuk", "GL", LocalDate.of(2026, 3, 28), "03:52 06:59 13:33 16:48 20:07 00:01"),
        // (Saved by an earlier version on such a phone: with the phone's own zone.)
        Case("Kyiv", 50.4501, 30.5234, "Asia/Dubai", "UA", LocalDate.of(2027, 1, 15), "05:55 07:53 12:08 14:03 16:22 18:13"),
    )

    /**
     * The rows of the day shown, each one's words. Only the rows: the title on the sky names today's next prayer and its
     * time, whichever day is looked at; and only those on the screen: the days before and after wait beside it, made already.
     */
    private fun rows(n: SemanticsNode, width: Int, opens: String, out: MutableList<List<String>>) {
        if (n.positionInRoot.x >= width || n.positionInRoot.x + n.size.width <= 0f) return
        if (n.config.getOrNull(SemanticsActions.OnClick)?.label == opens) out += words(n)
        else n.children.forEach { rows(it, width, opens, out) }
    }

    private fun words(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::words)

    @Test fun oneAndTheSameSixTimes() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Dubai"))
        KnownZones.knows = { it != "Europe/Kyiv" && runCatching { ZoneId.of(it) }.isSuccess }
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val f = Formatter(false, com.noor.app.data.Numerals.WESTERN, TimeFormat.H24)
        val wrong = ArrayList<String>()
        val h = RenderHarness(rule)
        var shown by mutableStateOf<Triple<TodayUi, LocalDate, DayCache>?>(null)
        h.tabRoute = Routes.PRAYERS
        h.screen = { pad -> shown?.let { (u, d, cache) -> key(u, d) { TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}, initialDate = d) } } }
        h.start()
        for (c in cases) {
            val s = runBlocking {
                repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setTimeFormat(TimeFormat.H24)
                repo.setManualPlace(KnownLocation(GeoPoint(c.lat, c.lon), c.zone, c.name, c.cc, null, 0L))
                repo.updateAlerts { AlertSettings(enabled = true) }
                repo.current()
            }
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val zone = place.zone
            val noon = c.date.atTime(12, 0).atZone(zone).toInstant()
            val config = WearSync.configFor(s, noon.toEpochMilli(), app.container.timetables) { noon.atZone(it).toLocalDate() }!!
            val said = LinkedHashMap<String, List<String>>()
            fun wall(at: java.time.Instant?) = at?.atZone(zone)?.toLocalTime()?.let { "%02d:%02d".format(java.util.Locale.ROOT, it.hour, it.minute) } ?: "none"

            // Home, that day being today, and looked at from the day before.
            val cache = DayCache(app.container.timetables)
            for (d in listOf(c.date, c.date.minusDays(1))) {
                val at = d.atTime(12, 30).atZone(zone).toInstant()
                shown = Triple(TodayUi(s, place, profile, PrayerProvider.authority(s, place), at, Schedule.state(at, zone) { cache.get(s, place, profile, it) }, d, refreshing = false, lastRefresh = null), c.date, cache)
                rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
                rule.waitForIdle()
                val all = ArrayList<List<String>>()
                rule.onRoot(useUnmergedTree = true).fetchSemanticsNode().let { rows(it, it.size.width, app.getString(R.string.today_row_open), all) }
                assertEquals("${c.name}, Home's rows: $all", Prayer.entries.map { f.prayerName(it, c.date) }, all.map { it.first() })
                said["home" + if (d == c.date) "" else ", from the day before"] = all.map { r -> r.single { Regex("\\d{1,2}:\\d{2}|—").matches(it) }.padStart(5, '0') }
            }
            // The month's timetable, as built and as shared.
            val table = Timetables.build(TableMonth.Gregorian(YearMonth.from(c.date)), place, profile, s, app.container.timetables)
            said["timetable"] = table.days.first { it.date == c.date }.let { d -> Prayer.entries.map { TimetableText.time(d.minutes[it], f).padStart(5, '0') } }
            // The watch: the settings as they arrive there, and its face.
            val onWatch = WatchConfig.decode(config.encode())!!
            said["watch"] = Prayer.entries.map { wall(onWatch.day(c.date).instant(it)) }
            val face = FaceData.build(FaceDesign(), onWatch, noon, device24h = true)
            said["watch face"] = Prayer.entries.map { p -> face.prayers.firstOrNull { it.prayer == p }?.time?.padStart(5, '0') ?: "none" }
            // The alarms: what is planned after each moment before the prayer, the sunrise being off.
            val on = config.copy(alerts = AlertSettings(enabled = true))
            val first = config.day(c.date).let { d -> Prayer.entries.mapNotNull { d.instant(it) }.min() }.minusSeconds(60)
            val planned = AlertPlanner.plan(on, on.alerts!!, AlertDevice.PHONE, first)
            said["alarms"] = Prayer.entries.map { p -> if (!p.isPrayer) "off" else planned.first { it.prayer == p }.let { if (it.date == c.date) wall(it.at) else "of ${it.date}" } }
            // The notification a minute before each, and its list of the day.
            said["notification"] = Prayer.entries.map { p -> config.day(c.date).instant(p)?.let { StatusNotification.content(config, s, it.minusSeconds(60), false).time.padStart(5, '0') } ?: "none" }
            // The widgets that list the day.
            runBlocking {
                for (kind in WidgetKind.entries.filter { it.prayers }) for (layout in kind.layouts) {
                    var built: Built? = null
                    Widgets.previewBuilt(app, kind, kind.defaults.copy(layout = layout), layout.baseW.toInt(), layout.baseH.toInt(), noon) { built = it }
                    val times = built!!.design.drawn.filter { it.role.startsWith("row_time") || it.role.startsWith("col_time") }.map { it.text.padStart(5, '0') }
                    if (times.size == 6) said["widget ${kind.name} ${layout.name}"] = times
                    else if (times.isNotEmpty()) said["widget ${kind.name} ${layout.name} (some)"] = times
                }
            }
            println("SUCH ${c.name} ${c.date} $zone ${profile.id}")
            for ((k, v) in said) println("SUCH    $k: $v")
            val want = c.times.split(' ')
            for ((k, v) in said) {
                val ok = if (k.endsWith("(some)")) want.containsAll(v) else v.indices.all { v[it] == "off" || v[it] == want.getOrNull(it) }
                if (!ok) wrong += "${c.name} ${c.date}, $k: $v, not $want"
            }
            assertTrue("widgets that list the day: ${said.keys}", said.keys.count { it.startsWith("widget") } >= 3)
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
