package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.prayer.Countdowns
import com.noor.prayer.GeoPoint
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * (25 December 2026; filmed on an emulator after a change of place: "Asr · 5:40 PM" over "−1427:49", for a third of a
 * second) A prayer's name never stands beside another prayer's time, not in passing either. The home screen's head
 * changes to the next prayer at the end of a prayer's "since" time, at the prayer's own time and with another place: at
 * every frame of it the name that goes keeps its own time, its countdown goes with it, and no countdown turns, digit by
 * digit, from one prayer's number into the other's. Another place comes with its own prayer in the same frame, and so
 * does everything where Android's animations are off. The seconds go on over the change: each number is that moment's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class NextPrayerChangesWholeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Seen(val titles: List<String>, val counts: Map<Int, String>, val words: List<String>, val places: List<String>)

    private fun said(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()

    /** What stands in the head now: each title as TalkBack is told it ("Next prayer, Asr, 3:18 PM"), each countdown, each line under one. */
    private fun look() = Seen(
        rule.onAllNodes(isHeading(), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull(::said).filter { it.count { c -> c == ',' } == 2 },
        rule.onAllNodes(hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes().associate { it.id to said(it)!! },
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { t -> t.startsWith("counts:") } },
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("a place") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString { t -> t.text } }.filter { it in listOf("Dubai", "Makkah", "Riyadh") },
    )

    /** What was set has arrived, and all movement is over. */
    private fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }

    @Test fun nameTimeAndCountdownChangeTogether() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val dubai = RenderHarness.DUBAI
        fun at(hour: Int, minute: Int, second: Int = 0) = ZonedDateTime.of(2026, 12, 25, hour, minute, second, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.settings = dubai; h.clock = at(15, 47, 59)
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.ambient = true
        rule.mainClock.autoAdvance = false
        h.start()
        for (i in 0 until 400) { rule.mainClock.advanceTimeByFrame(); if (look().counts.isNotEmpty()) break }
        val wrong = mutableListOf<String>()

        fun change(what: String, atOnce: Boolean = false, to: () -> Unit) {
            settle()
            val a = look()
            assertEquals("$what: one title, one countdown before", 1 to 1, a.titles.size to a.counts.size)
            to()
            val frames = (0 until 45).map { rule.mainClock.advanceTimeByFrame(); look() }
            settle()
            val b = look()
            assertEquals("$what: one title, one countdown after", 1 to 1, b.titles.size to b.counts.size)
            assertNotEquals("$what: the head changed", a.titles, b.titles)
            val (ta, tb) = a.titles.single() to b.titles.single(); val (ca, cb) = a.counts.values.single() to b.counts.values.single()
            println("$what: ${a.places} $ta | $ca -> ${b.places} $tb | $cb")
            assertEquals("$what: one place", 1 to 1, a.places.size to b.places.size)
            val (pa, pb) = a.places.single() to b.places.single()
            val was = mutableMapOf<Int, String>()
            frames.forEachIndexed { i, s ->
                val ms = (i + 1) * 16
                s.titles.filter { it != ta && it != tb }.forEach { wrong += "$what, $ms ms: \"$it\"" }
                s.counts.forEach { (id, t) ->
                    if (t != ca && t != cb) wrong += "$what, $ms ms: the countdown $t"
                    if (was.put(id, t).let { it != null && it != t }) wrong += "$what, $ms ms: one countdown turns from $ca into $cb"
                }
                // Another place: all of it in one frame, its name with it.
                if (pa != pb) for (p in s.places) {
                    val (title, count) = if (p == pa) ta to ca else tb to cb
                    if (s.titles != listOf(title) || s.counts.values.toList() != listOf(count)) wrong += "$what, $ms ms: $p with ${s.titles} ${s.counts.values}"
                }
                if (atOnce && (s.titles.size != 1 || s.counts.size != 1 || s.words.size > 1 || (s.titles.single() == ta) != (s.counts.values.single() == ca))) wrong += "$what, $ms ms: ${s.titles} ${s.counts.values} ${s.words}"
                // (While the old name is still to be seen; what is all gone may be taken away a frame sooner or later.)
                if (ms <= 160 && ta in s.titles && ca !in s.counts.values) wrong += "$what, $ms ms: \"$ta\" over $cb"
                if (ms <= 160 && ta !in s.titles && ca in s.counts.values) wrong += "$what, $ms ms: \"$tb\" over $ca"
                if (ms <= 160 && a.words.isNotEmpty() && ta in s.titles && a.words.single() !in s.words) wrong += "$what, $ms ms: \"$ta\" over ${s.words}"
            }
        }

        // Asr (15:18) and the half hour after it: the head goes on to Maghrib.
        change("the end of the time since Asr") { h.clock = at(15, 48) }
        // Another place: Asr is still to come there. From there to one with another Asr, and back.
        fun saudi(lat: Double, lon: Double, name: String) = dubai.copy(manualCityId = null,
            manualPlace = KnownLocation(GeoPoint(lat, lon), "Asia/Riyadh", name, "SA", null, 0L, precise = true))
        change("Dubai to Makkah") { h.settings = saudi(21.4225, 39.8262, "Makkah") }
        change("Makkah to Riyadh") { h.settings = saudi(24.7136, 46.6753, "Riyadh") }
        change("Riyadh to Dubai") { h.settings = dubai }
        // At the prayer's own time, where the time since a prayer is not shown (no longer a choice in the app since 0.27):
        // from Maghrib (17:40) to Isha.
        h.settings = dubai.copy(elapsedAfterPrayer = false); h.clock = at(17, 39, 59)
        change("at Maghrib") { h.clock = at(17, 40) }

        // The clock running as the app gives it, each second a little ahead (TICK_LEAD_MS), over the end of Asr's half hour.
        h.settings = dubai; h.clock = at(15, 47, 57).plusMillis(1)
        settle()
        val from = at(15, 47, 57).plusMillis(500); val end = at(15, 48)
        val maghrib = Schedule.state(end, ZoneId.of("Asia/Dubai")) { d -> PrayerProvider.place(dubai)!!.let { DayCache(tables).get(dubai, it, PrayerProvider.profile(dubai, it), d) } }.next.at
        fun written(sign: String, d: Duration) = sign + if (d.toHours() > 0) "%d:%02d:%02d".format(Locale.ROOT, d.toHours(), d.toMinutesPart(), d.toSecondsPart()) else "%d:%02d".format(Locale.ROOT, d.toMinutes(), d.toSecondsPart())
        var given = 57L; val counted = linkedSetOf<String>()
        for (i in 1..320) {
            val real = from.plusMillis(i * 16L)
            val second = real.plusMillis(TICK_LEAD_MS).epochSecond - at(15, 47).epochSecond
            if (second != given) { given = second; h.clock = at(15, 47).plusSeconds(second).plusMillis(1) }
            rule.mainClock.advanceTimeByFrame()
            for (c in look().counts.values) {
                counted += c
                // (What is right now, or a frame or two ago, or on the second it is given ahead.)
                val around = listOf(-48L, 0L, TICK_LEAD_MS + 1).map { real.plusMillis(it) }
                val right = if (c.startsWith("+")) around.map { written("+", Duration.between(end.minusSeconds(1800), minOf(it, end.minusMillis(1)))) } else around.map { written("\u2212", Countdowns.timeLeft(it, maghrib)) }
                if (c !in right || (!c.startsWith("+") && real.plusMillis(TICK_LEAD_MS).isBefore(end))) wrong += "running, ${Duration.between(end, real).toMillis()} ms: $c, not $right"
            }
        }
        println("running: $counted")
        val left = Duration.between(end, maghrib)
        assertEquals("every second, in order", listOf("+29:57", "+29:58", "+29:59") + (0L..2L).map { written("\u2212", left.minusSeconds(it)) }, counted.toList())

        // Android's animations off: all of it in one frame.
        h.ambient = false
        h.clock = at(15, 47, 59)
        change("no animations, the end of the time since Asr", atOnce = true) { h.clock = at(15, 48) }
        change("no animations, another place", atOnce = true) { h.settings = saudi(21.4225, 39.8262, "Makkah") }
        assertEquals(wrong.take(12).joinToString("\n"), 0, wrong.size)
    }
}
