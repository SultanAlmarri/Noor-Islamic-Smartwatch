package com.noor.app.ui.location

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.app.ui.qibla.QiblaContent
import com.noor.app.ui.qibla.QiblaPlace
import com.noor.app.ui.timetable.*
import com.noor.prayer.Prayer
import com.noor.prayer.qibla.CompassAssessor
import com.noor.prayer.qibla.Qibla
import com.noor.prayer.text.Langs
import com.noor.shared.compass.CompassReading
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** Throwaway: words cut, broken or past the edge on location, Qibla and timetable, all languages, narrow phones. */
abstract class ThrowNarrow(private val w: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = LinkedHashSet<String>()

    private fun texts() = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()

    private fun look(name: String): Int {
        val d = rule.density.density; var seen = 0
        for (n in texts()) {
            val t = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }
            val laid = mutableListOf<TextLayoutResult>()
            rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid) }
            val r = laid.firstOrNull() ?: continue; seen++
            val s = r.layoutInput.text.text
            if ((0 until r.lineCount).any { r.isLineEllipsized(it) } || r.multiParagraph.didExceedMaxLines) out += "$name | cut | $t"
            else if (r.lineCount == 1 && r.multiParagraph.intrinsics.maxIntrinsicWidth > r.size.width + 0.6f * d) out += "$name | cut at its end | $t (${(r.multiParagraph.intrinsics.maxIntrinsicWidth / d).toInt()} dp in ${(r.size.width / d).toInt()})"
            for (i in 0 until r.lineCount - 1) r.getLineEnd(i).let { e -> if (e in 1 until s.length && s[e - 1].isLetter() && s[e].isLetter()) out += "$name | broken | ${s.substring(0, e)} / ${s.substring(e)}" }
            val x = n.positionInRoot.x
            if (x < -1f || x + n.size.width > w * d + 1f) out += "$name | past the edge | $t"
        }
        return seen
    }

    private fun reading(heading: Double, acc: Double?, status: Int, field: Double) = CompassReading(trueHeadingDeg = heading, declinationDeg = 1.95, headingAccuracyDeg = acc, magnetometerStatus = status,
        fieldMicroTesla = field, expectedFieldMicroTesla = 44.0, tiltDeg = 3.0, assessment = CompassAssessor.assess(acc, status, field, 44.0, 3.0), source = CompassReading.Source.ROTATION_VECTOR)

    private fun settle() { repeat(4) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }; rule.mainClock.advanceTimeBy(900); rule.waitForIdle() }

    protected fun sweep() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule)
        var page by mutableStateOf("location"); val turn = mutableIntStateOf(0); var compass by mutableStateOf<CompassReading?>(null)
        lateinit var vm: LocationViewModel
        h.screen = { pad ->
            key(turn.intValue) {
                val s = h.settings; val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
                when (page) {
                    "location" -> { vm = androidx.lifecycle.viewmodel.compose.viewModel(); LocationScreen(pad, {}, vm) }
                    "qibla" -> QiblaContent(pad, QiblaPlace(s, place, Qibla.from(place.point)), compass, false, {})
                    else -> {
                        val source = object : TableSource {
                            override val basis: Any = 1
                            override fun cached(month: TableMonth) = Timetables.build(month, place, profile, s, app.container.timetables)
                            override suspend fun load(month: TableMonth) = cached(month)
                        }
                        TimetableContent(pad, s, place, profile, PrayerProvider.authority(s, place), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 11) to Prayer.ASR, source, null, {}, { _, _ -> })
                    }
                }
            }
        }
        h.start()
        val trouble = ArrayList<String>(); var pages = 0; var words = 0
        for (scale in listOf(1f, 1.3f)) for (lang in Langs.all.filter { it.offered }) {
            val res = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang.tag)) }).resources
            fun open(p: String) { page = p; h.language = lang.tag; h.fontScale = scale; turn.intValue++; settle() }
            fun at(p: String) { val n = look("$w ${lang.tag} $scale $p"); words += n; pages++; if (n < 2) trouble += "${lang.tag} $scale $p: only $n texts" }
            fun click(text: String) { rule.onAllNodes(hasText(text)).onFirst().let { n -> runCatching { n.performScrollTo() }; n.performClick() }; settle() }
            fun await(text: String) = rule.waitUntil(20_000) { settle(); rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
            runCatching {
                open("location"); vm.setQuery("", false); settle(); at("home")
                if (w == 320) h.shot("throw_loc_home_${scale}_${lang.tag}")
                click(res.getString(R.string.loc_browse)); rule.waitUntil(20_000) { settle(); texts().size > 12 }; at("countries")
                open("location"); vm.setQuery("Santiago", false); rule.waitUntil(20_000) { settle(); texts().size > 6 }; at("results")
                vm.setQuery("51.4769, -0.0005", false); await(res.getString(R.string.loc_use_coords)); at("coordinates typed")
                click(res.getString(R.string.loc_use_coords)); await(res.getString(R.string.loc_use_this)); settle(); at("confirm")
                if (w == 320) h.shot("throw_loc_confirm_${scale}_${lang.tag}")
            }.onFailure { trouble += "${lang.tag} $scale location: ${it.toString().take(200)}" }
            runCatching {
                val q = Qibla.from(PrayerProvider.place(h.settings)!!.point).bearingDeg
                for ((n, c) in listOf("turn" to reading(174.8, 7.5, 3, 44.0), "facing" to reading(q - 1.0, 6.0, 3, 44.0), "poor" to reading(301.4, 34.0, 1, 71.0), "none" to null)) { compass = c; open("qibla"); at("qibla $n"); if (w == 320 && n == "poor") h.shot("throw_qibla_${scale}_${lang.tag}") }
            }.onFailure { trouble += "${lang.tag} $scale qibla: ${it.toString().take(200)}" }
            runCatching { open("timetable"); at("timetable"); if (w == 320) h.shot("throw_table_${scale}_${lang.tag}") }.onFailure { trouble += "${lang.tag} $scale timetable: ${it.toString().take(200)}" }
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File("build/design").listFiles { f -> f.name.startsWith("throw_") }?.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
        File(dir, "throw_narrow_$w.txt.png").writeText("pages $pages, texts $words\n-- trouble ${trouble.size}\n${trouble.joinToString("\n")}\n-- found ${out.size}\n${out.joinToString("\n")}\n")
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class ThrowNarrow320Test : ThrowNarrow(320) { @Test fun at320() = sweep() }

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class ThrowNarrow360Test : ThrowNarrow(360) { @Test fun at360() = sweep() }
