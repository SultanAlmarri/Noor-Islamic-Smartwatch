package com.noor.app.ui.adhan

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextInput
import com.noor.alerts.AlertScheduler
import com.noor.app.NoorApplication
import com.noor.app.data.DailyConfig
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.PrayerAlarm
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) What a person does to an alarm is answered, and can be taken back: deleted (one, or all twenty), it is gone at
 * once and does not ring, and Undo gives it back exactly as it was; saved, the list says when it rings; Back with something changed
 * asks. And the list's menu, its suggestions' times, and "Notification only" on a card. The real pages over the real settings;
 * Robolectric, no phone. One method: DataStore is a per-process singleton. Everything wrong is collected and said at the end.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp-hdpi")
class AlarmDoneAndUndoneTest {
    /** (Its effects go on, on the main thread, as on a phone; else on the thread that worked something out.) */
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    private var editing by mutableStateOf<Int?>(null)
    private var fresh by mutableIntStateOf(0)

    @Test fun whatIsDoneIsSaidAndCanBeUndone() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val repo = app.container.settings
        val zone = ZoneId.of("Asia/Dubai"); val wrong = mutableListOf<String>()
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        val list = AdhanViewModel(app); var editor = AdhanViewModel(app)
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalActivityResultRegistryOwner provides rule.activity) { NoorTheme(ThemeMode.DARK) { key(fresh) {
                val id = editing
                if (id == null) AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = list, onOpenAlarm = { editor = AdhanViewModel(app); editing = it })
                else AlarmScreen(PaddingValues(), id, { editing = null }, vm = editor)
            } } }
        }
        fun settle(times: Int = 12) {
            for (i in 0 until times) {
                @Suppress("UNCHECKED_CAST")
                for (vm in listOf(list, editor)) (AdhanViewModel::class.java.getDeclaredField("_readiness").apply { isAccessible = true }.get(vm) as MutableStateFlow<Readiness>).value =
                    Readiness(notificationsAllowed = true, canRequestNotifications = false, exactAlarms = true, alarmVolume = 0.7f, fullScreenAllowed = true)
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8)
            }
            rule.mainClock.advanceTimeBy(400); rule.waitForIdle()
        }
        fun alarms() = runBlocking { repo.current() }.alerts.alarms
        fun put(vararg a: PrayerAlarm) { runBlocking { repo.updateAlerts { it.copy(alarms = a.toList()) } }; editing = null; fresh++; rule.mainClock.advanceTimeBy(20_000); settle(30) }
        fun there(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
        fun tap(m: SemanticsMatcher, what: String, last: Boolean = false): Boolean {
            settle(); if (!there(m)) { wrong += "$what: not there to touch"; return false }
            val n = rule.onAllNodes(m).let { if (last) it.onLast() else it.onFirst() }.fetchSemanticsNode()
            rule.runOnUiThread { n.config[SemanticsActions.OnClick].action!!() }; settle(); return true
        }
        /** Words on the page, whatever its spaces are. */
        fun plain(x: CharSequence) = x.toString().replace(Regex("[\\p{Z}\\p{Cf}]+"), " ")
        fun sees(t: String) = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().any { n -> n.config[SemanticsProperties.Text].any { plain(it).contains(t) } }
        fun touchable(text: String) = SemanticsMatcher("says $text") { n -> n.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { plain(it) == text } } and hasClickAction()
        fun until(what: String, ok: () -> Boolean) { for (i in 0 until 150) { if (ok()) return; settle(2) }; wrong += "$what: did not come" }
        fun nothingAsked(m: String) { if (there(hasText("Save changes?"))) wrong += "$m: asked" }
        /** The rings of the user's alarms, and their snoozes, Android is armed with. */
        fun armed() = Shadows.shadowOf(app.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).scheduledAlarms.mapNotNull { it.operation }.map { Shadows.shadowOf(it).savedIntent }
            .filter { it.action == AlertScheduler.ACTION_ALARM }

        // Twenty, no two alike; one of them off, one skipped, one snoozed.
        val c = runBlocking { DailyConfig.get(repo.current(), app.container.timetables) }!!
        val twenty = (1..PrayerAlarm.MAX).map { i -> PrayerAlarm(i, Prayer.entries[i % 6], 5 + i, after = i % 2 == 0, enabled = i != 4, days = if (i % 3 == 0) 127 else 31, label = "Name $i",
            sound = if (i % 4 == 1) AlarmSound.RINGTONE else AlarmSound.PHONE_ALARM, vibrate = i % 2 == 0, snoozeMinutes = 1 + i, volumePercent = 40 + i) }
            .map { a -> if (a.id == 6) a.copy(skipDate = AlarmPlanner.next(c, a, Instant.now())!!.date) else a }
        put(*twenty.toTypedArray())
        runBlocking { AlertScheduler.reschedule(app) }
        val snooze = AlertScheduler::class.java.declaredMethods.first { it.name.startsWith("snoozeAlarm") && !it.name.contains("default") }.apply { isAccessible = true }
        snooze.invoke(AlertScheduler, app, 7, 7, LocalDate.now(zone).toString(), 8, "Name 7", null, false, 1); settle()
        val before = alarms(); assertEquals("the alarms are set", PrayerAlarm.MAX, before.size)
        val rang = armed(); if (rang.size < 19) wrong += "the test sees too few armed: ${rang.size}"
        fun reallyGone(what: String, ids: Set<Int>) {
            until("$what: deleted") { alarms().none { it.id in ids } }
            until("$what: Android is armed without them") { runBlocking { AlertScheduler.reschedule(app) }; armed().none { it.getIntExtra(AlertScheduler.EXTRA_ALARM, 0) in ids && !it.getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) } }
        }
        // 1. All twenty from the list, by the menu, and back.
        if (tap(hasTestTag("alarms_more"), "the list's menu")) {
            if (there(touchable("Settings"))) wrong += "the menu says Settings for the notice alone"
            if (!there(touchable("Upcoming alarm notification"))) wrong += "the menu does not name the notice"
            if (tap(touchable("Select"), "Select in the menu") && tap(hasText("All") and hasClickAction() or hasText("All"), "All") && tap(touchable("Delete"), "Delete")) {
                reallyGone("twenty", twenty.map { it.id }.toSet())
                if (!there(hasText("20 alarms deleted"))) wrong += "twenty: not said"
                if (tap(touchable("Undo"), "twenty: Undo", last = true)) {
                    until("twenty: back") { alarms().size == 20 }
                    if (alarms() != before) wrong += "twenty: not as they were: ${alarms().filterIndexed { i, a -> before.getOrNull(i) != a }}"
                    if (list.snoozed.value[7] == null) wrong += "twenty: the snooze is gone"
                    until("twenty: armed again") { runBlocking { AlertScheduler.reschedule(app) }; armed().map { it.getIntExtra(AlertScheduler.EXTRA_ALARM, 0) }.toSet() == rang.map { it.getIntExtra(AlertScheduler.EXTRA_ALARM, 0) }.toSet() }
                    if (there(hasText("20 alarms deleted"))) wrong += "twenty: still said after Undo"
                }
            }
        }
        // 2. One, in the editor; back once, then for good.
        for (undo in listOf(true, false)) {
            put(*twenty.toTypedArray()); editing = 7
            if (!tap(touchable("Delete alarm"), "Delete in the editor")) continue
            reallyGone("one", setOf(7)); if (editing != null) wrong += "one: the editor stayed"
            until("one: said") { there(hasText("Alarm deleted")) }
            if (undo) { if (tap(touchable("Undo"), "one: Undo", last = true)) until("one: back") { alarms() == before } }
            else { rule.mainClock.advanceTimeBy(12_000); settle(20); if (there(hasText("Alarm deleted"))) wrong += "one: said for ever"
                if (alarms().size != 19) wrong += "one: came back by itself"; until("one: its snooze over at the end") { list.snoozed.value[7] == null } }
        }
        // 3. Saved: the list says when that alarm rings, which is not the next one to ring.
        fun soonest(a: PrayerAlarm) = AlarmPlanner.next(c, a, Instant.now())!!.at
        val each = Prayer.entries.map { PrayerAlarm(1, it, 30, after = false, label = "one") }.sortedBy { soonest(it) }
        val near = each.first(); val far = each.last().copy(id = 2, label = "two", enabled = false)
        fun minutes(a: PrayerAlarm): Set<String> = (0..2L).map { k -> val left = com.noor.prayer.Countdowns.timeLeft(Instant.now().minusSeconds(30 * k), soonest(a)).toMinutes(); "Alarm in ${left / 60} h ${left % 60} min" }.toSet()
        put(near, far); editing = 2; settle()
        if (there(hasText("two") and hasSetTextAction())) rule.onNode(hasText("two") and hasSetTextAction()).performTextInput("x") else wrong += "the name's field is not there"
        val expected = minutes(far)
        if (tap(touchable("Save"), "Save")) {
            if (alarms().first { it.id == 2 }.enabled) until("saved: its own ring said, $expected") { expected.any { sees(it) } }
            rule.mainClock.advanceTimeBy(6_000); settle(); if (expected.any { sees(it) }) wrong += "saved: said for ever"
        }
        // 4. Back: nothing changed, it goes; something changed, it asks.
        // (With nothing of the page's own in its way Back is the app's, which leaves the page: here it would end the activity.)
        fun back(): Boolean { settle(); val d = rule.activity.onBackPressedDispatcher; if (!d.hasEnabledCallbacks()) return false; rule.runOnUiThread { d.onBackPressed() }; settle(); return true }
        fun name() = rule.onNode(hasSetTextAction())
        put(near, far)
        editing = 1; if (back()) wrong += "Back with nothing changed is held up"
        name().performTextInput("Z"); val was = alarms()
        if (!back() || !there(hasText("Save changes?"))) wrong += "Back with a change does not ask" else {
            if (alarms() != was) wrong += "Back saved by itself"
            tap(touchable("Discard"), "Discard"); if (editing != null) wrong += "Discard stays"; if (alarms() != was) wrong += "Discard changed the alarm"
            editing = 1; settle(); name().performTextInput("Z"); settle(); back(); tap(touchable("Save"), "Save in the question", last = true); until("Save in the question") { alarms().first { it.id == 1 }.label.contains("Z") }
            if (editing != null) wrong += "Save in the question stays"
            // Changed on a page of its own (Snooze), which stands in the editor's place meanwhile.
            put(near, far); editing = 1; settle()
            if (tap(touchable("Snooze"), "the Snooze row") && tap(touchable("30 minutes"), "30 minutes")) { back(); nothingAsked("Back from Snooze"); if (!back() || !there(hasText("Save changes?"))) wrong += "a change on the Snooze page is not asked about" }
        }
        // 5. The suggestions: with their times, from the planner; those not taken stay under a short list.
        put(); val times = AlarmPresets.ALL.map { a -> java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(soonest(a).atZone(zone)) }
        until("the suggestions' times $times") { times.all { sees(it) } }
        put(PrayerAlarm(1, Prayer.FAJR, 30, after = false, sound = AlarmSound.NOTIFICATION)); val rows = rule.onAllNodes(hasText("15 min before Fajr") or hasText("15 min before Dhuhr")).fetchSemanticsNodes().size
        if (rows < 2) wrong += "with one alarm the other suggestions are gone ($rows)"
        // 6. One that does not ring says so on its card.
        if (!there(hasText("Notification only", substring = true))) wrong += "the card does not say Notification only"
        println("DONE " + wrong.size + "\n" + wrong.joinToString("\n")); assertEquals("", wrong.joinToString("\n"))
    }
}
