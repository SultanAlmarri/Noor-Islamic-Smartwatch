package com.noor.app.adhan

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noor.alerts.AdhanService
import com.noor.alerts.CustomSounds
import com.noor.alerts.SoundKind
import com.noor.alerts.SoundLibrary
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.adhan.clockAt
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.systemAllowsAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * The Adhan screen (0.9.7): shown over the lock screen while the Adhan plays, or one of the user's alarms rings, as an
 * alarm clock shows its ringing screen. Being on screen also satisfies Android 17's rule that only apps the user can
 * see (or that are properly in the foreground) may play sound.
 *
 * 0.33: redesigned ([RingScreen]; docs/RING_033_NOTES.md). What the buttons do to the sound is what they did (Stop:
 * [AdhanService.stop]; Snooze: [AdhanService.snooze]; Hide: the screen goes and the sound plays on), and so are the
 * window's flags. New: when a sound has played to its end the screen says so calmly, with Done, for half a minute at
 * most and without holding the screen on (it used to vanish, in the middle of a glance, and after a three-second alert
 * sound almost as soon as it had come); and it leaves by dissolving, not at a stroke.
 *
 * 0.35: Stop is a button, tapped (the slide could not be done half asleep: docs/ALERTS.md); and a volume key, while it
 * rings, does what the largest button does, as Google's and Samsung's clocks do ([RingState.onVolumeKey]). Snoozed, the
 * screen says until when for a moment and goes ([SNOOZED_STAYS_MS]; the notification keeps "Stop alarm"). The sky is
 * the moment's, the Moon's and the afternoon's light included ([ringSkyAt]); the Adhan's light follows its voice
 * ([VoiceEnvelope]).
 */
class AdhanAlertActivity : AppCompatActivity() {
    private val ring = RingState()
    /** (0.37) Touches and keys while the du'a after the Adhan is on screen: each gives the reader another [DUA_READ_MS]. */
    private val touches = mutableIntStateOf(0)

    override fun onUserInteraction() { super.onUserInteraction(); touches.intValue++ }

    /**
     * (15 December 2026, the owner on the recordings: "the clouds, they were not loading in properly, looked so weird")
     * The screen is shown once its scene is whole, never before: until 0.37 it opened on the window's dark for a second
     * and a half, then on the screen's own sky without a cloud, then the scene came in over that and its clouds arrived
     * one set after another. Now (Android 11 and later: the window starts see-through, `Theme.Noor.Ring`) what was on the
     * screen (the lock screen, with the alert's notification) stays until the scene's first whole picture is drawn, out
     * of sight, and the screen appears with it, whole. The sound is never held back (the service plays it); after
     * [HOLD_MS] at most the screen is shown as it is, its own sky of the moment under the scene still coming.
     */
    private var revealed by mutableStateOf(Build.VERSION.SDK_INT < 30)
    /** (16 December 2026) The scene's picture for this moment ([RingPicture]), once looked for ([pictureRead]). */
    private var picture by mutableStateOf<RingPicture.Shown?>(null)
    private var pictureRead by mutableStateOf(false)
    private val holdStarted = android.os.SystemClock.uptimeMillis()

    private fun reveal() {
        if (revealed || isFinishing || isDestroyed) return
        revealed = true
        android.util.Log.i("NoorRing", "Screen shown after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms")
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply { alpha = 1f }
            // (Opaque again, so the lock screen behind it is covered as before: an opaque window over it occludes it. (26 December 2026)
            // Opened by a touch, only once its first frame is there: made opaque before it, the app in use went and the screen was black.)
            val opaque = Runnable { runCatching { setTranslucent(false) } }
            if (touched) window.decorView.run { viewTreeObserver.registerFrameCommitCallback { runOnUiThread(opaque) }; postDelayed(opaque, 1_000L) } else opaque.run()
        }
    }

    // (While the screen is not yet shown, a touch on it does nothing: its buttons are not in sight.)
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean = if (!revealed) true else super.dispatchTouchEvent(ev)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(inLockedLanguage(newBase))

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val want = com.noor.app.orientationFor(newConfig.smallestScreenWidthDp)
        if (requestedOrientation != want) requestedOrientation = want
    }

    /** (26 December 2026) Opened by a touch on the notice of what sounds ([com.noor.alerts.AlertNotifications.EXTRA_TOUCHED]), the phone perhaps in use. */
    private var touched = false

    /** (26 December 2026) The sound ended under the finger that touched its notice: what the notice opens once it is over. */
    private fun openTheApp() {
        val app = applicationContext as com.noor.app.NoorApplication
        startActivity((if (intent.getBooleanExtra(com.noor.alerts.AlertNotifications.EXTRA_ALARM, false)) app.launchIntent(this) else app.todayIntent(this))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // (26 December 2026) Touched, it is there at once, as over the lock screen, and never waits out of sight for its scene.
        touched = savedInstanceState == null && intent.getBooleanExtra(com.noor.alerts.AlertNotifications.EXTRA_TOUCHED, false)
        if (touched && AdhanService.nowPlaying.value == null) { openTheApp(); return }
        // (Polish hunt, 16 December 2026) Upright on a phone, as the rest of the app ([com.noor.app.orientationFor]: below
        // 600 dp, the screen's smaller side); free on a tablet or an opened foldable. The window handles turning and
        // changes of size itself (the manifest's configChanges), so asking for upright on a phone held sideways never
        // rebuilds it: it opens on its pre-drawn first frame without a flash. A foldable opened or closed while it rings
        // asks again in [onConfigurationChanged].
        requestedOrientation = com.noor.app.orientationFor(resources.configuration.smallestScreenWidthDp)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val atOnce = touched || runCatching { getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)
        // (15 December 2026) The real sky's renderer starts getting ready at once (its shaders, the scenery's pictures),
        // from the copy of the scenery the alarms keep: not only once the settings are read and the scene laid out.
        val app = applicationContext
        Thread({ runCatching { RingLook.read(app)?.let { (scenery, graphics) -> com.noor.app.sky.RealSky.prewarm(app, scenery, graphics) } } }, "NoorRingWarm").start()
        // (16 December 2026) The scene's picture drawn a few minutes ago for this moment (RingPicture), read at once: it is
        // the screen's first frame, whole, and the live scene takes over over it.
        val size = if (Build.VERSION.SDK_INT >= 30) windowManager.maximumWindowMetrics.bounds.let { it.width() to it.height() }
            else @Suppress("DEPRECATION") android.util.DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        val found = java.util.concurrent.atomic.AtomicReference<RingPicture.Shown?>(null)
        val opening = java.util.concurrent.atomic.AtomicReference<android.graphics.Bitmap?>(null)
        // (22 December 2026) Over the lock screen, the colour of the sky of the moment as a whole, from the Sun's height at
        // the place the alarms keep (a table: [RingOpening]), so that Fajr and Isha open on night: worked out beside the
        // picture's reading, not after it, so the window opens no later; used if it is there by then.
        val tint = java.util.concurrent.atomic.AtomicReference<Int?>(null)
        val tinted = java.util.concurrent.CountDownLatch(1)
        if (atOnce) Thread({
            val moment = RingDebug.skyAtMs.takeIf { it > 0 } ?: System.currentTimeMillis()
            tint.set(runCatching { com.noor.alerts.AlertScheduler.lockedConfig(app)?.let { c ->
                RingOpening.colour(RingOpening.elevation(moment, c.point.latitude, c.point.longitude)) } }.getOrNull())
            tinted.countDown()
            android.util.Log.i("NoorRing", "Colour of the moment ${if (tint.get() == null) "unknown" else "known"} after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms")
        }, "NoorRingTint").start()
        val looked = java.util.concurrent.CountDownLatch(1)
        val rtl = resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val tail = RingPicture.key("", this).substringAfter('|')
        Thread({
            val moment = RingDebug.skyAtMs.takeIf { it > 0 } ?: System.currentTimeMillis()
            val p = runCatching { RingPicture.near(app, moment, size.first, size.second) }.getOrNull()
            android.util.Log.i("NoorRing", "Picture of the scene: ${p?.meta?.let { "for ${Instant.ofEpochMilli(it.atMs)}, made ${(System.currentTimeMillis() - it.madeAtMs) / 1000} s ago" } ?: "none"}" +
                " (read after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms)")
            // (21 December 2026) What the window opens on: this picture if it is this window's (its language and side), else,
            // over the lock screen, the sky of this moment at the place the alarms keep ([openingSky]), which nothing waits for.
            val own = p?.takeIf { it.meta.frame.rtl == rtl && it.meta.key.substringAfter('|') == tail }
            opening.set(own?.bitmap?.asAndroidBitmap())
            found.set(p); looked.countDown()
            runOnUiThread { if (!pictureRead) { picture = p; pictureRead = true } }
            if (own == null && atOnce && Build.VERSION.SDK_INT >= 30) {
                val sky = openingSky(app, moment, size.first, size.second)
                android.util.Log.i("NoorRing", "Sky of the moment to open on: ${if (sky == null) "none" else "drawn"} (after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms)")
                if (sky != null) { opening.compareAndSet(null, sky); runOnUiThread { skyCame(sky) } }
            }
        }, "NoorRingPicture").start()
        // (0.33) The sky reaches under the status bar and the navigation bar on every Android (15 does it by itself), as
        // the app's own pages do; the bars' signs are the light ones, for the page is dark at every hour.
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val settings = ringPrefs(this)
        // (Debug builds only: pictures of the bare scene, with no status bar or navigation bar over it.)
        if (RingDebug.bare) androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        // (16 December 2026) The picture is read in a tenth of a second or so, while the rest of the screen gets ready: it
        // is waited for here, a little at most, so that it is in the window's very first frame (read later, it came in one
        // pass of the main thread after the first frame, up to a second later on a busy phone).
        if (runCatching { looked.await(PICTURE_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault(false)) { picture = found.get(); pictureRead = true }
        // (21 December 2026, the owner: the scenery is not there at the very start of the Adhan) Over the lock screen the
        // window held out of sight (alpha 0, below) was not what was seen: the lock screen goes as soon as the window has
        // drawn, even an unseen one (Android "occludes" it), and the phone's wallpaper stood there for 1.5 to 3 s until the
        // scene was whole (the release videos of 21 December). Now, with something to open on, the window is the scene from
        // its very first frame: its background is the scene's picture (or the sky of the moment), opaque at once, and that
        // first frame is drawn before the screen is composed (a light frame, ready a few tenths of a second after the sound
        // where the whole screen's first composition took 0.6 to 1.5 s); the screen comes in over it, on the same picture.
        // Over the lock screen without them, it opens all the same, on the dusk, and the sky of the moment comes in over
        // that in a quarter of a second as soon as it is worked out ([skyCame]): never the wallpaper.
        val opened = if (Build.VERSION.SDK_INT >= 30) opening.get() else null
        if (opened != null) {
            window.setBackgroundDrawable(android.graphics.drawable.BitmapDrawable(resources, opened))
            openingUp = true
            android.util.Log.i("NoorRing", "Opens on ${if (opened === found.get()?.bitmap?.asAndroidBitmap()) "the scene's picture" else "the sky of the moment"} (${android.os.SystemClock.uptimeMillis() - holdStarted} ms)")
            reveal()
        } else if (atOnce && Build.VERSION.SDK_INT >= 30) {
            // (The colour of the moment, waited for a little at most, else the dusk.)
            runCatching { tinted.await(TINT_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }
            tint.get()?.let { openingColour = it }
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(openingColour))
            openingUp = true; awaitingSky = true
            android.util.Log.i("NoorRing", "Opens on ${if (tint.get() != null) "the colour of the moment #" + Integer.toHexString(openingColour and 0xFFFFFF) else "the dusk"}, the sky of the moment to come (${android.os.SystemClock.uptimeMillis() - holdStarted} ms)")
            reveal()
        } else if (!revealed) {
            window.attributes = window.attributes.apply { alpha = 0f }
            window.decorView.postDelayed({ reveal() }, HOLD_MS)
        }
        // (25 December 2026) Stop from the window's first frame on: the screen's own comes with the screen, which may take seconds.
        if (openingUp && Build.VERSION.SDK_INT >= 30 && AdhanService.nowPlaying.value != null && !RingDebug.bare)
            earlyStop = EarlyStop(this, ::stopSound).also { (window.decorView as android.view.ViewGroup).addView(it, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT) }
        if (openingUp) window.decorView.post { compose(settings) } else compose(settings)
    }

    /** (25 December 2026) The window's first Stop ([EarlyStop]), until the screen's own has come in under it. */
    private var earlyStop: EarlyStop? = null
    private fun dropEarlyStop() { if (Build.VERSION.SDK_INT >= 30) earlyStop?.giveWay(); earlyStop = null }

    /** (21 December 2026) Whether the window opened on its own background ([onCreate]), and is waiting for the sky of the moment. */
    private var openingUp = false
    private var awaitingSky = false
    /** (22 December 2026) The colour the window opened on, without a picture over the lock screen ([RingOpening]). */
    private var openingColour = 0xFF26355C.toInt()

    /** The sky of the moment, come after the window opened on the dusk: in over it, unless the scene is up already. */
    private fun skyCame(sky: android.graphics.Bitmap) {
        if (!awaitingSky || isFinishing || isDestroyed) return
        awaitingSky = false
        val fade = android.graphics.drawable.TransitionDrawable(arrayOf(android.graphics.drawable.ColorDrawable(openingColour),
            android.graphics.drawable.BitmapDrawable(resources, sky)))
        window.setBackgroundDrawable(fade)
        fade.startTransition(250)
        android.util.Log.i("NoorRing", "Sky of the moment in over the dusk (${android.os.SystemClock.uptimeMillis() - holdStarted} ms)")
    }

    /** The window's opening picture let go once the scene is up over it (it would be drawn under it at every frame). */
    private fun dropOpening() {
        awaitingSky = false
        if (openingUp) { openingUp = false; window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK)) }
    }

    private fun compose(settings: Flow<RingPrefs>) {
        if (isFinishing || isDestroyed) return
        setContent {
            val now by AdhanService.nowPlaying.collectAsState()
            val context = LocalContext.current
            val s by settings.collectAsState(initial = null)
            // (The settings are read in a few milliseconds. Until then the window's own dark stays, rather than a sky of
            // the wrong hour and a page without its clock that then change at a stroke; if they were ever slow, after a
            // moment the screen shows what it can.)
            var waited by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(400); waited = true }
            val arabic = isArabicUi()
            val uiw = com.noor.app.ui.components.uiWords()
            val motion = systemAllowsAmbientMotion()
            // (0.25) The time of day, as the phone's own clock tells it, in the digits and the 12 or 24 hours chosen in
            // Minhad: looked at again each second, so it turns with the minute. (0.33: only what shows the time is
            // composed again, and only when its minute turns.)
            var at by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) { while (true) { delay(1000 - System.currentTimeMillis() % 1000); at = System.currentTimeMillis() } }
            val formatter = remember(s, arabic, uiw) { s?.let { Formatter(arabic, it.numerals, it.timeFormat, uiw) } }
            val zone = remember(s) { s?.place?.second ?: ZoneId.systemDefault() }
            // (0.38, the owner: "Why are you displaying the phone time? ... Just display the prayer time.") A prayer's screen
            // gives the prayer's own time, never the clock's; an alarm's, the time now, which is what an alarm is for.
            val clock by remember(formatter, zone) { derivedStateOf { formatter?.let { f -> Instant.ofEpochMilli(ringTimeMs(ring.playing, at)).atZone(zone).let { f.time(it.hour * 60 + it.minute) } } } }
            val remaining by remember(formatter) { derivedStateOf { ring.remainingSeconds.takeIf { it >= 0 }?.let { (formatter ?: Formatter(arabic, Numerals.WESTERN, TimeFormat.H12, uiw)).countdown(Duration.ofSeconds(it.toLong())) } } }

            // What is sounding, or was: kept when the sound ends, for the screen's last state.
            val playing = ring.playing
            val sound by produceState<RingSound?>(null, playing?.asset, playing?.file, arabic) {
                val p = playing
                value = if (p == null) null else withContext(Dispatchers.Default) { ringSound(context, p.asset, p.file, arabic) }
            }
            LaunchedEffect(now, sound) { if (!ring.onNow(now, System.currentTimeMillis(), ((sound?.seconds ?: 0.0) * 1000).toLong())) finish() }
            // Where the sound is, four times a second while the screen is in sight (a read of the player's position: no drawing).
            val owner = LocalLifecycleOwner.current
            LaunchedEffect(owner) {
                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) { ring.sample(AdhanService.progress, System.currentTimeMillis()); delay(250) }
                }
            }

            // The sky of this moment at the user's place, worked out off the main thread (the Sun, the afternoon, the
            // Moon: [ringSkyAt]) and again each minute; until it is known (a frame or two, while the screen is still
            // coming out of the dark) the screen waits, as it does for the settings, and after a moment shows the blue hour.
            val place = s?.place
            val minute by produceState(System.currentTimeMillis() / 60_000) {
                while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); value = System.currentTimeMillis() / 60_000 }
            }
            val moment by produceState<RingSky?>(null, place, minute) {
                val p = place
                value = if (p == null) null else withContext(Dispatchers.Default) { runCatching { ringSkyAt(RingDebug.skyAtMs.takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: Instant.now(), p.first, p.second) }.getOrNull() }
            }
            val sky = moment ?: RingSky.Unknown
            // (0.35) The Adhan's voice as light: its envelope, for one of the library's Adhans; an alarm breathes in its beat.
            val envelope by produceState<VoiceEnvelope?>(null, playing?.asset, playing?.alarmId) {
                val p = playing
                value = if (p == null || p.alarmId != 0 || p.loop) null else withContext(Dispatchers.IO) { VoiceEnvelope.load(context, p.asset) }
            }
            // (0.37) The Adhan's words as the muezzin says them: only for one of Minhad's own Adhans whose phrases were
            // found in the recording itself (AdhanPhrases); never for a sound of the user's, nor for an alarm or a sound effect.
            val phrases by produceState<AdhanPhrases?>(null, playing?.asset, playing?.alarmId) {
                val p = playing
                value = if (p == null || p.alarmId != 0 || p.loop) null else withContext(Dispatchers.IO) { AdhanPhrases.load(context, p.asset) }
            }
            // (0.37) The day's real weather, where the home screen follows it and its forecast is kept on the phone: the
            // scene's clouds are the day's own (com.noor.app.sky.Observed), as on the home screen. Read only, never fetched here.
            val scene = s?.scene
            // (15 December 2026) The scene is built once the day's weather has been read (a few milliseconds): built before
            // it, its clouds were the day's drawn weather and changed to the real weather's in front of the user.
            var weatherRead by remember { mutableStateOf(false) }
            LaunchedEffect(scene == null, s?.realWeather) {   // (once: a scene laid out again must not read it again and change its clouds)
                if (s == null || scene == null) return@LaunchedEffect   // (no scene: none is drawn, nothing to wait for)
                if (scene != null && s?.realWeather == true) runCatching { kotlinx.coroutines.withTimeoutOrNull(WEATHER_WAIT_MS) { ringWeather(this@AdhanAlertActivity, scene) } }
                android.util.Log.i("NoorRing", "Weather read after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms (real weather ${s?.realWeather})"); weatherRead = true
            }
            val ui = remember(playing, arabic, uiw, zone, sky, sound, ring.soundIsTheChosen) {
                playing?.let { ringUi(it, arabic, zone, sky, sound?.name?.takeIf { ring.soundIsTheChosen }, adhan = sound?.adhan == true && ring.soundIsTheChosen, words = uiw) }
            }
            // The phases' own ends: an ended sound stays half a minute at most, no longer holding the screen on; a snoozed
            // alarm says until when for a moment and goes (0.35 review: a "Stop alarm" left where Stop was, for half a
            // minute, was there for a second drowsy tap to cancel the snooze, with no way back; the notification has it).
            // (0.37) An Adhan that ended with its du'a on screen holds the screen on a minute more for it to be read, each
            // touch another minute, then lets the screen time out as before.
            val reading = ring.phase == RingPhase.ENDED && ui?.dua == true
            // (The window's first Stop goes with the sound, should that end before the screen's own is in.)
            val underStop = remember { earlyStop != null }
            LaunchedEffect(ring.phase) { if (ring.phase != RingPhase.RINGING) dropEarlyStop() }
            LaunchedEffect(ring.phase, reading, if (reading) touches.intValue else 0) {
                when (ring.phase) {
                    RingPhase.RINGING -> window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    RingPhase.SNOOZED -> { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(SNOOZED_STAYS_MS); ring.leave() }
                    RingPhase.ENDED -> {
                        if (reading) { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(DUA_READ_MS) }
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(ENDED_STAYS_MS); ring.leave()
                    }
                    // (Stopped elsewhere: the notification's Stop, a call. The screen's own buttons close it at once, below.)
                    RingPhase.LEAVING -> close()
                }
            }
            val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
            // (16 December 2026, the owner: "How are you showing the dua after the adhan even if the adhan did not finish
            // yet? When the adhan is finished is when you show this dua.") The du'a comes only once the sound has
            // stopped, played to its end or to its "Stop after" (RingPhase.ENDED: never while it still sounds), and,
            // with the Adhan's words, once the reply then on the screen has had its time ([AdhanSay.Plan.duaFrom]):
            // until then the words stay. Stopped (Stop, a volume key, the notification, a call), the screen goes, as ever.
            val plan = remember(phrases, lang) { phrases?.let { AdhanSay.plan(it, lang) } }
            // (Worked out as the screen is composed, so the first frame of the end already knows: then looked at again
            // ten times a second while it holds.)
            var holdTick by remember { mutableLongStateOf(0L) }
            val wordsHold = holdTick.let { _ ->
                val p = plan
                val end = ring.soundEnd()
                p != null && ring.phase == RingPhase.ENDED && end != Long.MAX_VALUE &&
                    ring.soundClockAt(System.currentTimeMillis()).let { t -> t >= 0 && t < p.duaFrom(end) }
            }
            LaunchedEffect(wordsHold) { while (wordsHold) { delay(100); holdTick = System.currentTimeMillis() } }
            val until = ring.snoozedUntilMs.takeIf { it > 0 }?.let { ms ->
                (formatter ?: Formatter(arabic, Numerals.WESTERN, TimeFormat.H12, uiw)).clockAt(Instant.ofEpochMilli(ms), zone)
            }
            NoorTheme(ThemeMode.DARK) {
                CompositionLocalProvider(LocalAmbientMotion provides motion) {
                    // (16 December 2026, the owner: "at the very first of the Adhan the scenery is not even visible") The scene's
                    // picture ([RingPicture]) is the window's first frame as soon as it is read: nothing waits for the settings,
                    // what sounds, the weather or the sky of the moment (on a busy phone, seconds, with the Adhan already heard
                    // over the lock screen). The words and the buttons come in over it once known; the screen's own scene
                    // starts on the same picture (RingScenery), so nothing changes where it takes over.
                    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val first = picture?.takeIf { it.meta.frame.rtl == rtl && it.meta.key.substringAfter('|') == RingPicture.key("", this@AdhanAlertActivity).substringAfter('|') }
                    var late by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { delay(HOLD_MS); late = true }
                    // (With the picture up there is no hurry to lay out a screen without its scene: that waits for the settings.)
                    val composed = ui != null && ((s != null && (moment != null || place == null)) || (waited && first == null) || late)
                    if (picture != null && first == null) LaunchedEffect(Unit) { android.util.Log.i("NoorRing", "Picture not for this window (${picture?.meta?.key}, ${picture?.meta?.frame?.rtl} / $rtl)") }
                    if (first != null && !(composed && scene != null)) {
                        // (Shown once it has been drawn into the window: on the next turn of the main thread after that draw.)
                        val drawn = remember { booleanArrayOf(false) }
                        LaunchedEffect(first) { android.util.Log.i("NoorRing", "Picture laid out after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms") }
                        androidx.compose.foundation.Image(first.bitmap, null, androidx.compose.ui.Modifier.fillMaxSize().drawWithContent {
                            drawContent()
                            if (!drawn[0]) {
                                drawn[0] = true
                                window.decorView.post {
                                    if (!revealed) android.util.Log.i("NoorRing", "Screen shown on the scene's picture at once (${first.meta.key})")
                                    reveal()
                                }
                            }
                        }, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                    }
                    // (16 December 2026) What the screen waited for, in the log: on a busy phone it was shown seconds after its
                    // scene's picture was read.
                    LaunchedEffect(s != null) { if (s != null) android.util.Log.i("NoorRing", "Settings read after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms") }
                    LaunchedEffect(ui != null) { if (ui != null) android.util.Log.i("NoorRing", "What sounds known after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms") }
                    LaunchedEffect(moment != null) { if (moment != null) android.util.Log.i("NoorRing", "Sky of the moment after ${android.os.SystemClock.uptimeMillis() - holdStarted} ms") }
                    // (15 December 2026) Without a scene of the user's (no place known), the screen is whole at its first frame.
                    if (composed && scene == null) LaunchedEffect(Unit) { withFrameNanos { }; withFrameNanos { }; reveal() }
                    // (25 December 2026) The screen comes in steps, two frames apart, so that the main thread is never held long
                    // in one piece (a touch on Stop waits for it, and Android ends an app that keeps a touch waiting 5 s, the
                    // Adhan with it): the buttons and the prayer's words (0), the scene over its own picture (1), the
                    // Adhan's words (2). None is seen to come late: the entrance brings them all in from nothing.
                    var step by remember { mutableIntStateOf(0) }
                    if (composed) LaunchedEffect(Unit) { repeat(2) { withFrameNanos { }; withFrameNanos { }; step++ } }
                    if (composed) RingScreen(
                        ui!!, ring.phase, clock = { clock },
                        onStop = ::stopSound,
                        onSnooze = ::snoozeAlarm,
                        onHide = { ring.leave(); close() }, onDone = { ring.leave(); close() },
                        progress = { ring.progress.floatValue }, remaining = { remaining }, level = { ring.level.floatValue },
                        snoozedAt = until, stopThere = underStop, onStopIn = ::dropEarlyStop,
                        numerals = s?.numerals ?: Numerals.WESTERN, wordsHold = wordsHold,
                        // (0.37) The user's own scene of the moment behind it all, and the Adhan's words over it.
                        // (15 December 2026) The window is shown once the scene is whole ([reveal]).
                        // (16 December 2026) Over the scene's picture when there is one ([RingPicture]).
                        scenery = scene?.let { pl -> { horizon, foot, shown -> if (step < 1) {
                            if (first != null) androidx.compose.foundation.Image(first.bitmap, null, androidx.compose.ui.Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                        } else if (pictureRead && (weatherRead || picture != null)) RingScenery(pl, horizon, wordsFoot = foot, onShown = { reveal(); dropOpening(); shown() }, hidden = { !revealed },
                            picture = picture, liveReady = weatherRead, frameKey = RingPicture.key(RingPicture.kind(ui?.prayer, ui?.alarm != false), this@AdhanAlertActivity),
                            shape = playing?.let { p -> RingPicture.Shape(p.asset, p.file, ui?.sound != null, phrases != null) }) } },
                        live = phrases?.takeIf { step >= 2 }?.let { w -> { LiveAdhanWords(w, { ring.soundClockAt(System.currentTimeMillis()) }, lang, soundEnd = ring::soundEnd) } },
                        voice = voice@{
                            val e = envelope ?: return@voice -1f
                            val at = ring.positionAt(System.currentTimeMillis())
                            if (at < 0) -1f else e.at(at)
                        },
                    )
                }
            }
        }
    }

    /**
     * Stop (the button, a volume key): the sound stops and the screen is gone at once, in the same moment (0.35, the
     * owner: "if I turn off my alarm, I should be able to use my phone's screen immediately"). Nothing waits for an
     * animation: the window's own 200 ms exit ([close]) is all there is.
     */
    private fun stopSound() { AdhanService.stop(this); ring.leave(); close() }

    // (0.33 review: "Snoozed until" only once the service has done it: it ignores a Snooze that comes as the Adhan takes
    // the alarm's place, and the screen then turns to the Adhan.)
    private fun snoozeAlarm() { AdhanService.snooze(this); ring.snoozed(System.currentTimeMillis()) }

    /**
     * (0.35) A volume key while it rings: the Adhan stops, an alarm with Snooze snoozes, one without stops; the key is
     * taken, so the volume does not change. Not ringing (snoozed, ended, leaving), the keys set the volume as ever. (The
     * power key is the system's: an app cannot have it.)
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (ring.onVolumeKey(event.action == KeyEvent.ACTION_DOWN, event.repeatCount)) {
                VolumeKey.STOP -> { stopSound(); return true }
                VolumeKey.SNOOZE -> { snoozeAlarm(); return true }
                VolumeKey.TAKEN -> return true
                VolumeKey.PASS -> {}
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Out of sight after the sound has ended (the screen timed out, or the user went elsewhere): nothing is left to show. */
    override fun onStop() {
        super.onStop()
        if (ring.phase != RingPhase.RINGING && !isFinishing) finish()
    }

    private fun close() {
        if (isFinishing) return
        // (0.35) At once; the window lets go of its light as it fades, in 200 ms, while what is behind it (the lock
        // screen or the app) is already the user's. With "Remove animations" Android skips even that.
        if (Build.VERSION.SDK_INT >= 34) { overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, R.anim.ring_leave); finish() }
        else { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, R.anim.ring_leave) }
    }

    internal companion object {
        const val ENDED_STAYS_MS = 30_000L
        /** (0.37) How long an ended Adhan holds the screen on for its du'a to be read (each touch: again). */
        const val DUA_READ_MS = 60_000L
        /** (0.35 review) How long "Snoozed until …" is said before the screen goes. */
        const val SNOOZED_STAYS_MS = 2_500L
        /** (15 December 2026) The longest the screen waits, out of sight, for its scene to be whole. */
        const val HOLD_MS = 5_000L
        /** (16 December 2026) How long the screen's first frame waits for the scene's picture to be read, at most. */
        const val PICTURE_WAIT_MS = 400L
        /** (22 December 2026) How long, at most, the window waits for the colour of the moment ([RingOpening]) to open on. */
        const val TINT_WAIT_MS = 150L
        /** (15 December 2026) The longest the scene waits for the day's weather to be read. */
        const val WEATHER_WAIT_MS = 600L
    }
}

/**
 * (0.36) What the ringing screen takes from the settings: the digits, the 12 or 24 hours, and the place (its point and
 * time zone, for the sky of the moment and the clock). Null [place]: none known (the blue hour, the phone's own zone).
 */
internal data class RingPrefs(val numerals: Numerals, val timeFormat: TimeFormat, val place: Pair<com.noor.prayer.GeoPoint, ZoneId>?,
    /** (0.37) The user's scene at that place (scenery, graphics, the Moon's day), as the home screen draws it; null: no place. */
    val scene: RingPlace? = null,
    /** (0.37) Whether the home screen follows the real weather. */
    val realWeather: Boolean = false,
) {
    companion object {
        fun of(s: com.noor.app.data.AppSettings): RingPrefs {
            val place = runCatching { PrayerProvider.place(s) }.getOrNull()
            return RingPrefs(s.numerals, s.timeFormat, place?.let { it.point to it.zone },
                place?.let { RingPlace(it.point, it.zone, s.scenery, s.skyGraphics, s.hijriAdjust, landSeed(it.nameEn, it.point), s.seasons, s.trueStars) },
                s.realWeather)
        }

        /** The copy the alarms keep for Direct Boot ([com.noor.prayer.WatchConfig], device-protected storage). */
        fun of(c: com.noor.prayer.WatchConfig?, look: Pair<com.noor.app.data.Scenery, com.noor.app.data.SkyGraphics>? = null): RingPrefs {
            val place = c?.let { cfg -> runCatching { cfg.point to cfg.zone }.getOrNull() }
            return RingPrefs(if (c?.arabicDigits == true) Numerals.ARABIC_INDIC else Numerals.WESTERN,
                if (c?.use24h == true) TimeFormat.H24 else TimeFormat.H12, place,
                place?.let { (pt, z) -> RingPlace(pt, z, look?.first ?: com.noor.app.data.Scenery.DEFAULT, look?.second ?: com.noor.app.data.SkyGraphics.AUTO,
                    c.hijriAdjust, landSeed(c.placeEn, pt)) })
        }

        /** The home screen's seed for a place (TodayScreen): the same place has the same day's weather on both. */
        fun landSeed(nameEn: String, point: com.noor.prayer.GeoPoint): Long = nameEn.hashCode().toLong() * 7919L + (point.latitude * 100).toLong()
    }
}

/**
 * (0.37) The user's scenery and graphics, kept where the ringing screen can read them before the first unlock after a
 * restart (device-protected storage, as the alarms' own copy: [ringPrefs]). Written each time the screen reads them unlocked.
 */
internal object RingLook {
    private const val FILE = "ring_look"
    private fun prefs(context: Context) = context.createDeviceProtectedStorageContext().getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun save(context: Context, s: com.noor.app.data.AppSettings) {
        runCatching { prefs(context).edit().putString("scenery", s.scenery.name).putString("graphics", s.skyGraphics.name).apply() }
    }
    fun read(context: Context): Pair<com.noor.app.data.Scenery, com.noor.app.data.SkyGraphics>? = runCatching {
        val p = prefs(context)
        val sc = p.getString("scenery", null)?.let { n -> com.noor.app.data.Scenery.entries.firstOrNull { it.name == n } } ?: return@runCatching null
        val g = p.getString("graphics", null)?.let { n -> com.noor.app.data.SkyGraphics.entries.firstOrNull { it.name == n } } ?: com.noor.app.data.SkyGraphics.AUTO
        sc to g
    }.getOrNull()
}

/**
 * (0.37) The day's real weather for the ringing screen's scene, from the forecast the phone keeps (never fetched here),
 * when nothing has set it yet in this process: com.noor.app.sky.Observed, as the home screen sets it.
 */
internal suspend fun ringWeather(context: Context, scene: RingPlace) {
    if (com.noor.app.sky.Observed.today.value != null) return
    if (!androidx.core.os.UserManagerCompat.isUserUnlocked(context)) return
    val repo = (context.applicationContext as NoorApplication).container.weather
    withContext(Dispatchers.IO) { repo.load() }
    val now = Instant.now()
    val fc = repo.forecast.value?.takeIf { it.isFor(scene.point, scene.zone) && it.covers(now) } ?: return
    val day = now.atZone(scene.zone).toLocalDate()
    val start = day.atStartOfDay(scene.zone).toInstant(); val end = day.plusDays(1).atStartOfDay(scene.zone).toInstant()
    val o = withContext(Dispatchers.Default) { com.noor.app.sky.Observed.of(fc, start, end) } ?: return
    if (com.noor.app.sky.Observed.today.value == null) com.noor.app.sky.Observed.today.value = o
}

/**
 * (0.36) Where the ringing screen reads [RingPrefs] from. Once the phone has been unlocked, the app's settings, as
 * always. Before the first unlock after a restart (Direct Boot: Samsung phones restart themselves at night, and Fajr
 * may come before anyone unlocks), the app's settings are in storage Android keeps locked until then and its parts
 * cannot start ([NoorApplication.container] refuses), so the screen reads the copy the alarms keep in device-protected
 * storage ([com.noor.alerts.AlertScheduler.lockedConfig]), the same copy the Adhan itself was called from. Nothing else the
 * screen touches is kept in locked storage: what sounds comes from the service, the sound's name and length from the
 * bundled library (assets), the Adhan's light from assets, the sky from the engine. (A recording of the user's own is
 * never played before the unlock: the default Adhan plays, AlertDispatcher.) Until 0.35 the screen was not allowed to
 * open before the first unlock at all (it was not `directBootAware`): only the notification with Stop showed.
 */
internal fun ringPrefs(activity: android.app.Activity): Flow<RingPrefs> =
    if (androidx.core.os.UserManagerCompat.isUserUnlocked(activity)) (activity.application as NoorApplication).container.settings.settings.map { RingLook.save(activity.applicationContext, it); RingPrefs.of(it) }
    else flow { emit(RingPrefs.of(com.noor.alerts.AlertScheduler.lockedConfig(activity.applicationContext), RingLook.read(activity.applicationContext))) }.flowOn(Dispatchers.IO)

/**
 * (Bug hunt, 11 December 2026) The ringing screen's language before the first unlock after a restart. Android keeps the
 * language chosen for Minhad (Android 13+'s "App languages", which Minhad's own Language setting writes) in storage it
 * locks until then, so it cannot apply it: with Minhad in Arabic on a phone in English, Fajr after a nightly restart rang
 * with "Fajr", "Stop" and "Hide and keep playing" in English beside Arabic-Indic digits, while its notification (from
 * the alarms' copy) was in Arabic; after the unlock the same screen is Arabic, right to left. Before the unlock the
 * language is taken from that copy ([com.noor.alerts.AlertScheduler.lockedConfig], device-protected storage), as the
 * screen's digits and clock already are ([ringPrefs]). Once unlocked, Android's own is used, as always.
 */
internal fun inLockedLanguage(base: Context): Context {
    if (runCatching { androidx.core.os.UserManagerCompat.isUserUnlocked(base) }.getOrDefault(true)) return base
    val tag = runCatching { com.noor.alerts.AlertScheduler.lockedConfig(base.applicationContext ?: base)?.language }.getOrNull()
        ?.takeIf { it.isNotEmpty() } ?: return base
    val locale = java.util.Locale.forLanguageTag(tag)
    val now = base.resources.configuration
    if (now.locales[0].language == locale.language) return base
    return base.createConfigurationContext(android.content.res.Configuration(now).apply { setLocale(locale); setLayoutDirection(locale) })
}

/**
 * (21 December 2026) The sky of [momentMs] at the place the alarms keep (their copy, read at once, also before the first
 * unlock), as the screen lays it under its scene ([RingBase]: the scene's own sky of the moment, its far land and its
 * land's colours), drawn into a picture a quarter of the window's size (a smooth gradient the window spreads over the
 * screen): what the window opens on over the lock screen when the scene's own picture ([RingPicture]) is not there.
 * Null: no place kept, or it could not be worked out.
 */
internal fun openingSky(context: Context, momentMs: Long, w: Int, h: Int): android.graphics.Bitmap? = runCatching<android.graphics.Bitmap?> {
    if (w <= 0 || h <= 0) return null
    val c = com.noor.alerts.AlertScheduler.lockedConfig(context) ?: return null
    // (Only the Sun's height: the Moon and the afternoon that the screen's own sky of the moment works out ([ringSkyAt])
    // are not shown here. About half a second on the emulator all the same: nothing waits for it.)
    val base = RingBase.of(com.noor.prayer.astro.SunPath.elevation(Instant.ofEpochMilli(momentMs), c.point))
    val q = 4; val qw = (w + q - 1) / q; val qh = (h + q - 1) / q
    val horizon = qh * (RingPicture.horizonAt(context, w, h) ?: RING_HORIZON)
    val bmp = android.graphics.Bitmap.createBitmap(qw, qh, android.graphics.Bitmap.Config.ARGB_8888)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(bmp.asImageBitmap()), androidx.compose.ui.geometry.Size(qw.toFloat(), qh.toFloat())) { drawRingBase(base, horizon) }
    bmp
}.onFailure { android.util.Log.w("NoorRing", "No sky of the moment to open on", it) }.getOrNull()

/**
 * What the ringing screen knows of the sound as it goes (0.33): kept apart from the screen so its decisions can be
 * tested without a phone. All of it is read from [AdhanService] (what plays, where the player is); nothing is told to it
 * but through the service's own Stop and Snooze.
 */
internal class RingState {
    /** What is sounding, or what sounded last. */
    var playing by mutableStateOf<AdhanService.Playing?>(null)
        private set
    var phase by mutableStateOf(RingPhase.RINGING)
        private set
    /** How far the sound has come, 0..1; below 0 when it cannot be said. */
    val progress = mutableFloatStateOf(-1f)
    /** The whole seconds it has left; below 0 when that cannot be said. */
    var remainingSeconds by mutableIntStateOf(-1)
        private set
    /** "Start softly": the sound's loudness against what it rises to, 0..1. */
    val level = mutableFloatStateOf(1f)
    /** Until when the alarm is snoozed (0: it is not). */
    var snoozedUntilMs by mutableLongStateOf(0L)
        private set
    /** False once the player is heard to play something of another length than what was chosen (the default sound, played because the chosen one could not be): its name is then not shown. */
    var soundIsTheChosen by mutableStateOf(true)
        private set

    private var seenAtMs = 0L
    /** (0.35) The player's last known place in the sound and when it was read: where it is now is worked out from them. */
    private var anchorPositionMs = -1L
    private var anchorAtMs = 0L
    private var heardAtMs = 0L
    private var lastPositionMs = 0
    private var lastDurationMs = 0
    private var knownMs = 0L

    /**
     * What the service says is sounding ([now]; null: nothing any more), with the length the library gives for it
     * ([knownDurationMs], 0 if unknown). False: there is nothing to show at all, and the screen closes at once.
     */
    fun onNow(now: AdhanService.Playing?, nowMs: Long, knownDurationMs: Long): Boolean {
        knownMs = knownDurationMs
        if (now != null) {
            // A new sound (or one that comes after the last has ended or been snoozed: the service said "nothing" between
            // them) rings afresh. The same sound told again (0.33 review: the effect that tells it runs again when the
            // sound's name has been read) changes nothing: a screen that is leaving after Stop or Hide keeps leaving.
            if (playing != now || phase == RingPhase.ENDED || phase == RingPhase.SNOOZED) {
                seenAtMs = nowMs; heardAtMs = 0L; lastPositionMs = 0; lastDurationMs = 0; anchorPositionMs = -1L; endedAtPositionMs = -1L
                progress.floatValue = -1f; remainingSeconds = -1; soundIsTheChosen = true; snoozedUntilMs = 0L; snoozeAskedMs = 0L
                level.floatValue = if (now.gradualSeconds > 0) RISE_FROM else 1f
                phase = RingPhase.RINGING
            }
            playing = now
            return true
        }
        val was = playing ?: return false
        // The sound is over. Played to its end, it stays in sight; stopped (from the notification, by a call, an alarm
        // nobody stopped in its ten minutes), the screen goes, as it always did. Snoozed a moment ago: the service has
        // done it, and the screen says until when.
        if (phase == RingPhase.RINGING) {
            if (snoozeAskedMs > 0 && nowMs - snoozeAskedMs in 0..SNOOZE_ANSWER_MS && was.snoozeMinutes > 0) {
                snoozedUntilMs = snoozeAskedMs + was.snoozeMinutes * 60_000L
                phase = RingPhase.SNOOZED
            } else if (endedByItself(was, lastPositionMs, lastDurationMs, knownMs, if (heardAtMs > 0) nowMs - heardAtMs else 0L, nowMs - seenAtMs)) {
                progress.floatValue = if (was.loop) -1f else 1f
                remainingSeconds = -1
                // (16 December 2026) Where it stopped: the player's last place, moved on by the time since (a second
                // at most), never past the recording's end.
                if (anchorPositionMs >= 0) {
                    val p = anchorPositionMs + (nowMs - anchorAtMs).coerceIn(0L, 1000L)
                    endedAtPositionMs = if (lastDurationMs > 0) minOf(p, lastDurationMs.toLong()) else p
                    endedAtMs = nowMs
                }
                android.util.Log.i("NoorSay", "ended at=$endedAtPositionMs")
                phase = RingPhase.ENDED
            } else phase = RingPhase.LEAVING
        }
        return true
    }

    /** The player's place in the sound ([p]; null while nothing plays yet), read now and then. */
    fun sample(p: AdhanService.Progress?, nowMs: Long) {
        val now = playing ?: return
        if (phase != RingPhase.RINGING || p == null) return
        if (heardAtMs == 0L && p.positionMs > 0) heardAtMs = nowMs - p.positionMs
        if (p.positionMs > 0) { anchorPositionMs = p.positionMs.toLong(); anchorAtMs = nowMs }
        if (now.gradualSeconds > 0 && heardAtMs > 0) {
            // (The player's own rise: from a twentieth to the whole, as the square of the time.)
            val f = ((nowMs - heardAtMs) / (now.gradualSeconds * 1000f)).coerceIn(0f, 1f)
            level.floatValue = RISE_FROM + (1f - RISE_FROM) * f * f
        } else if (heardAtMs > 0) level.floatValue = 1f
        if (now.loop) return
        val duration = if (p.durationMs > 0) p.durationMs.toLong() else knownMs
        if (duration <= 0) return
        if (p.durationMs > 0) {
            lastPositionMs = p.positionMs; lastDurationMs = p.durationMs
            if (knownMs > 0) soundIsTheChosen = kotlin.math.abs(p.durationMs - knownMs) < 3000
        }
        // (With "Stop after", the end is the limit's, not the recording's.)
        val whole = if (now.maxSeconds > 0) minOf(duration, now.maxSeconds * 1000L) else duration
        val at = p.positionMs.toLong().coerceIn(0L, whole)
        progress.floatValue = at.toFloat() / whole
        remainingSeconds = ((whole - at + 999) / 1000).toInt()
    }

    /**
     * Snooze was pressed at [nowMs]. The screen says until when once the service has done it (the sound stops: [onNow]
     * with nothing, within [SNOOZE_ANSWER_MS]); a Snooze the service ignores (the Adhan has just taken the alarm's
     * place) leaves the screen ringing, and it turns to what sounds now. Without minutes to say, the screen just leaves.
     */
    fun snoozed(nowMs: Long) {
        val minutes = playing?.snoozeMinutes ?: 0
        if (minutes > 0) snoozeAskedMs = nowMs else phase = RingPhase.LEAVING
    }
    private var snoozeAskedMs = 0L

    fun leave() { phase = RingPhase.LEAVING }

    /**
     * (0.35) Where the player is in the sound at [nowMs] (ms), from its last reading moved on by the time since (at most a
     * second: a player that has stalled is not run ahead of); below 0 when it is not known or the sound is not ringing.
     */
    fun positionAt(nowMs: Long): Long =
        if (anchorPositionMs < 0 || phase != RingPhase.RINGING) -1L else anchorPositionMs + (nowMs - anchorAtMs).coerceIn(0L, 1000L)

    /** (16 December 2026) Where the sound stopped by itself (or at its "Stop after"), ms into it; -1 while it plays, or if not known. */
    var endedAtPositionMs = -1L
        private set
    private var endedAtMs = 0L

    /**
     * (16 December 2026) The sound's own clock for the Adhan's words ([AdhanSay]): while it rings, where the player is
     * ([positionAt]); once it has ended by itself, where it stopped and on from there with the time since, so that the
     * reply then on the screen keeps its time before the du'a comes. -1: not known, or the screen is leaving.
     */
    fun soundClockAt(nowMs: Long): Long = when {
        phase == RingPhase.RINGING -> positionAt(nowMs)
        phase == RingPhase.ENDED && endedAtPositionMs >= 0 -> endedAtPositionMs + (nowMs - endedAtMs).coerceAtLeast(0L)
        else -> -1L
    }

    /** (16 December 2026) Where the sound stopped ([endedAtPositionMs]), or [Long.MAX_VALUE] while it plays. */
    fun soundEnd(): Long = if (phase == RingPhase.ENDED && endedAtPositionMs >= 0) endedAtPositionMs else Long.MAX_VALUE

    /** Whether the volume key now held down was taken by the screen (its repeats and its release are taken too). */
    private var keyTaken = false

    /**
     * (0.35) A volume key went down ([down]; [repeat]: how many times it has repeated while held) or up. While the sound
     * rings, its first press stops it, or snoozes an alarm that has Snooze; that key's repeats and its release are then
     * taken as well, so the volume does not change. Otherwise the key is the volume's.
     */
    fun onVolumeKey(down: Boolean, repeat: Int): VolumeKey {
        if (!down) return if (keyTaken) { keyTaken = false; VolumeKey.TAKEN } else VolumeKey.PASS
        if (keyTaken) return VolumeKey.TAKEN
        val now = playing
        if (repeat != 0 || now == null || phase != RingPhase.RINGING) return VolumeKey.PASS
        keyTaken = true
        return if (now.alarmId != 0 && now.snoozeLabel != null && now.snoozeMinutes > 0) VolumeKey.SNOOZE else VolumeKey.STOP
    }

    companion object {
        /** The player's `START_GAIN`. */
        const val RISE_FROM = 0.05f
        /** How soon after Snooze the service's answer (the sound stopping) is taken for it. */
        const val SNOOZE_ANSWER_MS = 5_000L

        /**
         * Whether a sound that is over played to its own end (or to its "Stop after"), rather than being stopped: its
         * last known place was within three seconds of its end (the player itself takes an end 2.5 s early for an end),
         * or its limit has passed, or, for a sound too short to have been caught playing, its whole length has passed
         * since the screen first saw it. An alarm ([AdhanService.Playing.loop]) never ends by itself: after its ten
         * minutes it was missed.
         */
        fun endedByItself(p: AdhanService.Playing, positionMs: Int, durationMs: Int, knownMs: Long, heardForMs: Long, seenForMs: Long): Boolean = when {
            p.loop -> false
            durationMs > 0 && positionMs >= durationMs - 3000 -> true
            p.maxSeconds > 0 && heardForMs >= p.maxSeconds * 1000L - 500 -> true
            durationMs == 0 && knownMs > 0 && seenForMs >= knownMs - 1000 -> true
            else -> false
        }
    }
}

/** (0.35) What a volume key does to the ringing screen ([RingState.onVolumeKey]). */
internal enum class VolumeKey {
    /** Nothing: the key sets the volume. */
    PASS,
    /** Nothing more, but the key is the screen's (the release, or the repeats, of a press that stopped or snoozed). */
    TAKEN,
    STOP, SNOOZE,
}

/** A sound's name as the library or the user gave it, its length in seconds, and whether it is one of the library's Adhans. */
internal data class RingSound(val name: String?, val seconds: Double, val adhan: Boolean = false)

/** What the library (a bundled file, [asset]) or the user's own sounds ([file]) say of what is asked to play; null if neither knows it. */
internal fun ringSound(context: Context, asset: String?, file: String?, arabic: Boolean): RingSound? = runCatching {
    when {
        asset != null -> SoundLibrary.get(context).entries.firstNotNullOfOrNull { e ->
            when (asset) {
                // (Polish hunt, 16 December 2026) In the app's language: in Urdu the screen said "Dubai کی اذان".
                e.file -> RingSound(com.noor.app.ui.adhan.SoundTitles.of(context, e, arabic), e.seconds, e.kind == SoundKind.ADHAN)
                e.shortFile -> RingSound(com.noor.app.ui.adhan.SoundTitles.of(context, e, arabic), e.shortSeconds ?: 0.0, e.kind == SoundKind.ADHAN)
                else -> null
            }
        }
        file != null -> CustomSounds(context).let { c -> c.list().firstOrNull { c.file(it)?.absolutePath == file }?.let { RingSound(it.name, it.seconds) } }
        else -> null
    }
}.getOrNull()

/**
 * What the screen says for what is sounding ([p]). An alarm: its name, and under the clock its prayer, that prayer's time
 * and the place (the alert's own line, `AlertText.alarmBody`). A prayer's alert: the prayer's name alone as the largest
 * word (the alert's sentence, "Time for Fajr", is what a screen reader says), and under its time ([ringTimeMs]) the
 * place. (0.38, the owner: the phone's clock is never said on a prayer's screen; until 0.37 the clock stood there, and
 * the prayer's time joined it once the minute had turned: "8:52 PM · Dhuhr 8:51 PM · Dubai".) Shuruq keeps the alert's own words: "Shuruq", and "Fajr time has ended" under the clock. [adhan]: what
 * sounds is one of the library's Adhans ("Makkah Adhan"; never at Shuruq, which has none).
 */
internal fun ringUi(p: AdhanService.Playing, arabic: Boolean, zone: ZoneId, sky: RingSky, sound: String? = null, adhan: Boolean = false,
                    /** (0.34) The words of a language other than English and Arabic. */ words: com.noor.prayer.text.Words? = null): RingUi {
    val body = p.body.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    if (p.alarmId != 0) return RingUi(true, null, p.title, p.title, body, null, p.snoozeLabel, sky)
    val parts = p.title.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    val prayer = p.prayer
    val name = when (prayer) {
        null, Prayer.SHURUQ -> parts.firstOrNull() ?: p.title
        else -> Formatter(arabic, Numerals.WESTERN, TimeFormat.H12, words).prayerName(prayer, Instant.ofEpochMilli(p.atMs).atZone(zone).toLocalDate())
    }
    val facts = (if (prayer == Prayer.SHURUQ || prayer == null) parts.drop(1) else emptyList()) + body.drop(1)
    // (0.37) A prayer's Adhan (one of the library's: what is known to be an Adhan) brings its du'a; Shuruq has none.
    return RingUi(false, prayer, name, p.title, facts, sound, null, sky, adhan = adhan && prayer != Prayer.SHURUQ, dua = adhan && prayer != null && prayer != Prayer.SHURUQ)
}

/**
 * (0.38) The moment whose time the ringing screen shows, at [nowMs]: a prayer's own time (the alert's, [AdhanService.Playing.atMs]),
 * however long after it the screen is up; for one of the user's alarms, the time now.
 */
internal fun ringTimeMs(p: AdhanService.Playing?, nowMs: Long): Long = if (p != null && p.alarmId == 0) p.atMs else nowMs

/**
 * The ringing screen for [now] as it stands while the sound plays, with the time [clock] and the sky for the Sun at
 * [sun] (its height in degrees, and whether it is after noon): for the renders and the tests of the app's screens.
 */
@Composable
internal fun AdhanScreen(now: AdhanService.Playing?, onStop: () -> Unit, onClose: () -> Unit, onSnooze: () -> Unit = {}, clock: Pair<String, String?>? = null,
                         sun: Pair<Double, Boolean>? = null, zone: ZoneId = ZoneId.systemDefault()) {
    now ?: return
    val arabic = isArabicUi()
    val words = com.noor.app.ui.components.uiWords()
    val ui = remember(now, arabic, words, sun) { ringUi(now, arabic, zone, sun?.let { RingSky.of(it.first, it.second) } ?: RingSky.Unknown, words = words) }
    RingScreen(ui, RingPhase.RINGING, { clock }, onStop, onSnooze, onClose, onClose)
}
