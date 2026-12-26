package com.noor.app.ui.components

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Park
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isToggleable
import androidx.core.app.ActivityOptionsCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.ui.adhan.AdhanScreen
import com.noor.app.ui.adhan.AdhanViewModel
import com.noor.app.ui.adhan.PrayerAlertScreen
import com.noor.app.ui.settings.SettingsSegmented
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.settings.SettingsViewModel
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.testing.steadyComposeRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/**
 * (26 December 2026) A switch goes with the finger; the writing follows. Here the phone's storage takes its time: until then
 * a switch stood still as long, and a second touch meanwhile sent the first one's choice again. Not written at all, it goes
 * back and one line says so. What hangs on the choice (the other switches, the head switch among them) goes by what is stored.
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h2600dp-hdpi")
class SwitchGoesWithTheFingerTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var opened by mutableStateOf(0)
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val repo get() = app.container.settings

    /** A store whose writes, one after the other, wait at the [gate]; [full], none of them is taken. */
    private class Disk(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        private val turn = Mutex()
        @Volatile var gate: CompletableDeferred<Unit>? = null
        @Volatile var full = false
        override val data = real.data
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = turn.withLock {
            gate?.await()
            if (full) throw IOException("write failed: ENOSPC (No space left on device) (test)")
            real.updateData(transform)
        }
    }
    private val delegate: Any by lazy { Class.forName("com.noor.app.data.SettingsRepositoryKt").getDeclaredField("dataStore\$delegate").apply { isAccessible = true }.get(null)!! }
    private fun instance() = delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }
    private val disk: Disk by lazy {
        // (The store itself, made by whoever asks first.)
        delegate.javaClass.methods.first { it.name == "getValue" && it.parameterCount == 2 }.apply { isAccessible = true }.invoke(delegate, app, SwitchGoesWithTheFingerTest::rule)
        @Suppress("UNCHECKED_CAST") Disk(instance().get(delegate) as DataStore<Preferences>).also { instance().set(delegate, it) }
    }
    @After fun end() { disk.gate?.complete(Unit); instance().set(delegate, null) }

    /** Android's questions for the notification permission; the answer is no, a moment later. */
    private var asked = 0
    private val questions = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                if (input == Manifest.permission.POST_NOTIFICATIONS) asked++
                android.os.Handler(Looper.getMainLooper()).post { dispatchResult(requestCode, false) }
            }
        }
    }

    private val wrong = mutableListOf<String>()
    private fun check(what: String, right: Boolean) { if (!right) wrong += what }

    /** (An alarm's switch by the alarm's name, the head switch by its title: what else they say comes and goes with them.) */
    private fun name(n: SemanticsNode): String {
        val said = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty(); val texts = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        return listOf("Wake", "Walk", head).firstOrNull { k -> (said + texts).any { k in it } } ?: said.joinToString(" ").ifBlank { texts.firstOrNull().orEmpty() }
    }
    private val head by lazy { app.getString(R.string.adhan_master) }
    private fun switches(): List<SemanticsNode> = rule.onAllNodes(isToggleable(), useUnmergedTree = inCards).fetchSemanticsNodes().filter { name(it).isNotEmpty() }
    /**
     * (An alarm's switch stands in a card that is touched itself: on a phone TalkBack finds both, the test's merged tree only the
     * card. The other tree has also Material's own switch in it, which has no name and which TalkBack does not find.)
     */
    private var inCards = false
    /** What TalkBack reads at each switch, by its name. */
    private fun states(): Map<String, ToggleableState> = switches().associate { name(it) to it.config[SemanticsProperties.ToggleableState] }
    private fun touch(which: String) { switches().firstOrNull { name(it) == which }.also { check("there is no switch $which among ${switches().map(::name)}", it != null) }?.config?.get(SemanticsActions.OnClick)?.action?.invoke() }

    /** [n] pictures, and what every switch says in each; until [until] holds, should that take longer. */
    private fun pictures(n: Int, until: () -> Boolean = { true }) = pictures(n, until, ::states)
    private fun <S> pictures(n: Int, until: () -> Boolean, see: () -> S): List<S> {
        val seen = ArrayList<S>(); val end = System.nanoTime() + 20_000_000_000L
        while (seen.size < n || (!until() && System.nanoTime() < end)) {
            shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); Thread.sleep(2); seen += see()
        }
        return seen
    }
    /** A choice of a few (the segmented control): its words, and the one that is chosen. */
    private fun words() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).fetchSemanticsNodes()
    private fun chosen(): Set<String> = words().filter { it.config[SemanticsProperties.Selected] }.map(::name).toSet()
    private fun choose(which: String) { words().first { name(it) == which }.config[SemanticsActions.OnClick].action!!.invoke() }
    /** Whether a word's segment is painted gold, seen near its edge: the chosen one's; the others stand on the bare track. */
    private fun gold(which: String): Boolean {
        val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
        val r = words().first { name(it) == which }.boundsInRoot
        val p = b.getPixel((r.left + 6 * rule.activity.resources.displayMetrics.density).toInt(), r.center.y.toInt())
        return (p shr 16 and 255) - (p and 255) > 60
    }
    private fun open(p: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = true; page = p; opened++
        for (i in 0 until 60) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); rule.mainClock.autoAdvance = false
    }
    private fun flipped(s: ToggleableState?) = if (s == ToggleableState.On) ToggleableState.Off else ToggleableState.On
    private fun written() = runBlocking { repo.current() }

    /** [which] is touched [times] times while the storage takes its time, and then writes. */
    private fun goes(where: String, which: String, times: Int) {
        val before = states(); val was = written()
        val gate = CompletableDeferred<Unit>(); disk.gate = gate
        var wanted = before[which]
        repeat(times) { i ->
            wanted = flipped(wanted); touch(which)
            val now = pictures(3).last()
            check("$where, $which: touched ${i + 1} times and not yet written, it says ${now[which]}, not $wanted", now[which] == wanted)
            check("$where, $which: ${(now - which).filter { it.value != before[it.key] }.keys} changed before anything was written", now - which == before - which)
        }
        check("$where, $which: something was written behind the gate", written() == was)
        disk.gate = null; gate.complete(Unit)
        val on = pictures(60) { times % 2 == 0 || written() != was }
        check("$where, $which: it jumps while it is written: ${on.map { it[which] }.distinct()}", on.all { it[which] == wanted })
        val after = pictures(150).last()
        check("$where, $which: in the end it says ${after[which]}, not $wanted", after[which] == wanted)
        check("$where, $which: what is stored ${if (written() == was) "has not" else "has"} changed after $times touches", (written() == was) == (times % 2 == 0))
    }

    /** [which] is touched, and the storage takes nothing. */
    private fun goesBack(where: String, which: String) {
        val before = states(); val was = written(); val said = ShadowToast.shownToastCount()
        val gate = CompletableDeferred<Unit>(); disk.gate = gate; disk.full = true
        touch(which)
        val now = pictures(3).last()
        check("$where, $which: on a full storage it says ${now[which]} at the touch", now[which] == flipped(before[which]))
        gate.complete(Unit); disk.gate = null
        val back = pictures(8) { ShadowToast.shownToastCount() > said && states() == before }
        val course = (listOf(now) + back).map { it[which] }.fold(emptyList<ToggleableState?>()) { l, s -> if (l.lastOrNull() == s) l else l + s }
        check("$where, $which: not written, it goes $course", course == listOf(flipped(before[which]), before[which]))
        check("$where, $which: said ${ShadowToast.shownToastCount() - said} times", ShadowToast.shownToastCount() == said + 1 && ShadowToast.getTextOfLatestToast() == app.getString(R.string.not_saved))
        check("$where, $which: stored all the same", written() == was)
        disk.full = false
    }

    /** Where the white thumb stands on a row's switch, 0 to 1 across it. */
    private fun thumb(which: String): Float {
        val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
        val r = switches().first { name(it) == which }.boundsInRoot; val d = rule.activity.resources.displayMetrics.density
        val end = r.right - 16 * d; val y = r.center.y.toInt()
        val white = ((end - 52 * d).toInt() until end.toInt()).filter { x -> val p = b.getPixel(x, y); minOf(p shr 16 and 255, p shr 8 and 255, p and 255) > 235 }
        return if (white.isEmpty()) -1f else (white.average().toFloat() - (end - 52 * d)) / (52 * d)
    }

    @Test fun everySwitchGoesWithTheFinger() {
        disk
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone(); repo.setSeasons(false); repo.setTheme(ThemeMode.DARK)
            repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE)
                .withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, false, label = "Wake")).withAlarm(PrayerAlarm(0, Prayer.DHUHR, 30, true, label = "Walk", enabled = false)) }
        }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalActivityResultRegistryOwner provides questions) {
                NoorTheme(ThemeMode.DARK) { NoorBackground { key(opened) { page?.invoke() } } }
            }
        }

        // The settings' rows; and one that asks something first: it waits for the answer.
        var questions = 0
        open { val vm: SettingsViewModel = viewModel(); val s = vm.settings.collectAsStateWithLifecycle().value
            if (s != null) Column {
                SettingsSegmented(Icons.Rounded.Park, "Theme", listOf(ThemeMode.SYSTEM to "Phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.theme) { vm.setTheme(it) }
                SettingsSwitch(Icons.Rounded.Park, "Seasons", null, s.seasons) { vm.setSeasons(it) }
                SettingsSwitch(Icons.Rounded.Notifications, "Asks first", null, false) { questions++ }
            } }
        goes("settings", "Seasons", 1)
        check("the thumb of a switch that is on stands at ${thumb("Seasons")}", thumb("Seasons") > 0.6f)
        goes("settings", "Seasons", 2); goes("settings", "Seasons", 3)
        check("the thumb of a switch that is off stands at ${thumb("Seasons")}", thumb("Seasons") in 0f..0.4f)
        goesBack("settings", "Seasons")
        // The segmented control: its gold is under the finger's choice before that is stored, and goes back when it is not taken.
        run {
            fun golden() = listOf("Phone", "Light", "Dark").filter(::gold)
            check("the theme at first: ${chosen()}, gold under ${golden()}", chosen() == setOf("Dark") && golden() == listOf("Dark"))
            val g = CompletableDeferred<Unit>(); disk.gate = g
            choose("Phone"); val a = pictures(3, { true }, ::chosen).last(); choose("Light"); val b = pictures(40, { true }, ::chosen)
            check("the theme, not yet written: $a, then ${b.distinct()}", a == setOf("Phone") && b.all { it == setOf("Light") })
            check("the gold before it is stored is under ${golden()}", golden() == listOf("Light"))
            check("the theme was written behind the gate", written().theme == ThemeMode.DARK)
            disk.gate = null; g.complete(Unit)
            val c = pictures(200, { written().theme == ThemeMode.LIGHT }, ::chosen)
            check("the theme jumps while it is written: ${c.distinct()}, stored ${written().theme}", c.all { it == setOf("Light") } && written().theme == ThemeMode.LIGHT)
            val said = ShadowToast.shownToastCount(); val full = CompletableDeferred<Unit>(); disk.gate = full; disk.full = true
            choose("Dark"); val d = pictures(3, { true }, ::chosen).last(); full.complete(Unit); disk.gate = null
            val e = pictures(8, { ShadowToast.shownToastCount() > said && chosen() == setOf("Light") }, ::chosen); disk.full = false
            check("the theme on a full storage: $d, then ${e.distinct()}, said ${ShadowToast.shownToastCount() - said} times",
                d == setOf("Dark") && e.last() == setOf("Light") && ShadowToast.shownToastCount() == said + 1 && written().theme == ThemeMode.LIGHT)
            pictures(40); check("the gold when it could not be stored is under ${golden()}", golden() == listOf("Light"))
        }
        touch("Asks first")
        check("a switch that asks first moved before the answer", pictures(40).all { it["Asks first"] == ToggleableState.Off } && questions == 1)

        // The Adhan tab: the head switch, the six prayers', and those for every prayer at once.
        val adhan = @Composable { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0) }
        open(adhan)
        val tab = switches().map(::name)
        check("the Adhan tab's switches: $tab", tab.size >= 9 && tab.first() == head && "Asr" in tab)
        for ((i, w) in tab.withIndex().filter { it.index > 0 }) goes("the Adhan tab", w, if (i % 3 == 0) 3 else 1)
        goes("the Adhan tab", head, 2)
        goesBack("the Adhan tab", head); goesBack("the Adhan tab", "Asr"); goesBack("the Adhan tab", tab.last())
        // All alerts off: Android's question comes once with the head switch, though the switch is on before the storage has it.
        runBlocking { repo.updateAlerts { it.copy(enabled = false) } }
        open(adhan); asked = 0
        goes("the Adhan tab, alerts off", head, 1)
        check("Android was asked $asked times for the notifications", asked == 1)
        // And one prayer's switch turns the alerts on for that prayer alone; the head switch follows once that is stored.
        runBlocking { repo.updateAlerts { it.copy(enabled = false) } }
        open(adhan)
        goes("the Adhan tab, alerts off", "Maghrib", 1)
        val one = written().alerts
        check("alone on: ${Prayer.entries.filter { one.alert(it).enabled }}, alerts ${one.enabled}", one.enabled && Prayer.entries.filter { one.alert(it).enabled } == listOf(Prayer.MAGHRIB))
        check("the head switch follows what is stored: ${states()[head]}", states()[head] == ToggleableState.On)

        // A prayer's own page.
        open { PrayerAlertScreen(PaddingValues(), Prayer.ASR, {}, {}) }
        val prayer = switches().map(::name)
        goes("Asr's page", prayer[0], 1); goes("Asr's page", prayer[0], 2); goesBack("Asr's page", prayer[0])
        // Its days; and two of them touched one after the other, the first not stored yet: both count.
        fun days() = written().alerts.alert(Prayer.ASR).days
        goes("Asr's page", "Monday", 1); goesBack("Asr's page", "Monday")
        run {
            val was = days(); val g = CompletableDeferred<Unit>(); disk.gate = g
            touch("Tuesday"); pictures(3); touch("Friday"); val two = pictures(3).last()
            check("Tuesday and Friday touched, not yet written: ${two["Tuesday"]}, ${two["Friday"]}", two["Tuesday"] == ToggleableState.Off && two["Friday"] == ToggleableState.Off)
            disk.gate = null; g.complete(Unit)
            val on = pictures(200) { days() != was }
            check("Tuesday and Friday jump while they are written", on.all { it["Tuesday"] == ToggleableState.Off && it["Friday"] == ToggleableState.Off })
            check("days stored after Tuesday and Friday: ${days().toString(2)}, before ${was.toString(2)}", days() == was and 2.inv() and 16.inv())
        }
        // The last day stays: a touch that writes nothing moves nothing, and leaves the choice before it as it is.
        runBlocking { repo.updateAlerts { it.with(Prayer.ASR, it.alert(Prayer.ASR).copy(days = 3)) } }
        pictures(60) { states()["Friday"] == ToggleableState.Off && states()["Tuesday"] == ToggleableState.On }
        run {
            val g = CompletableDeferred<Unit>(); disk.gate = g
            touch("Monday"); pictures(3); touch("Tuesday"); val one = pictures(3)
            disk.gate = null; g.complete(Unit)
            val on = one + pictures(200) { days() == 2 }
            check("the last day touched: Monday ${on.map { it["Monday"] }.distinct()}, Tuesday ${on.map { it["Tuesday"] }.distinct()}, stored ${days().toString(2)}",
                on.all { it["Monday"] == ToggleableState.Off && it["Tuesday"] == ToggleableState.On } && days() == 2)
        }

        // The alarms; and a card whose alarm goes away under the finger leaves nothing to the next one.
        var vm: AdhanViewModel? = null; inCards = true
        open { val v: AdhanViewModel = viewModel(); vm = v; AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = v) }
        goes("the alarms", "Walk", 1); goes("the alarms", "Wake", 2); goesBack("the alarms", "Wake")
        val gone = written().alerts.alarms.first { it.label == "Wake" }.id
        val stays = states()["Walk"]
        val gate = CompletableDeferred<Unit>(); disk.gate = gate
        touch("Wake"); rule.runOnUiThread { vm!!.deleteAlarm(gone) }
        pictures(3); disk.gate = null; gate.complete(Unit)
        val left = pictures(40) { states().keys == setOf("Walk") }
        check("an alarm deleted as it was touched left its choice to the next one: ${left.map { it["Walk"] }.distinct()}", left.all { it["Walk"] == stays } && left.last().keys == setOf("Walk"))

        rule.mainClock.autoAdvance = true
        assertEquals("", wrong.joinToString("\n"))
    }
}
