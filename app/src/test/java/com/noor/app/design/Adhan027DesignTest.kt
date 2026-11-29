package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.alerts.CustomSound
import com.noor.alerts.SoundKind
import com.noor.alerts.SoundLibrary
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.adhan.AdhanViewModel
import com.noor.app.ui.adhan.PlayerState
import com.noor.app.ui.adhan.PreviewKey
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.SoundIds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
import java.util.Locale

/**
 * (0.27) The Adhan section as the owner asked on 28 November 2026: the one sound picker of the prayers and the alarms
 * (the Adhan Whole | Opening only, a voice's "Adhan | Fajr Adhan", the alert sounds Full | Short and Random, how long
 * each is), its player opened under the playing row, My sounds edited and a recording deleted (what it changes said
 * first), "Stop after" with its presets and Custom, the Master volume, and the alarm editor with its volume and 24 hours.
 *
 * The library as it ships (0.27: the owner's purchased voices, each with its Fajr Adhan and its opening, Dubai's, and
 * five alert sounds each with a full and a short version), read from `library.json`. Software renders
 * (build/design/adhan027), for looking at; not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-hdpi")
class Adhan027DesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var theme by mutableStateOf(ThemeMode.DARK)
    private var arabic by mutableStateOf(false)
    private var fontScale by mutableStateOf(1f)
    private var page by mutableStateOf<(@Composable (PaddingValues) -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)
    private var foot by mutableIntStateOf(112)

    @Test fun pages() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        // (The library's own catalogue, every file taken as present on the device.)
        val real = SoundLibrary.parse(File("src/main/assets/sounds/library.json").readText())
        assertTrue("every alert sound has a short version", real.filter { it.kind == SoundKind.ALT }.all { it.shortFile != null })
        SoundLibrary.replaceForTests(SoundLibrary(real, { true }, null))
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@Adhan027DesignTest.fontScale; setLayoutDirection(locale) }
            CompositionLocalProvider(
                LocalAmbientMotion provides false,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                NoorTheme(theme) {
                    NoorBackground {
                        key(fresh) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { page?.invoke(PaddingValues(top = 28.dp, bottom = foot.dp)) } }
                    }
                }
            }
        }
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[AdhanViewModel::class.java]
        assertTrue("the picker reads the catalogue it is given", vm.library.sounds.all { it.shortFile != null })
        fun settle() {
            for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun <T> field(name: String): MutableStateFlow<T> {
            @Suppress("UNCHECKED_CAST")
            return AdhanViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }.get(vm) as MutableStateFlow<T>
        }
        val readiness = field<com.noor.app.ui.adhan.Readiness>("_readiness")
        val customs = field<List<CustomSound>>("_custom")
        val player = field<PlayerState?>("_player")
        // (The user's recordings: one named for a voice, Al-Quds, which stood for that voice until Minhad had its own
        // recording, 0.27; two others.)
        val mine = listOf(
            CustomSound("custom.alquds01", "Al-Quds", 192.0, "mp3", 3_000_000, 1),
            CustomSound("custom.grandpa01", "Grandfather’s Adhan", 201.4, "m4a", 2_400_000, 2),
            CustomSound("custom.chime0001", "Desk chime", 4.2, "wav", 300_000, 3),
        )
        fun answer() {
            repeat(2) {
                Thread.sleep(250); settle()
                readiness.value = com.noor.app.ui.adhan.Readiness(notificationsAllowed = true, exactAlarms = true, alarmVolume = 0.7f, fullScreenAllowed = true)
                customs.value = mine
                settle()
            }
        }
        fun open(p: @Composable (PaddingValues) -> Unit) { page = p; fresh++; settle(); answer() }
        fun shown(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        fun click(en: String, ar: String = en) {
            val n = rule.onAllNodes(hasText(if (arabic) ar else en)).onFirst()
            // (Brought into sight when it is on the scrolling page; a sheet's rows are in sight already.)
            runCatching { n.performScrollTo() }
            n.performClick(); settle()
        }
        var saved = 0
        val shots = mutableListOf<String>()
        fun save(name: String) {
            rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            root.draw(canvas)
            // (A sheet or a dialog is a window of its own: drawn over the page where it stands, with the page dimmed.)
            val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
            @Suppress("UNCHECKED_CAST")
            val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<android.view.View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { v ->
                canvas.drawColor(android.graphics.Color.argb(110, 0, 0, 0))
                val at = IntArray(2).also { v.getLocationOnScreen(it) }
                // (A dialog's window is centred on the screen; Robolectric places it at the top.)
                val y = if (at[1] == 0 && v.height < root.height * 3 / 4) (root.height - v.height) / 2 else at[1]
                val x = if (at[0] == 0 && v.width < root.width) (root.width - v.width) / 2 else at[0]
                canvas.save(); canvas.translate(x.toFloat(), y.toFloat()); v.draw(canvas); canvas.restore()
            }
            File(File("build/design/adhan027").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            saved++; shots += name
        }
        fun each(langs: List<String>, shots: (String) -> Unit) {
            for (tag in langs) {
                arabic = tag == "ar"; fontScale = if (tag == "en_130") 1.3f else 1f; theme = if (tag == "en_light") ThemeMode.LIGHT else ThemeMode.DARK
                shots(tag)
            }
            arabic = false; fontScale = 1f; theme = ThemeMode.DARK
        }
        val all = listOf("en", "ar", "en_130", "en_light")
        val tab: @Composable (PaddingValues) -> Unit = { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}) }

        // 1. The tab: the Master volume, named, with the line that says every prayer follows it; Test in 5 seconds.
        runBlocking { repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE) } }
        each(all) { tag -> open(tab); save("tab_$tag") }
        open(tab)
        // (0.27 review: "Every prayer follows it" contradicted each prayer's own Volume; it sets them, which is true.)
        // (0.30 text pass: "Master volume" says it; the line under it, "Sets every prayer’s volume", is gone.)
        assertTrue("the master volume is named, with no line under it", shown("Master volume") && !shown("Sets every prayer’s volume"))
        assertTrue("the test is in five seconds", shown("Test in 5"))
        assertTrue("no footnote under every prayer", !shown("Sets all prayers at once"))

        // 2. The picker for every prayer: the voices with their lengths, each voice's Adhan | Fajr Adhan, the alert sounds
        // with Full | Short and Random, a notification, My sounds.
        each(all) { tag -> open { com.noor.app.ui.adhan.VoiceScreen(it, null, {}) }; save("sound_all_$tag") }
        open { com.noor.app.ui.adhan.VoiceScreen(it, null, {}) }
        assertTrue("Whole | Opening only", shown("Whole Adhan") && shown("Opening only"))
        assertTrue("Full | Short for the alert sounds", shown("Full") && shown("Short"))
        assertTrue("a voice with a Fajr recording: its usual Adhan or its Fajr Adhan", shown("Fajr Adhan"))
        assertTrue("lengths in minutes and seconds", shown("3:20") /* Makkah, 200.4 s */)
        // (0.27: Al-Quds has Minhad's recording now; the user's recording named for it is one of their sounds.)
        assertEquals("Al-Quds the voice, and the user's own recording of that name under My sounds", 2,
            rule.onAllNodes(hasText("Al-Quds")).fetchSemanticsNodes().size)
        assertTrue("no explanations", !shown("The whole call") && !shown("Phone’s usual sound") && !shown("A different voice each time") && !shown("in place of the Adhan"))
        // The player under the playing row: a third of the way through Makkah's Adhan, then held.
        each(listOf("en", "ar", "en_light")) { tag ->
            open { com.noor.app.ui.adhan.VoiceScreen(it, null, {}) }
            player.value = PlayerState(PreviewKey("adhan.makkah", false), 58_000, 200_400, playing = true); settle(); save("sound_all_playing_$tag")
        }
        player.value = PlayerState(PreviewKey("adhan.makkah", false), 58_000, 200_400, playing = false); settle(); save("sound_all_held_en")
        assertTrue("the time gone and the length", shown("0:58") && shown("3:20"))
        // (0.27 review) The Fajr control under the voice chosen only, and also under a voice being heard (its round button,
        // not chosen): a dense block of five controls before.
        assertEquals("the Fajr control under the chosen voice only", 1, rule.onAllNodes(hasText("Fajr Adhan")).fetchSemanticsNodes().size)
        run {
            val chosen = runBlocking { repo.current().alerts.alert(Prayer.DHUHR).soundId }
            val other = com.noor.app.ui.adhan.VOICE_LIBRARY_IDS.first { it != chosen && com.noor.app.ui.adhan.hasFajrVersion(it, vm.library, emptyList()) }
            player.value = PlayerState(vm.keyOf(com.noor.app.ui.adhan.Plays.Adhan(other, false, true), false)!!, 20_000, 180_000, playing = true); settle()
            assertEquals("and under the voice being heard", 2, rule.onAllNodes(hasText("Fajr Adhan")).fetchSemanticsNodes().size)
            save("sound_all_other_playing_en")
        }
        player.value = null; settle()

        // 3. Fajr's picker, and Dhuhr's on a short alert sound.
        each(listOf("en", "ar")) { tag -> open { com.noor.app.ui.adhan.VoiceScreen(it, Prayer.FAJR, {}) }; save("sound_fajr_$tag") }
        // Every voice has a Fajr Adhan (0.27): the control on each voice's row. Choosing Makkah's usual Adhan for Fajr
        // (the first row's), from the control on its row.
        open { com.noor.app.ui.adhan.VoiceScreen(it, Prayer.FAJR, {}) }
        val voicesWithFajr = vm.library.adhans.count { it.fajr }
        // (0.27 review: under the chosen voice only, no longer under each of the $voicesWithFajr voices that have one.)
        assertTrue(voicesWithFajr > 1)
        assertEquals("the Fajr control under the chosen voice", 1, rule.onAllNodes(hasText("Fajr Adhan")).fetchSemanticsNodes().size)
        rule.onAllNodes(hasText("Adhan")).fetchSemanticsNodes()
        click("Adhan")
        val fajrNow = runBlocking { repo.current().alerts.alert(Prayer.FAJR) }
        assertEquals("Fajr on Makkah's usual Adhan, chosen from its row", "adhan.makkah", fajrNow.soundId)
        save("sound_fajr_usual_en")
        click("Fajr Adhan")
        assertEquals("and back to its Fajr Adhan", SoundIds.DEFAULT_FAJR_ADHAN, runBlocking { repo.current().alerts.alert(Prayer.FAJR).soundId })
        val first = vm.library.sounds.first()
        runBlocking { repo.updateAlerts { s -> s.with(Prayer.DHUHR, s.alert(Prayer.DHUHR).copy(mode = AlertMode.SOUND, soundId = first.id, shortSound = true)) } }
        each(listOf("en", "ar")) { tag -> open { com.noor.app.ui.adhan.VoiceScreen(it, Prayer.DHUHR, {}) }; save("sound_dhuhr_short_$tag") }
        open { com.noor.app.ui.adhan.VoiceScreen(it, Prayer.DHUHR, {}) }
        click("Full")
        assertTrue("Full | Short applies to the sound chosen", runBlocking { !repo.current().alerts.alert(Prayer.DHUHR).shortSound })
        click("Short")
        // Random among the alert sounds.
        rule.onAllNodes(hasText("Random")).fetchSemanticsNodes().let { assertEquals("Random for the Adhan and for the alert sounds", 2, it.size) }
        rule.onAllNodes(hasText("Random"))[1].performScrollTo().performClick(); settle()
        val dhuhrNow = runBlocking { repo.current().alerts.alert(Prayer.DHUHR) }
        assertEquals(SoundIds.RANDOM_SOUND, dhuhrNow.soundId)
        assertTrue("short, as the switch says", dhuhrNow.shortSound)
        save("sound_dhuhr_random_en")

        // 4. My sounds: Edit, then a recording that Asr and an alarm use: what deleting it changes, said first.
        runBlocking { repo.updateAlerts { s ->
            s.with(Prayer.ASR, s.alert(Prayer.ASR).copy(mode = AlertMode.CUSTOM, soundId = "custom.grandpa01"))
                .withAlarm(PrayerAlarm(0, Prayer.FAJR, 30, after = false, sound = AlarmSound.CUSTOM, customId = "custom.grandpa01"))
        } }
        each(listOf("en", "ar")) { tag ->
            open { com.noor.app.ui.adhan.VoiceScreen(it, null, {}) }
            click("Edit", "تعديل"); save("mysounds_edit_$tag")
            click("Grandfather’s Adhan"); save("mysounds_delete_$tag")
            if (tag == "en") assertTrue("it says what happens to the prayers and the alarms", shown("Asr will play the Adhan instead") && shown("1 alarm will ring with the phone’s alarm sound"))
            click("Cancel", "إلغاء")
        }

        // 5. Stop after: the presets and Custom, with its wheels.
        each(listOf("en", "ar", "en_130")) { tag ->
            open { com.noor.app.ui.adhan.PrayerAlertScreen(it, Prayer.MAGHRIB, {}, {}) }; save("prayer_maghrib_$tag")
            click("Stop after", "الإيقاف بعد"); save("stop_after_$tag"); click("Custom", "مخصص"); save("stop_custom_$tag")
            click("Done", "تم")
        }
        runBlocking { repo.updateAlerts { s -> s.with(Prayer.MAGHRIB, s.alert(Prayer.MAGHRIB).copy(maxSeconds = 95)) } }
        open { com.noor.app.ui.adhan.PrayerAlertScreen(it, Prayer.MAGHRIB, {}, {}) }
        assertTrue("a length set by hand", shown("1\u00A0min 35\u00A0s"))
        save("prayer_maghrib_95s_en")

        // 6. The alarm editor: 24 hours before Fajr, at 60%; its sound page, the same picker with the phone's sounds.
        foot = 40
        runBlocking { repo.updateAlerts { it.withAlarm(PrayerAlarm(0, Prayer.FAJR, PrayerAlarm.MAX_MINUTES, after = false, label = "Tahajjud", volumePercent = 60)) } }
        val day = runBlocking { repo.current().alerts.alarms.first { it.minutes == PrayerAlarm.MAX_MINUTES }.id }
        each(all) { tag ->
            open { com.noor.app.ui.adhan.AlarmScreen(it, day, {}) }; save("alarm_24h_$tag")
            click("Sound", "الصوت"); save("alarm_sound_$tag")
        }
        open { com.noor.app.ui.adhan.AlarmScreen(it, day, {}) }
        assertTrue("24 hours before Fajr, in words", shown("24\u00A0h before Fajr"))
        assertTrue("its volume", shown("60%"))
        println("${javaClass.simpleName}: ${shots.size} pictures: ${shots.joinToString()}")
        SoundLibrary.replaceForTests(null)
        assertTrue("no page was rendered", saved > 0)
    }
}
