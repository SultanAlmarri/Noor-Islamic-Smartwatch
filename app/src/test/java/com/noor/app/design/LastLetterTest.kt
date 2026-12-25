package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.alerts.AdhanService.Playing
import com.noor.app.NoorApplication
import com.noor.app.adhan.RingPhase
import com.noor.app.adhan.RingScreen
import com.noor.app.adhan.RingSky
import com.noor.app.adhan.ringUi
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.dua.DuaContent
import com.noor.app.ui.dua.DuaUi
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.weather.WeatherHero
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.alerts.PrayerAlarm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (26 December 2026) The last letter of every text is drawn. On the watch ten to nineteen counts were shown as "١": Android
 * does not space Arabic letters or digits, but from Android 15 on its line breaker takes the letter spacing off a line's
 * two ends all the same; where the spacing is below nothing (the large figures are drawn a little tighter) it asks for
 * more room than the text is wide, and the last letter falls to a second line that nobody sees: a time without its last
 * digit. Android 14 never did, so this can only be seen here on Android 15 (the pages' other tests run on 14).
 *
 * Each page that has such figures or titles, in the languages whose letters are not spaced (and in English), with both
 * kinds of digits and at three text sizes: each text, laid out again in exactly the room it was given on the page and
 * in its direction, must have its last letter on its last line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class LastLetter(private val version: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Asia/Dubai")
    private fun at(y: Int, mo: Int, d: Int, h: Int, m: Int): Instant = ZonedDateTime.of(y, mo, d, h, m, 0, 0, zone).toInstant()

    /** The text laid out as the page has it: in the node's own width, in the node's direction. */
    private fun SemanticsNode.asDrawn(): TextLayoutResult? {
        val given = mutableListOf<TextLayoutResult>().also { config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: return null
        val i = given.layoutInput
        return TextMeasurer(i.fontFamilyResolver, i.density, layoutInfo.layoutDirection, 0)
            .measure(i.text, i.style, overflow = i.overflow, softWrap = i.softWrap, maxLines = i.maxLines, constraints = Constraints.fixedWidth(size.width))
    }

    /** What is seen of a text that had the room it asked for and still was broken or cut; null when all of it stands. */
    private fun TextLayoutResult.seenOnly(): String? {
        val t = layoutInput.text.text
        if (t.isBlank() || multiParagraph.maxIntrinsicWidth > size.width + 0.6f) return null   // (No room for it on one line: broken or shortened as it should be.)
        val lines = t.trimEnd().count { it == '\n' } + 1
        val end = getLineEnd(lineCount - 1, visibleEnd = true)
        if (lineCount <= lines && end >= t.trimEnd().length && !isLineEllipsized(lineCount - 1)) return null
        return (0 until lineCount).joinToString(" / ") { t.substring(getLineStart(it), getLineEnd(it, visibleEnd = true)) } + if (isLineEllipsized(lineCount - 1)) "…" else ""
    }

    @Test fun everyTextHasItsLastLetter() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { it.copy(enabled = true).withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, after = false)).withAlarm(PrayerAlarm(0, Prayer.DHUHR, 10, after = true)).withAlarm(PrayerAlarm(0, Prayer.MAGHRIB, 15, after = false)) }
        }
        val alarm = runBlocking { repo.current().alerts.alarms.first().id }
        val h = RenderHarness(rule)
        val tables = app.container.timetables
        val wx = WxFixture().also { x -> x.temperature.fill(39f); x.high.fill(41f); x.low.fill(28f) }
        val reading = wx.reading(wx.today(12))

        @Composable fun f() = Formatter(isArabicUi(), h.settings.numerals, TimeFormat.H12, uiWords())
        fun home(clock: Instant, other: LocalDate? = null): @Composable (PaddingValues) -> Unit = { pad ->
            val s = h.settings; val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(tables)
            val state = Schedule.state(clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), clock, state, clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            if (other == null) TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
            else TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, initialDate = other)
        }
        fun dua(clock: Instant): @Composable (PaddingValues) -> Unit = { pad ->
            val s = h.settings; val place = PrayerProvider.place(s)!!; val cache = DayCache(tables)
            DuaContent(pad, DuaUi.of(s, place.zone, clock) { cache.get(s, place, PrayerProvider.profile(s, place), it) }, clock = { clock }, onBack = {})
        }
        fun ring(prayer: Prayer?, minute: Int, height: Int, width: Int = 360, snoozed: Int? = null): @Composable (PaddingValues) -> Unit = { _ ->
            val fm = f()
            val playing = if (prayer != null) Playing(fm.prayerName(prayer), fm.prayerName(prayer), at(2026, 11, 4, minute / 60, minute % 60).toEpochMilli(), prayer = prayer)
                else Playing(fm.prayerName(Prayer.FAJR), fm.prayerName(Prayer.FAJR), at(2026, 11, 4, minute / 60, minute % 60).toEpochMilli(), 2, "…", loop = true, snoozeMinutes = 10)
            val ui = ringUi(playing, isArabicUi(), zone, RingSky.Unknown, words = uiWords())
            Box(Modifier.size(width.dp, height.dp)) {
                RingScreen(ui, if (snoozed != null) RingPhase.SNOOZED else RingPhase.RINGING, { fm.time(minute) }, {}, {}, {}, {}, snoozedAt = snoozed?.let { fm.time(it) }, numerals = h.settings.numerals)
            }
        }
        val pages: List<Pair<String, @Composable (PaddingValues) -> Unit>> = listOf(
            "home_asr" to home(at(2026, 11, 4, 15, 29)), "home_night" to home(at(2026, 11, 4, 20, 10)), "home_morning" to home(at(2026, 7, 9, 10, 5)),
            "home_other_day" to home(at(2026, 11, 4, 15, 29), LocalDate.of(2026, 12, 18)),
            "adhan" to { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}, only = 0) },
            "alarms" to { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}, only = 1) },
            "alarm_edit" to { com.noor.app.ui.adhan.AlarmScreen(it, alarm, {}) },
            "ring_adhan" to ring(Prayer.MAGHRIB, 17 * 60 + 39, 780), "ring_adhan_short" to ring(Prayer.ISHA, 18 * 60 + 53, 560), "ring_adhan_lying" to ring(Prayer.FAJR, 5 * 60 + 12, 340, 700),
            "ring_alarm" to ring(null, 4 * 60 + 47, 780), "ring_snoozed" to ring(null, 4 * 60 + 47, 780, snoozed = 4 * 60 + 57),
            "dua_countdown" to dua(at(2026, 11, 29, 3, 30)), "dua_waiting" to dua(at(2026, 11, 4, 15, 29)), "dua_friday" to dua(at(2026, 12, 4, 16, 30)),
            "weather" to { WeatherHero(reading, WxUnits(f(), false), reading.now, away = false, onNow = {}) },
            "weather_f" to { WeatherHero(reading, WxUnits(f(), true), reading.now, away = false, onNow = {}) },
            "welcome" to { com.noor.app.ui.onboarding.OnboardingScreen(it, {}, {}) },
        )
        val fresh = androidx.compose.runtime.mutableIntStateOf(0)
        var page = pages[0].second
        h.screen = { pad -> key(fresh.intValue) { page(pad) } }
        h.start()
        fun settle() {
            for (i in 0 until 10) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        val dir = "build/design/lastletter_$version"
        val found = mutableListOf<String>()
        /** Each style with letters drawn closer, as the pages have it: where, and a text it was used for. */
        val tight = linkedMapOf<String, Triple<TextStyle, Density, SemanticsNode>>()
        var texts = 0
        for (lang in listOf("ar", "ur", "bn", "en")) for (digits in Numerals.entries) for (scale in listOf(1f, 1.3f, 2f)) {
            h.language = lang; h.arabic = lang == "ar"; h.fontScale = scale; h.settings = RenderHarness.DUBAI.copy(numerals = digits, alerts = RenderHarness.DUBAI.alerts.copy(enabled = true))
            runBlocking { repo.setNumerals(digits) }
            for ((name, content) in pages) {
                val tag = "${name}_${lang}_${if (digits == Numerals.WESTERN) "123" else "indic"}_${(scale * 100).toInt()}"
                page = content; fresh.intValue++; settle()
                if (name.startsWith("alarm")) runCatching { rule.waitUntil(15_000) { rule.onAllNodes(SemanticsMatcher("–") { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "–" } == true }).fetchSemanticsNodes().isEmpty() } }
                if (scale == 1f && (lang == "ar" || lang == "ur")) TextFindings.save(rule.activity.window.decorView, dir, tag)
                for (n in rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()) {
                    if (n.size.width == 0 || n.size.height == 0) continue
                    val l = n.asDrawn() ?: continue
                    texts++
                    val sp = l.layoutInput.style.letterSpacing
                    l.seenOnly()?.let { found += "$tag: \"${l.layoutInput.text.text}\" is seen as \"$it\" (${l.layoutInput.style.fontSize}, spacing $sp)" }
                    if (sp.value < 0f && l.layoutInput.text.text.length > 1) tight.getOrPut("${name.substringBefore("_")} ${l.layoutInput.style.fontSize} $sp x$scale $lang ${if (l.layoutInput.text.text.any { it.isLetter() }) "words" else "figure"}") { Triple(l.layoutInput.style, l.layoutInput.density, n) }
                }
            }
        }
        // How many of a half day's 720 times lose something in each of those styles, alone and with the hour's AM or PM.
        val sweep = tight.entries.filter { " ar " in it.key }.map { (where, v) ->
            val (style, density, node) = v
            val m = TextMeasurer((mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.first()).layoutInput.fontFamilyResolver, density, LayoutDirection.Ltr, 0)
            fun lose(text: (Int) -> String): String {
                val bad = (0 until 720).map(text).mapNotNull { t ->
                    val w = m.measure(AnnotatedString(t), style, maxLines = 1).size.width
                    m.measure(AnnotatedString(t), style, maxLines = 1, constraints = Constraints.fixedWidth(w)).seenOnly()?.let { t to it }
                }
                return "${bad.size} of 720" + (bad.firstOrNull()?.let { " (\"${it.first}\" as \"${it.second}\")" } ?: "")
            }
            val i = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12); val w = Formatter(true, Numerals.WESTERN, TimeFormat.H12)
            "$where: Arabic digits ${lose { i.time(it).first }}; with ص ${lose { i.time(it).toList().joinToString(" ") }}; 123 with ص ${lose { w.time(it).toList().joinToString(" ") }}; 123 ${lose { w.time(it).first }}"
        }
        val said = "Android $version: $texts texts, ${tight.size} tight styles, ${found.size} without their last letter:\n" + found.joinToString("\n") + "\n\nEach tight style, every time of half a day:\n" + sweep.joinToString("\n")
        File(File(dir).apply { mkdirs() }, "found.txt").writeText(said)
        println(said)
        assertTrue("Texts without their last letter:\n" + found.joinToString("\n"), found.isEmpty())
    }
}

@Config(sdk = [35], qualifiers = "w360dp-h1400dp-xxhdpi")
class LastLetterTest : LastLetter("15")

@Config(sdk = [34], qualifiers = "w360dp-h1400dp-xxhdpi")
class LastLetterOn14Test : LastLetter("14")
