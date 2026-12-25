package com.noor.app.ui.location

import androidx.compose.runtime.snapshots.Snapshot
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.GazPlace
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.geo.WorldPlaces
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Journeys, 25 December 2026) The place map's card on an Arabic screen read "Dubai International Financial Centre، الإمارات
 * العربية المتحدة". The rule (docs/LOCATION.md): the name a real source has in the app's language, else the English name with
 * the English country, never two scripts in one line. The phone's service is asked once per rest, and never while the map moves.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PinNameTest {
    private val centre = GeoPoint(25.2106, 55.2779)
    private val satwa = GeoPoint(25.2206, 55.2700)
    private val world = WorldPlaces.of(listOf(
        GazPlace(0, "Dubai International Financial Centre", null, centre, "AE", "03", "Dubai", 36_000, "Asia/Dubai", neighbourhood = true),
        GazPlace(0, "As Saţwah", "السطوه", satwa, "AE", "03", "Dubai", 30_000, "Asia/Dubai", neighbourhood = true),
    ))
    private val wrong = mutableListOf<String>()

    /** The map at [at], a service that answers [answer]; what is shown, and how often the service was asked. */
    private inner class PinMap(private val scope: TestScope, lang: Lang, at: GeoPoint, answer: String?) {
        val state = MapState(at, 13.0)
        var shown: String? = null
        var asked = 0
        private val job = scope.launch {
            PinName(lang, { p, km -> world.nearest(p, km) }, StandardTestDispatcher(scope.testScheduler)) { asked++; answer }.follow(state) { line ->
                shown = line
                // Whatever is shown, also for a moment, is in one script.
                line?.let { l -> l.split('،', ',').map { it.trim() }.let { if (!PlaceNaming.sameScript(it.first(), it.last())) wrong += "${lang.tag}: two scripts in \"$l\"" } }
            }
        }
        fun pass(ms: Long) { Snapshot.sendApplyNotifications(); scope.runCurrent(); scope.advanceTimeBy(ms); scope.runCurrent() }
        fun end() = job.cancel()
    }

    private fun check(what: String, want: Any?, got: Any?) { if (want != got) wrong += "$what: $got, not $want" }

    @Test fun theLineIsInTheAppsLanguageOrWhollyInEnglish() = runTest {
        val en = "Dubai International Financial Centre, United Arab Emirates"
        fun case(lang: Lang, at: GeoPoint, answer: String?, line: String, questions: Int) {
            val m = PinMap(this, lang, at, answer); m.pass(3_000)
            check("${lang.tag}, the service says $answer", line, m.shown); check("${lang.tag}, the service says $answer, questions", questions, m.asked); m.end()
        }
        case(Langs.AR, centre, "مركز دبي المالي العالمي", "مركز دبي المالي العالمي، الإمارات العربية المتحدة", 1)
        case(Langs.AR, centre, "Trade Centre 2", en, 1)
        case(Langs.AR, centre, null, en, 1)
        case(Langs.AR, satwa, "Trade Centre 2", "السطوه، الإمارات العربية المتحدة", 0)
        case(Langs.UR, centre, null, en, 1)
        case(Langs.RU, centre, "Международный финансовый центр Дубая", "Международный финансовый центр Дубая, ОАЭ", 1)
        case(Langs.BN, centre, null, en, 1)
        case(Langs.EN, centre, "Trade Centre 2", en, 0)
        case(Langs.DE, centre, "Trade Centre 2", "Dubai International Financial Centre, Vereinigte Arabische Emirate", 0)

        // A finger on the map, that also stops for two seconds without letting go: no question. At rest: one.
        val m = PinMap(this, Langs.AR, centre, "مركز دبي المالي العالمي")
        m.state.moving = true
        repeat(30) { m.state.moveBy(1f, 0f); m.pass(100) }
        m.pass(2_000); check("while the map moves, questions", 0, m.asked)
        m.state.moving = false; m.pass(3_000); check("at rest, questions", 1, m.asked)
        // Closer, at the same spot: the answer is still there, at once, and nothing is asked.
        m.state.zoom += 1; m.pass(PinName.REST_MS + 50); check("closer, at once", "مركز دبي المالي العالمي، الإمارات العربية المتحدة", m.shown)
        m.pass(3_000); check("closer, questions", 1, m.asked)
        // Somewhere else and back within the wait: the question that was not asked yet is dropped.
        m.state.moveBy(-300f, 0f); m.pass(PinName.REST_MS + 100); m.state.moveBy(300f, 0f); m.pass(3_000); check("there and back, questions", 1, m.asked)
        m.state.moveBy(-300f, 0f); m.pass(3_000); check("somewhere else, questions", 2, m.asked)
        m.end()
        assertEquals("the line under the pin:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
