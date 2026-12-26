package com.noor.app.design

import android.Manifest
import android.app.Activity
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.onboarding.ADHAN
import com.noor.app.ui.onboarding.COVER
import com.noor.app.ui.onboarding.LocalWelcomeBare
import com.noor.app.ui.onboarding.OnboardingScreen
import com.noor.app.ui.onboarding.PLACE
import com.noor.app.ui.onboarding.WELCOME_LISTEN
import com.noor.app.ui.onboarding.WELCOME_SKY
import com.noor.app.ui.onboarding.Voice
import com.noor.app.ui.onboarding.WelcomeDay
import com.noor.app.ui.onboarding.voiceForTests
import com.noor.app.ui.onboarding.composedForTests
import com.noor.app.ui.onboarding.shownForTests
import com.noor.app.ui.opening.LocalOpening
import com.noor.app.ui.opening.OpeningMode
import com.noor.app.ui.opening.OpeningState
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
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
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.time.Instant
import java.util.Locale
import java.util.TimeZone

/**
 * The welcome (0.33: three moments on the home screen's own sky): every state of it drawn, in English and Arabic, on
 * a phone (412 x 915 dp; also with text at 1.5 and at 2), a small phone (360 x 640; also with text at 1.3), the
 * smallest (320 x 568), an unfolded Fold (673 x 841, and turned: 841 x 673), a phone on its side (915 x 412) and a
 * tablet (800 x 1280, and on its side), in the dark theme and (the phone) the light one, to build/design/welcome; and
 * what must hold of it, checked:
 *
 * - every word is read against what is really drawn under it (the same frame drawn again without its words): 4.5:1,
 *   or 3:1 for the large ones written on the sky itself; on the cover, at every hour of the day the sky passes through;
 * - no button is cut off, on any size, in either language; no two texts overlap; where the text is not made larger
 *   than 1.3 every word is whole on the screen without scrolling, and at any size every word can be reached; each
 *   moment has one heading; each language shows its own script only;
 * - what the welcome asks and records: the location (allowed: the place follows the phone, its name and next prayer
 *   are shown, and the welcome goes on by itself; refused, or "Choose a city instead": the location page is opened),
 *   the Adhan (on, with Android's notification permission; then, only where exact alarms are not allowed, the same
 *   moment says why and opens Android's page for this app), "Not now", the way back, and that the background location
 *   is no longer asked for here;
 * - a button tapped twice acts once (0.33: two quick taps on the cover's button used to answer the place's question);
 * - the Adhan's preview plays and stops, and stops when the moment is left;
 * - with ambient motion off nothing moves; with it on, the day's own motion recomposes nothing but the sky's picture.
 *
 * Robolectric: software renders and the app's real code, not a phone. Android's own permission dialogs do not exist
 * here: the permissions are granted (or refused) beforehand, so each request answers at once. No sound is heard:
 * Robolectric's media player stands in for the phone's.
 * One test method: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1300dp-h1300dp-xhdpi")
class WelcomeDesignTest {
    // (0.35 release) The welcome's own work comes back to the main thread, as on a phone (WidgetEditorDesignTest says
    // why). By default it could carry on on a background thread, and on GitHub's machine it now and then reached
    // Android's main loop from there ("main looper can only be controlled from main thread": "the place found and the
    // Adhan", 6 and 8 December 2026). Such work then waits in this dispatcher's queue until the main thread runs it, as
    // a phone's main loop does: [pump] runs both (without it, the first try on GitHub waited 10 s for the home screen
    // while the welcome's last step, after its record was written, stood in the queue: "exact alarms").
    private val effects = kotlinx.coroutines.test.StandardTestDispatcher()
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(effects)

    private var arabic by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)
    private var frameW by mutableIntStateOf(412)
    private var frameH by mutableIntStateOf(915)
    private var ambient by mutableStateOf(false)
    private var fresh by mutableIntStateOf(0)
    private var bare by mutableStateOf(false)
    private var theme by mutableStateOf(ThemeMode.DARK)
    private var opening by mutableStateOf(OpeningState.None)
    /** Android answers every permission request with no (Robolectric shows no dialog, and so never says no by itself). */
    private var refusing by mutableStateOf(false)
    private val refuser = object : androidx.activity.result.ActivityResultRegistryOwner {
        override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {
                @Suppress("UNCHECKED_CAST")
                when (input) {
                    is Array<*> -> dispatchResult(requestCode, (input as Array<String>).associateWith { false } as O)
                    is String -> dispatchResult(requestCode, false as O)
                    else -> {}
                }
            }
        }
    }
    private var finished = 0
    private var city = 0
    private val problems = mutableListOf<String>()
    private val dir = File("build/design/welcome")
    private val colors get() = if (theme == ThemeMode.LIGHT) DayColors else NightColors

    private data class Frame(val tag: String, val w: Int, val h: Int, val scale: Float)

    @Test fun theWelcome() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        // A Monday afternoon in Dubai: the next prayer is Asr.
        WelcomeDay.clockForTests = { Instant.parse("2026-11-30T09:20:00Z") }
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        dir.deleteRecursively(); dir.mkdirs()
        val location = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        Shadows.shadowOf(app).grantPermissions(*location, Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        // (Robolectric's media player plays any sound as fifteen silent seconds; its alarm volume starts at nothing.)
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(15_000, 0) }
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 5, 0)
        // The preview's sound: a stand-in that counts (nothing can be heard here); the app's own player has a part of its own below.
        val voice = object : Voice {
            var playing: String? = null; var plays = 0; var stops = 0; var percent = 0
            override fun play(file: String, percent: Int, onEnd: () -> Unit) { playing = file; plays++; this.percent = percent }
            override fun stop() { playing = null; stops++ }
        }
        voiceForTests = voice
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@WelcomeDesignTest.fontScale; setLayoutDirection(locale) }
            CompositionLocalProvider(
                LocalAmbientMotion provides ambient,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                // (The frame stands at the window's left in both languages; the page inside it has its own direction.)
                LocalLayoutDirection provides LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides if (refusing) refuser else rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalOpening provides opening,
                LocalWelcomeBare provides bare,
            ) {
                NoorTheme(theme) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF202020))) {
                        Box(Modifier.size(frameW.dp, frameH.dp).clipToBounds()) {
                            CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                                key(fresh) { OnboardingScreen(PaddingValues(top = 28.dp, bottom = 16.dp), onChooseCity = { city++ }, onFinished = { finished++ }) }
                            }
                        }
                    }
                }
            }
        }

        val frames = listOf(Frame("phone", 412, 915, 1f), Frame("small", 360, 640, 1f), Frame("small_130", 360, 640, 1.3f), Frame("tiny", 320, 568, 1f), Frame("fold", 673, 841, 1f),
            Frame("phone_150", 412, 915, 1.5f), Frame("phone_200", 412, 915, 2f), Frame("landscape", 915, 412, 1f), Frame("fold_turned", 841, 673, 1f),
            Frame("tablet", 800, 1280, 1f), Frame("tablet_turned", 1280, 800, 1f))

        // ---- Before the place is known: the cover and the place's question, in each size and language -------------
        for (f in frames) for (ar in listOf(false, true)) scenario("the cover and the place, ${f.tag} ${if (ar) "ar" else "en"}") {
            set(f, ar); open()
            page("0_cover_${tag(f)}", f, t("Continue", "متابعة"), null)
            // (0.33 review) The still cover is just after sunrise: "Shuruq" stands by the rising Sun, on its side of the
            // sky (it stood in the middle, far from it; the sky is never mirrored, so the left in both languages).
            // (Round 12b, the owner's wave, 9 December 2026) Until the wave the rising Sun stood at the arch's foot near the
            // sky's left edge, and "by it" was written as the tag's centre in the left 42 % of the width. On the wave the
            // screen's edges are the true midnights, so just after sunrise the Sun stands further in (some 100 dp on a
            // common phone) and the tag, beside it, a little past that line. So the lock is now what was meant: the tag's
            // nearest side within the Sun's gap ([SunTag.GAP_DP]) of the Sun across, and its centre on the Sun's (left) half.
            // (Across, SunTag puts the tag's nearest side n.x·(gap + |n.y|·h/2) − (1 − n.x)·w/2 from the Sun, n the way
            // inward: at most the gap and half the tag's height.)
            rule.onAllNodesWithTag(com.noor.app.ui.onboarding.WELCOME_TAG).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.let { b ->
                val d = rule.activity.resources.displayMetrics.density
                val sky = rule.onNodeWithTag(WELCOME_SKY).fetchSemanticsNode().boundsInRoot
                // (The Sun's x on the wave depends only on the width and the day, not on the heights given here.)
                val g = com.noor.app.ui.today.SkyGeometry(WelcomeDay.scene, sky.width, sky.height * 0.7f, sky.height * 0.4f, sky.height)
                val sunX = sky.left + g.x(dayShown())
                val gap = maxOf(0f, b.left - sunX, sunX - b.right) / d
                if (gap > com.noor.app.ui.onboarding.SunTag.GAP_DP + b.height / 2 / d + 1f || b.center.x > sky.left + sky.width / 2)
                    problems += "0_cover_${tag(f)}: the moment's tag is not by the rising Sun (its centre at ${b.center.x / d} dp of ${f.w}, ${gap} dp from the Sun at ${sunX / d} dp)"
            } ?: run { problems += "0_cover_${tag(f)}: no tag" }
            click("Continue", "متابعة")
            page("1_place_${tag(f)}", f, t("Use my location", "استخدام موقعي"), t("Choose a city instead", "اختيار مدينة بدلًا من ذلك"))
        }
        set(frames[0], false)

        // ---- The cover's sky through the day: its words against it at every hour ---------------------------------------
        for (f in listOf(frames[0], frames[1], frames[7])) for (ar in listOf(false, true)) scenario("the cover's day, ${f.tag} ${if (ar) "ar" else "en"}") {
            set(f, ar); open()
            for (i in 0 until 48) {
                moveDay(i / 48f)
                val name = "day ${"%02d".format(i / 2)}:${if (i % 2 == 0) "00" else "30"} ${tag(f)}"
                words(name, f, wholeOnly = false, primary = t("Continue", "متابعة"))
                if (f.tag == "phone" && !ar && i % 4 == 2) save(capture(), "0_cover_day_${"%02d".format(i / 2)}h")            }
        }
        set(frames[0], false)

        // ---- What the welcome does, while no place is known ------------------------------------------------------------
        // Every answer yes. The place is looked for and not found here (no location service): after three seconds the
        // welcome goes on by itself. Then the Adhan, with Android's notification permission; exact alarms are allowed.
        scenario("every answer yes") {
            finished = 0; city = 0
            open(); click("Continue", "")
            assertEquals(PLACE, shownForTests?.step)
            tap("Use my location")
            assertTrue("The place is being looked for", shownForTests?.seeking == true)
            wait("the place follows the phone") { runBlocking { repo.current() }.locationMode == LocationMode.AUTO }
            settle(); settle(2000)
            assertEquals("After three seconds the welcome goes on", ADHAN, shownForTests?.step)
            has("Hear the Adhan at each prayer")
            page("2_adhan_noplace_phone_en", frames[0], "Turn on the Adhan", "Not now")
            assertTrue("Before the Adhan's answer the alerts are off", !runBlocking { repo.current() }.alerts.enabled)
            assertTrue("The welcome is not done before its last answer", !runBlocking { repo.current() }.onboardingDone)
            click("Turn on the Adhan", "")
            wait("the answers recorded") { runBlocking { repo.current() }.let { it.onboardingDone && it.alerts.enabled && it.locationMode == LocationMode.AUTO } }
            wait("the home screen opened") { finished == 1 }
            assertEquals(0, city)
            assertTrue("The background location is not asked for in the welcome (Settings has it)", !runBlocking { repo.current() }.backgroundUpdates)
        }

        // Exact alarms (0.25). Not allowed: the Adhan's moment itself says why, and its button opens Android's own
        // page for this app; coming back from it ends the welcome.
        scenario("exact alarms") {
            ShadowAlarmManager.setCanScheduleExactAlarms(false)
            finished = 0; city = 0
            open(); toAdhan(); click("Turn on the Adhan", "")
            has("The Adhan, on the minute")
            assertEquals("Still the Adhan's moment", ADHAN, shownForTests?.step)
            assertEquals("The welcome waits for the answer", 0, finished)
            val shadow = Shadows.shadowOf(rule.activity)
            while (shadow.nextStartedActivityForResult != null) { /* (what was started before) */ }
            click("Allow exact alarms", "")
            val asked = shadow.nextStartedActivityForResult
            assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, asked?.intent?.action)
            assertEquals("package:" + rule.activity.packageName, asked?.intent?.dataString)
            assertEquals("The welcome waits while Android's page is open", 0, finished)
            rule.runOnUiThread { shadow.receiveResult(asked!!.intent, Activity.RESULT_CANCELED, null) }
            settle()
            wait("the home screen opened after Android's page") { finished == 1 }
            assertTrue("The Adhan stays on", runBlocking { repo.current() }.alerts.enabled)
            // "Not now" there: the welcome ends, the Adhan stays on (the Adhan tab says what is missing).
            finished = 0
            open(); toAdhan(); click("Turn on the Adhan", ""); click("Not now", "")
            wait("the home screen opened") { finished == 1 }
            assertTrue("The Adhan stays on", runBlocking { repo.current() }.alerts.enabled)
            // Back from there to the Adhan's question, and "Not now" on it: the Adhan is off again.
            finished = 0
            open(); toAdhan(); click("Turn on the Adhan", "")
            has("The Adhan, on the minute"); back(); has("Hear the Adhan at each prayer"); click("Not now", "")
            wait("the home screen opened") { finished == 1 }
            wait("the Adhan off again") { !runBlocking { repo.current() }.alerts.enabled }
        }
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        // The way back: each moment returns to the one before, and from the cover nothing holds the back gesture.
        scenario("the way back, and a city instead") {
            open(); toAdhan(); back(); has("Use my location"); back(); has("Prayer times from the sky above you")
            assertTrue("On the cover the back gesture is Android's own (it leaves the app)", !rule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
            // "Choose a city instead": the location page is opened (over the welcome, which is not done yet).
            finished = 0; city = 0
            click("Continue", ""); click("Choose a city instead", "")
            assertEquals("The location page opened", 1, city)
            assertEquals(0, finished)
            assertTrue("The welcome is not done while the city is chosen", shownForTests?.leaving == false)
        }
        // The location refused: the same.
        scenario("the location refused") {
            runBlocking { repo.setLocationMode(LocationMode.MANUAL) }
            refusing = true
            finished = 0; city = 0
            open(); click("Continue", ""); click("Use my location", "")
            assertEquals("Refused: the location page opened", 1, city)
            assertTrue("Nothing is looked for", shownForTests?.seeking == false)
            assertEquals("…and the place does not follow the phone", LocationMode.MANUAL, runBlocking { repo.current() }.locationMode)
            assertEquals(0, finished)
            // (Bug hunt, 11 December 2026) The refusal is on record, as the location page's own refusals are: refused twice
            // here, the page's "Use my current location" did nothing at its first touch.
            assertTrue("The refusal is remembered", com.noor.app.ui.components.refusedBefore(app, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        refusing = false

        // A button tapped twice acts once. The cover's: the place's question is on show, and has not been answered.
        scenario("a button tapped twice") {
            runBlocking { repo.setLocationMode(LocationMode.MANUAL) }
            open()
            rule.onAllNodes(hasText("Continue")).onFirst().performClick()
            rule.onAllNodes(hasText("Continue") or hasText("Use my location")).onFirst().performClick()
            settle()
            assertEquals("Two taps on the cover's button: the place's question", PLACE, shownForTests?.step)
            assertTrue("…and it has not been answered", shownForTests?.seeking == false && runBlocking { repo.current() }.locationMode == LocationMode.MANUAL)
            // The place's: asked once.
            // (While the place is looked for the same button says "Continue": a second tap there is the same tap again.)
            tap("Use my location"); rule.onAllNodes(hasText("Use my location") or hasText("Continue")).onFirst().performClick(); settle(); settle(2000)
            assertEquals(ADHAN, shownForTests?.step)
            assertTrue("Two taps on the place's button did not answer the Adhan's question", !runBlocking { repo.current() }.alerts.enabled)
            // The last: the welcome ends once.
            finished = 0
            rule.onAllNodes(hasText("Not now")).onFirst().performClick(); rule.onAllNodes(hasText("Not now")).onFirst().performClick(); settle()
            wait("the home screen opened") { finished >= 1 }
            settle()
            assertEquals("Two taps on Not now end the welcome once", 1, finished)
            assertTrue(!runBlocking { repo.current() }.alerts.enabled)
        }
        runBlocking { repo.updateAlerts { it.copy(enabled = false) } }

        // ---- The Adhan's preview ----------------------------------------------------------------------------------------
        scenario("the Adhan's preview") {
            fun says() = rule.onNodeWithTag(WELCOME_LISTEN).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first()
            // What it plays is the opening of the default voice, a recording that is in the app.
            val entry = com.noor.alerts.SoundLibrary.get(app).byId(com.noor.prayer.alerts.SoundIds.DEFAULT_ADHAN)
            assertTrue("The default voice has an opening of a few seconds", entry?.shortFile != null && (entry.shortSeconds ?: 0.0) in 5.0..20.0)
            app.assets.open(entry!!.shortFile!!).use { assertTrue(it.read() >= 0) }
            open(); toAdhan()
            assertEquals("Listen to the Adhan", says())
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            assertEquals("While it plays the button stops it", "Stop", says())
            assertEquals("The opening of the default voice, not at full voice", entry.shortFile to 70, voice.playing to voice.percent)
            page("2_adhan_playing_phone_en", frames[0], "Turn on the Adhan", "Not now")
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            assertEquals("Listen to the Adhan", says())
            assertTrue("Stopped", voice.playing == null)
            // Left while it plays: it stops (the way back; the way on; the answer).
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle(); assertTrue(voice.playing != null)
            back(); assertTrue("Back: it stops", voice.playing == null)
            click("Use my location", ""); settle(2000)
            assertEquals("Here again: nothing plays", "Listen to the Adhan", says())
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle(); assertTrue(voice.playing != null)
            click("Not now", "")
            assertTrue("The welcome left: it stops", voice.playing == null)
            // A phone set to silent: softly.
            open(); toAdhan()
            audio.ringerMode = android.media.AudioManager.RINGER_MODE_SILENT
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            assertEquals("On a phone set to silent the preview is soft", 35, voice.percent)
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
            // (0.35) The alarm volume at nothing: Minhad sets it itself while it sounds, so nothing is said and it plays.
            audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 0, 0)
            com.noor.alerts.AlarmVolume.fixedForTests = false
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            assertTrue("no note where Minhad sets the volume itself", rule.onAllNodesWithText(volumeOff).fetchSemanticsNodes().isEmpty())
            assertTrue("…and it plays", voice.playing != null)
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            // On a phone whose volume is fixed (the one kind where the phone's alarm volume still rules): it says so and
            // plays nothing.
            com.noor.alerts.AlarmVolume.fixedForTests = true
            val plays = voice.plays
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            has(volumeOff)
            assertEquals("Listen to the Adhan", says())
            assertEquals("Nothing was played", plays, voice.plays)
            page("2_adhan_volume_off_phone_en", frames[0], "Turn on the Adhan", "Not now")
            // (0.33 review) "Turn up": the alarm volume goes up (Android's own panel shows it) and the opening plays.
            click("Turn up", "رفع الصوت")
            assertTrue("The alarm volume is up", audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM) > 0)
            assertEquals("…and the opening plays", plays + 1, voice.plays)
            assertTrue("…and the note is gone", rule.onAllNodesWithText(volumeOff).fetchSemanticsNodes().isEmpty())
            has("Change it any time on the Adhan tab.")
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            // Said as soon as the Adhan's moment comes, before anything is played (the Adhan rings at that volume).
            audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 0, 0)
            for (f in listOf(frames[0], frames[3], frames[6], frames[7], frames[9])) for (ar in listOf(false, true)) {
                set(f, ar); open(); toAdhan()
                has(t(volumeOff, "صوت المنبّه صفر: لن يُسمع الأذان."))
                page("2_adhan_volume_off_${tag(f)}", f, t("Turn on the Adhan", "تشغيل الأذان"), t("Not now", "ليس الآن"))
                // The note's words read as a sentence, not a column of a word or two a line: never more than three
                // lines (at 200 % "Turn up" goes under them), and "Turn up" whole on its plate.
                val d = rule.activity.resources.displayMetrics.density
                val words = rule.onAllNodesWithText(t(volumeOff, "صوت المنبّه صفر: لن يُسمع الأذان."), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
                val plate = rule.onAllNodesWithTag(com.noor.app.ui.onboarding.WELCOME_VOLUME, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
                val up = rule.onAllNodesWithText(t("Turn up", "رفع الصوت"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
                val line = (if (ar) 24 else 22) * f.scale * d
                if (words.height > 3.5f * line) problems += "2_adhan_volume_off_${tag(f)}: the note's words take ${"%.1f".format(words.height / line)} lines"
                if (up.left < plate.left - 1 || up.right > plate.right + 1 || up.top < plate.top - 1 || up.bottom > plate.bottom + 1) problems += "2_adhan_volume_off_${tag(f)}: \"Turn up\" is not whole on its plate"
            }
            set(frames[0], false)
        }
        com.noor.alerts.AlarmVolume.fixedForTests = null
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 5, 0)
        // The same button with the app's own player behind it (Robolectric's media player standing in for the phone's).
        scenario("the app's own player") {
            voiceForTests = null
            open(); toAdhan()
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
            assertEquals("The app's own player took the opening and plays", "Stop", rule.onNodeWithTag(WELCOME_LISTEN).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first())
            rule.onNodeWithTag(WELCOME_LISTEN).performClick(); settle()
        }
        voiceForTests = voice
        runBlocking { repo.updateAlerts { it.copy(enabled = false) } }

        // ---- The place known: its name and its next prayer in the sky, and the Adhan's moment --------------------------
        runBlocking {
            repo.saveLocation(KnownLocation(GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "AE", null, System.currentTimeMillis(), placeNameAr = "دبي"))
            repo.setLocationMode(LocationMode.AUTO)
        }
        wait("the place known") { runBlocking { repo.current() }.lastLocation != null }
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        for (f in frames) for (ar in listOf(false, true)) scenario("the place found and the Adhan, ${f.tag} ${if (ar) "ar" else "en"}") {
            set(f, ar); open(); click("Continue", "متابعة")
            wait("the place's name on show") { settle(100); shownForTests?.found?.prayer != null }
            tap(t("Use my location", "استخدام موقعي"))
            assertTrue("The place is shown before the welcome goes on", shownForTests?.let { it.step == PLACE && it.seeking && it.found != null } == true)
            // (0.33 review: nothing is asked while the place is shown, but the way on is: "Continue", where the buttons were.)
            page("1_place_found_${tag(f)}", f, t("Continue", "متابعة"), null, ignore = setOf(t("Choose a city instead", "اختيار مدينة بدلًا من ذلك")))
            sunWhereTheHourIs("1_place_found_${tag(f)}")
            thinSpace("1_place_found_${tag(f)}")
            settle()
            assertEquals("…and then it goes on by itself", ADHAN, shownForTests?.step)
            page("2_adhan_${tag(f)}", f, t("Turn on the Adhan", "تشغيل الأذان"), t("Not now", "ليس الآن"))
            sunWhereTheHourIs("2_adhan_${tag(f)}")
            click("Turn on the Adhan", "تشغيل الأذان")
            page("3_adhan_exact_${tag(f)}", f, t("Allow exact alarms", "السماح بالمنبّهات الدقيقة"), t("Not now", "ليس الآن"))
            runBlocking { repo.updateAlerts { it.copy(enabled = false) } }
        }
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        runBlocking { repo.updateAlerts { it.copy(enabled = false) } }
        set(frames[0], false)
        // "Continue" while the place is shown: on to the Adhan at once.
        scenario("Continue while the place is shown") {
            open(); click("Continue", ""); wait("the place") { settle(100); shownForTests?.found?.prayer != null }
            tap("Use my location")
            assertTrue(shownForTests?.seeking == true)
            settle(450)
            rule.onAllNodes(hasText("Continue")).onFirst().performClick(); settle(100)
            assertEquals("Continue goes on at once", ADHAN, shownForTests?.step)
        }
        runBlocking { repo.updateAlerts { it.copy(enabled = false) } }
        scenario("the place and its next prayer, said") {
            open(); click("Continue", ""); wait("the place") { settle(100); shownForTests?.found?.prayer != null }
            tap("Use my location")
            val said = rule.onAllNodes(SemanticsMatcher("said") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.startsWith("Dubai. Next prayer: Asr, 3:") == true }).fetchSemanticsNodes()
            assertTrue("The place and its next prayer are said as one to TalkBack", said.isNotEmpty())
        }

        // The light theme, and the other digits with the 24-hour clock.
        theme = ThemeMode.LIGHT
        for (ar in listOf(false, true)) scenario("the light theme ${if (ar) "ar" else "en"}") {
            set(frames[0], ar); open()
            page("light_0_cover_${tag(frames[0])}", frames[0], t("Continue", "متابعة"), null)
            click("Continue", "متابعة"); wait("the place") { settle(100); shownForTests?.found?.prayer != null }
            page("light_1_place_${tag(frames[0])}", frames[0], t("Use my location", "استخدام موقعي"), t("Choose a city instead", "اختيار مدينة بدلًا من ذلك"))
            click("Use my location", "استخدام موقعي"); settle()
            page("light_2_adhan_${tag(frames[0])}", frames[0], t("Turn on the Adhan", "تشغيل الأذان"), t("Not now", "ليس الآن"))
        }
        theme = ThemeMode.DARK
        scenario("the other digits and the 24-hour clock") {
            runBlocking { repo.setNumerals(Numerals.ARABIC_INDIC); repo.setTimeFormat(TimeFormat.H24) }
            set(frames[0], true); open(); click("", "متابعة")
            wait("the other digits") { settle(100); shownForTests?.found?.time?.first?.any { it in '٠'..'٩' } == true }
            // (The place's question is asked under an empty sky, whatever was known before.)
            assertTrue("No place over the place's question", rule.onAllNodesWithTag(com.noor.app.ui.onboarding.WELCOME_PLACE).fetchSemanticsNodes().isEmpty())
            tap("استخدام موقعي")
            page("1_place_found_digits_24h_phone_ar", frames[0], "متابعة", null, ignore = setOf("اختيار مدينة بدلًا من ذلك"))
            thinSpace("1_place_found_digits_24h_phone_ar")
        }
        runBlocking { repo.setNumerals(Numerals.WESTERN); repo.setTimeFormat(TimeFormat.H12) }
        set(frames[0], false)

        // ---- With ambient motion off nothing moves ----------------------------------------------------------------
        scenario("nothing moves without motion") {
            open()
            // The next moment is there within a few frames (the tap, the composition, the drawing: the test's clock runs
            // only as long as something is still to be done), and from then on nothing changes.
            val t0 = rule.mainClock.currentTime
            rule.onAllNodes(hasText("Continue")).onFirst().performClick()
            rule.waitForIdle()
            val took = rule.mainClock.currentTime - t0
            assertEquals("The next moment is on show", PLACE, shownForTests?.step)
            assertTrue("The next moment took $took ms to come and settle", took <= 6 * 16)
            rule.mainClock.autoAdvance = false
            repeat(3) { rule.mainClock.advanceTimeByFrame() }
            val soon = capture()
            rule.mainClock.advanceTimeBy(4000)
            val later = capture()
            save(soon, "still_soon"); save(later, "still_later")
            assertTrue("With ambient motion off the next moment is there at once and nothing moves after", same(soon, later))
        }

        // ---- With motion on: frames of the way in, of the day passing, of a finger on the sky, of each change of
        // moment and of the way out (to look at), and what the day's motion costs --------------------------------------
        scenario("motion") {
            rule.mainClock.autoAdvance = false
            val d = rule.activity.resources.displayMetrics.density
            opening = OpeningState(OpeningMode.NONE).apply { mark = Rect((412 - 288) / 2f * d, (915 - 288) / 2f * d, (412 + 288) / 2f * d, (915 + 288) / 2f * d) }
            ambient = true; fresh++
            // (The first frames are the composing of the new welcome.)
            repeat(4) { rule.mainClock.advanceTimeByFrame() }
            film("motion_in", listOf(0, 200, 500, 800, 1200, 1700, 2600))
            // The day, passing by itself: nothing is composed again but the sky's own picture (and the tag when the prayer changes).
            val before = composedForTests
            film("motion_day", listOf(1000, 3000, 5000, 7000, 9000, 11000, 13000, 15000, 17000))
            assertTrue("Seventeen seconds of the day passing composed the welcome again ${composedForTests - before} times", composedForTests - before <= 2)
            // A finger on the sky takes the Sun.
            rule.onNodeWithTag(WELCOME_SKY).performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.75f, height * 0.5f)); moveBy(androidx.compose.ui.geometry.Offset(-40f, 0f)) }
            rule.mainClock.advanceTimeBy(100)
            rule.onNodeWithTag(WELCOME_SKY).performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(width * 0.52f, height * 0.5f)) }
            film("motion_drag", listOf(100, 400, 900))
            assertTrue("Under the finger a little past the middle of the sky it is just after noon: ${dayShown()}", (dayShown() - WelcomeDay.at(Prayer.DHUHR)).let { it > 0.0 && it < 0.04 })
            has("Dhuhr")
            rule.onNodeWithTag(WELCOME_SKY).performTouchInput { up() }
            rule.mainClock.advanceTimeBy(600)
            rule.onAllNodes(hasText("Continue")).onFirst().performClick()
            film("motion_to_place", listOf(60, 160, 320, 700, 1600))
            rule.onAllNodes(hasText("Use my location")).onFirst().performClick()
            film("motion_found", listOf(100, 400, 900, 1400))
            film("motion_to_adhan", listOf(200, 500, 1000, 2000))
            rule.onNodeWithTag(WELCOME_LISTEN).performClick()
            film("motion_listen", listOf(300, 2000, 6000))
            rule.onAllNodes(hasText("Not now")).onFirst().performClick()
            film("motion_out", listOf(100, 250, 450, 700, 900))
        }
        rule.mainClock.autoAdvance = true

        WelcomeDay.clockForTests = null; voiceForTests = null
        assertTrue("The welcome:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** One part of the test: what fails in it is written down, and the parts after it are still drawn and checked. */
    private fun scenario(name: String, body: () -> Unit) {
        try { body() } catch (t: Throwable) {
            problems += "$name: ${t.message ?: t.toString()}"
            runCatching { rule.mainClock.autoAdvance = true }
        }
    }

    private fun t(en: String, ar: String) = if (arabic) ar else en
    private fun tag(f: Frame) = "${f.tag}_${if (arabic) "ar" else "en"}"
    private fun set(f: Frame, ar: Boolean) { frameW = f.w; frameH = f.h; fontScale = f.scale; arabic = ar }

    private fun settle(ms: Long = 1700) {
        for (i in 0 until 8) { pump(); rule.waitForIdle(); Thread.sleep(4) }
        rule.mainClock.advanceTimeBy(ms); rule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle()
    }

    private fun open() { fresh++; settle() }

    /** Taps the button that says [text] and lets a third of a second pass (not enough for the welcome to go on by itself). */
    private fun tap(text: String) {
        wait("\"$text\" is on the page") { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasText(text)).onFirst().performClick(); settle(300)
    }

    private fun click(en: String, ar: String) {
        val text = if (arabic) ar else en
        // (0.33: waited for, as [wait] does: on GitHub's machine the cover of a fresh welcome in Arabic at large text was
        // looked at a moment before its button had come, and the release's run failed on it; here it always had come.)
        wait("\"$text\" is on the page") { settle(100); rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasText(text)).onFirst().performClick(); settle()
    }

    /** From the cover to the Adhan's moment, the location allowed (the place found at once, or given up after three seconds). */
    private fun toAdhan() { click("Continue", "متابعة"); click("Use my location", "استخدام موقعي"); settle(2000) }

    private val volumeOff = "Alarm volume is at zero: the Adhan will be silent."

    /**
     * (0.33 review) The Sun stands where the hour is at the place shown: between the marks of the prayer whose time it
     * is and of the next, the one the header names (it stood low in the morning under "Asr · 3:09 PM").
     */
    private fun sunWhereTheHourIs(name: String) {
        val found = shownForTests?.found ?: return run { problems += "$name: no place" }
        val since = found.since?.prayer; val next = found.upcoming?.prayer
        val f = com.noor.app.ui.onboarding.dayForTests?.goal ?: return run { problems += "$name: no day" }
        val shown = com.noor.app.ui.onboarding.dayForTests!!.shown
        if (kotlin.math.abs(shown - f) > 1e-3) problems += "$name: the Sun is still on its way ($shown, to $f)"
        if (WelcomeDay.prayerAt(shown) != since) problems += "$name: the Sun is in ${WelcomeDay.prayerAt(shown)}'s time, the place in $since's"
        val ahead = WelcomeDay.events.minByOrNull { (_, m) -> ((m - shown) % 1.0 + 1.0) % 1.0 }?.first
        if (ahead != next) problems += "$name: the next mark ahead of the Sun is $ahead's, the header names $next"
    }

    /** (0.33 review) A thin space between the time and its AM/PM, on the side where reading ends ("م3:09" had none). */
    private fun thinSpace(name: String) {
        val d = rule.activity.resources.displayMetrics.density
        val time = rule.onAllNodesWithTag(com.noor.app.ui.onboarding.WELCOME_TIME, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return
        val marker = rule.onAllNodesWithTag(com.noor.app.ui.onboarding.WELCOME_MARKER, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return
        val gap = if (arabic) time.left - marker.right else marker.left - time.right
        if (gap < 2f * d || gap > 8f * d) problems += "$name: ${"%.1f".format(gap / d)} dp between the time and its AM/PM"
    }

    private fun has(text: String) = assertTrue("\"$text\" is on the page", rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty())

    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle() }

    private fun wait(what: String, ok: () -> Boolean) {
        for (i in 0 until 400) { if (ok()) return; pump(); Thread.sleep(25) }
        assertTrue(what, ok())
    }

    /** The main thread's own work, as a phone's main loop runs it: Android's messages, and the screen's coroutines come back from elsewhere (no time passes). */
    private fun pump() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); effects.scheduler.runCurrent() }

    /** The cover's day put at [fraction], as TalkBack's own action on the sky does it. */
    private fun moveDay(fraction: Float) {
        rule.onNodeWithTag(WELCOME_SKY).performSemanticsAction(SemanticsActions.SetProgress) { it(fraction) }
        rule.mainClock.advanceTimeBy(50); rule.waitForIdle()
    }

    private fun dayShown(): Double = rule.onNodeWithTag(WELCOME_SKY).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current.toDouble()

    private fun film(name: String, at: List<Int>) {
        var t = 0
        for (ms in at) { rule.mainClock.advanceTimeBy((ms - t).toLong()); t = ms; save(capture(), "${name}_${"%05d".format(ms)}") }
    }

    private fun capture(): Bitmap {
        val root = rule.activity.window.decorView
        val d = root.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((frameW * d).toInt().coerceAtMost(root.width), (frameH * d).toInt().coerceAtMost(root.height), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) = File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun same(a: Bitmap, b: Bitmap): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        val pa = IntArray(a.width * a.height).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val pb = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return pa.contentEquals(pb)
    }

    /** The least contrast of [text] (as it is laid over what is drawn) against the pixels of [under] in [area]. */
    private fun worst(under: Bitmap, area: Rect, text: Color): Double {
        var least = Double.MAX_VALUE
        val x0 = area.left.toInt().coerceIn(0, under.width - 1); val x1 = area.right.toInt().coerceIn(0, under.width)
        val y0 = area.top.toInt().coerceIn(0, under.height - 1); val y1 = area.bottom.toInt().coerceIn(0, under.height)
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                val px = Color(under.getPixel(x, y))
                val c = Sky.contrast(text.compositeOver(px), px)
                if (c < least) least = c
                x += 3
            }
            y += 2
        }
        return least
    }

    /** A string of the app in the language on show. */
    private fun string(id: Int): String {
        val base = rule.activity
        val config = Configuration(base.resources.configuration).apply { setLocale(if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH) }
        return base.createConfigurationContext(config).getString(id)
    }

    private class Word(val text: String, val bounds: Rect, val whole: Boolean)

    private fun texts(): List<Word> = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
        .map { n -> Word(n.config[SemanticsProperties.Text].joinToString(" ") { t -> t.text }, n.boundsInRoot, n.boundsInRoot.height >= n.size.height - 1f && n.boundsInRoot.width >= n.size.width - 1f) }
        .filter { it.bounds.width > 0f && it.bounds.height > 0f }

    /**
     * Every word on show against what is drawn under it (the same frame without its words), and its language. Returns the words.
     * [wholeOnly]: also that each is whole on the screen (not at the largest text, where the words may scroll).
     */
    private fun words(name: String, f: Frame, wholeOnly: Boolean, primary: String? = null, secondary: String? = null, ignore: Set<String> = emptySet()): List<Word> {
        val c = colors
        val all = texts().filter { it.text !in ignore }
        bare = true; rule.mainClock.advanceTimeBy(32); rule.waitForIdle()
        val under = capture()
        bare = false; rule.mainClock.advanceTimeBy(32); rule.waitForIdle()
        val titles = setOf("Prayer times from the sky above you", "Prayer times for where you are", "Hear the Adhan at each prayer", "The Adhan, on the minute",
            "أوقات الصلاة من السماء فوقك", "أوقات الصلاة حيث تكون", "استمع إلى الأذان عند كل صلاة", "الأذان في دقيقته")
        val hints = setOf(string(com.noor.app.R.string.sky_scrub_hint_short))
        val bodies = setOf(string(com.noor.app.R.string.perm_body), string(com.noor.app.R.string.onb_adhan_body), string(com.noor.app.R.string.welcome_exact_body))
        val d = rule.activity.resources.displayMetrics.density
        for (w in all) {
            val (colour, least) = when {
                w.text == primary -> c.onGold to 4.5
                w.text == secondary -> c.goldText to 4.5
                w.text == "منهاد" -> Sky.GoldOnSky to 3.0
                w.text in titles -> c.textPrimary to 4.5
                w.text in hints -> c.textMuted to 4.5
                w.text in bodies -> c.textSecondary to 4.5
                w.text == string(com.noor.app.R.string.adhan_warn_volume) -> c.textPrimary to 4.5
                w.text == string(com.noor.app.R.string.welcome_volume_up) -> c.goldText to 4.5
                // The rest is written in the sky: the mark's Latin name, the prayer of the moment and the place on their
                // glass, the place's next prayer (its large words need 3:1).
                else -> Sky.OnSky to (if (w.bounds.height > 30 * f.scale * d) 3.0 else 4.5)
            }
            worst(under, w.bounds, colour).let { if (it < least) problems += "$name: \"${w.text}\" is ${"%.2f".format(it)}:1 on what is under it (at least $least)" }
            if (wholeOnly && !w.whole) problems += "$name: \"${w.text}\" is not whole on the screen"
            if (arabic) { if (Regex("[A-Za-z]").containsMatchIn(w.text)) problems += "$name (Arabic): \"${w.text}\"" }
            else if (Regex("[\\u0600-\\u06FF]").containsMatchIn(w.text.replace("منهاد", ""))) problems += "$name (English): \"${w.text}\""
        }
        // No two texts on top of each other.
        for (i in all.indices) for (j in i + 1 until all.size) {
            val a = all[i].bounds; val b = all[j].bounds
            if (a.overlaps(b) && a.intersect(b).let { it.width > 2f && it.height > 2f }) problems += "$name: \"${all[i].text}\" and \"${all[j].text}\" overlap"
        }
        return all
    }

    /** Draws the moment that is on show, saves it, and checks it: its words against what is under them, its buttons whole, its language. */
    private fun page(name: String, f: Frame, primary: String?, secondary: String?, ignore: Set<String> = emptySet()) {
        val d = rule.activity.resources.displayMetrics.density
        save(capture(), name)
        // (Larger than 1.3 the words may scroll under their fading edge; they must still all be there to reach.)
        val all = words(name, f, wholeOnly = f.scale <= 1.3f, primary, secondary, ignore)
        // (26 December 2026) And nothing is left to scroll there: a last line under the fading edge had counted as whole.
        if (f.scale <= 1.3f) rule.onAllNodes(SemanticsMatcher("scrolls") { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }, useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val left = n.config[SemanticsProperties.VerticalScrollAxisRange].maxValue()
            if (left > 0f) problems += "$name: the words do not fit, ${(left / d).toInt()} dp of them are left to scroll"
        }
        val frame = Rect(0f, 0f, frameW * d, frameH * d)
        for (w in all) if (w.text == primary || w.text == secondary) {
            if (w.bounds.bottom > frame.bottom || w.bounds.left < 0f || w.bounds.right > frame.right || !w.whole) problems += "$name: the button \"${w.text}\" is cut off"
        }
        if (primary != null && all.none { it.text == primary }) problems += "$name: no main button \"$primary\""
        if (secondary != null && all.none { it.text == secondary }) problems += "$name: no second button \"$secondary\""
        val headings = rule.onAllNodes(SemanticsMatcher("heading") { it.config.getOrNull(SemanticsProperties.Heading) != null }, useUnmergedTree = true).fetchSemanticsNodes().size
        if (headings != 1) problems += "$name: $headings headings"
        // The buttons are where a thumb finds them: 48 dp and more.
        rule.onAllNodes(SemanticsMatcher("button") { it.config.getOrNull(SemanticsProperties.Role) == androidx.compose.ui.semantics.Role.Button }).fetchSemanticsNodes().forEach { n ->
            if (n.size.height < 48 * d - 1 || n.size.width < 48 * d - 1) problems += "$name: a button of ${n.size.width / d} x ${n.size.height / d} dp"
        }
    }
}
