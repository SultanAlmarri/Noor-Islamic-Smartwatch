package com.noor.wear.alert

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertScheduler
import com.noor.prayer.WatchConfig
import com.noor.prayer.geo.dayIn
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.WearText
import com.noor.wear.ui.Gold
import com.noor.wear.ui.Ink
import com.noor.wear.ui.Mist
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.OnGold
import com.noor.wear.ui.PlatterHigh
import com.noor.wear.ui.Screen
import com.noor.wear.ui.Type
import com.noor.wear.ui.pressable
import java.time.Instant
import java.time.ZoneId
import kotlin.math.sqrt

/**
 * (Wear alerts audit, 16 December 2026) The watch's Adhan screen. Until then the watch had none: the Adhan sounded and the
 * watch vibrated once while the screen stayed dark (Wear OS wakes the screen only for a notification that makes its own
 * sound or vibration, and the Adhan's makes none: the player plays it). Nothing on the wrist said what was sounding, and
 * Stop was in the notification list, a swipe away; the Ongoing Activity's icon on the face opened the app, which has no
 * Stop. Now the playing notification's full-screen intent opens this, as Wear OS's own Clock shows a ringing alarm: the
 * screen wakes, over the watch face, with the prayer, its own time and the place, a large gold Stop at the foot (the
 * phone's ringing screen has the same) and, apart above it, "Hide and keep playing".
 *
 * Stop ends the sound and the vibration ([AdhanService.stop]) and the screen goes. Hide (or Back, or swiping the screen
 * away) only puts the screen away: the Adhan plays on, and the icon on the face brings the screen back while it sounds.
 * The screen goes by itself when the sound has ended, or was stopped from the notification. A key the app may have while
 * it rings (a Wear OS watch's extra buttons, a volume key) stops it, as the phone's volume keys do; the main side button
 * and Back are the system's (home; Back puts the screen away).
 */
class WatchAdhanActivity : ComponentActivity() {
    private val openedAt = SystemClock.uptimeMillis()
    /** Whether a key that stopped the sound is still held: its repeats and its release are taken too. */
    private var keyTaken = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val repo by lazy { (application as NoorWearApp).config }
        // Opened when nothing sounds (it ended as the icon was tapped): gone after a moment's grace, which the service may
        // need when it opens the screen a little before its player is on.
        window.decorView.postDelayed({ if (AdhanService.nowPlaying.value == null) finish() }, START_GRACE_MS)
        setContent {
            // (Nothing is drawn until the watch's settings are read, so the screen opens in its language, not English first.
            // Before the first unlock after a restart they cannot be read: the copy kept with the alarms then.)
            val config by produceState<Loaded?>(null) {
                if (!androidx.core.os.UserManagerCompat.isUserUnlocked(this@WatchAdhanActivity)) value = Loaded(AlertScheduler.lockedConfig(this@WatchAdhanActivity))
                else repo.config.collect { value = Loaded(it) }
            }
            val now by AdhanService.nowPlaying.collectAsState()
            // Gone by itself once nothing sounds (it ended, or was stopped from the notification); in the first moments,
            // the check above decides.
            LaunchedEffect(now) { if (now == null && SystemClock.uptimeMillis() - openedAt >= START_GRACE_MS) finish() }
            val loaded = config ?: return@setContent
            val playing = now ?: return@setContent
            NoorWearTheme(loaded.config) { t ->
                WatchAdhanScreen(watchRing(playing, loaded.config, t), onStop = ::stopSound, onHide = ::finish, openedAt = openedAt)
            }
        }
    }

    private fun stopSound() {
        AdhanService.stop(this)
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode in STOP_KEYS) {
            if (event.action == KeyEvent.ACTION_UP) { if (keyTaken) { keyTaken = false; return true } }
            else if (keyTaken) return true
            else if (event.repeatCount == 0 && AdhanService.nowPlaying.value != null) { keyTaken = true; stopSound(); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    private class Loaded(val config: WatchConfig?)

    companion object {
        /** How long the screen waits, when it opens, for the sound to be reported playing before it goes. */
        const val START_GRACE_MS = 3_000L
        /** (As the phone's ringing screen: a touch that comes in the first moments, the hand already on the glass, does nothing.) */
        const val TAP_GUARD_MS = 350L

        /**
         * The keys that stop the Adhan while it rings: a Wear OS watch's extra buttons (the main one, STEM_PRIMARY, is
         * the system's) and the volume keys of a watch that has them, as the phone's volume keys do.
         */
        val STOP_KEYS = setOf(KeyEvent.KEYCODE_STEM_1, KeyEvent.KEYCODE_STEM_2, KeyEvent.KEYCODE_STEM_3,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)

        fun intent(context: Context): Intent = Intent(context, WatchAdhanActivity::class.java)
    }
}

/** What the watch's Adhan screen says: the prayer, its own time (not the clock's), and the place (null: none chosen). */
internal data class WatchRing(val name: String, val time: String, val place: String?)

/** [WatchRing] of what sounds ([p]): a prayer's name (Jumu'ah on a Friday), in the watch's language and digits. */
internal fun watchRing(p: AdhanService.Playing, config: WatchConfig?, t: WearText): WatchRing {
    val zone = config?.zone ?: ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(p.atMs)
    val name = p.prayer?.let { t.name(it, at.dayIn(zone)) } ?: p.title
    return WatchRing(name, t.time(at, zone), config?.let { t.placeWithFlag(it) })
}

/**
 * The screen itself: on black, the prayer's name in gold, its time, the place; Stop the gold button that fills the foot
 * of the round screen, where the thumb finds it; "Hide and keep playing" a quiet pill a little above it, apart (as on the
 * phone's ringing screen, Hide above Stop). Everything stays inside the round screen from the smallest round watch
 * (192 dp) to the largest (227 dp), in every language (`WatchAdhanScreen*Test`).
 */
@Composable
internal fun WatchAdhanScreen(ring: WatchRing, onStop: () -> Unit, onHide: () -> Unit, openedAt: Long = 0L) {
    val armed = { SystemClock.uptimeMillis() - openedAt >= WatchAdhanActivity.TAP_GUARD_MS }
    val h = Screen.height()
    // (A Medium EdgeButton below 215 dp leaves no room for the rest.)
    val small = Screen.width() < 215.dp
    // (How far an EdgeButton reaches up from the screen's foot: Small 56 dp, Medium 70 dp, and 3 dp under it.)
    val stopHeight = if (small) 59.dp else 73.dp
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val t = com.noor.wear.ui.LocalWearText.current
        val top = h * 0.08f
        val fit = rememberRingFit(ring, stringResource(R.string.alert_screen_hide), top, h - stopHeight - 8.dp, t.arabic, Screen.sp(23f, 29f), Screen.sp(17f, 21f))
        Column(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = top + fit.lower), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top) {
            BasicText(ring.name, style = fit.name, maxLines = 1, softWrap = false, modifier = Modifier.testTag("ring_name"))
            Text(ring.time, fit.time, Modifier.testTag("ring_time"))
            ring.place?.let { Text(it, fit.place, Modifier.widthIn(max = Screen.width() * 0.72f).testTag("ring_place")) }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = stopHeight + 8.dp).widthIn(max = Screen.width() * 0.92f)
            .pressable(RoundedCornerShape(50), PlatterHigh) { if (armed()) onHide() }
            .padding(horizontal = 14.dp, vertical = 5.dp).testTag("ring_hide"), contentAlignment = Alignment.Center) {
            // (One line: a long language's words step down in size rather than take a second line. 0.37: to 9.5 dp whatever the
            // text size, and in a wider pill: German's were cut on the smallest watch, Spanish's at the largest text.)
            BasicText(stringResource(R.string.alert_screen_hide), style = Type.note.copy(fontWeight = FontWeight.Medium, color = Ink, textAlign = TextAlign.Center),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = with(LocalDensity.current) { 9.5.dp.toSp() }, maxFontSize = Type.note.fontSize, stepSize = 0.5.sp))
        }
        EdgeButton(onClick = { if (armed()) onStop() }, modifier = Modifier.align(Alignment.BottomCenter).testTag("ring_stop"),
            buttonSize = if (small) EdgeButtonSize.Small else EdgeButtonSize.Medium,
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = OnGold)) {
            BasicText(stringResource(com.noor.alerts.R.string.noor_alert_stop), style = Type.title.copy(color = OnGold, textAlign = TextAlign.Center), maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = Type.title.fontSize, stepSize = 0.5.sp))
        }
    }
}

/** How the three lines over the Adhan's buttons are written, and how much lower than usual they start. */
private class RingFit(val name: TextStyle, val time: TextStyle, val place: TextStyle, val lower: Dp)

/**
 * 0.37: the name whole and inside the round screen, which is narrow so near its top, and the place clear of Hide. Until
 * 0.36 a long name ran past the edge at both ends ("Freitagsgebet", "Salida del sol") or was cut ("Sonnenaufgang"), and at
 * the largest text the place was under Hide on the smallest watch. Lines that fit stay as they were. Else: where the three
 * are too tall for the room between [top] and Hide (over [foot]), all step down together; a long name starts lower, where
 * the screen is wider, as far as that room allows, and only then steps down by itself.
 */
@Composable
private fun rememberRingFit(ring: WatchRing, hide: String, top: Dp, foot: Dp, arabic: Boolean, nameSize: TextUnit, timeSize: TextUnit): RingFit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val r = Screen.width().value / 2
    return remember(ring, hide, top, foot, arabic, nameSize, timeSize, density, r) {
        fun measured(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1)
        fun tall(text: String, style: TextStyle) = measured(text, style).size.height / density.density
        fun name(k: Float) = (nameSize * k).let { if (arabic) Type.kufi(it) else Type.title.copy(fontSize = it, lineHeight = it * 1.25f) }
            .copy(color = Gold, textAlign = TextAlign.Center)
        fun time(k: Float) = Type.row.copy(fontSize = timeSize * k, lineHeight = timeSize * k * 1.3f, fontFeatureSettings = "tnum", color = Ink)
        fun place(k: Float) = Type.note.copy(fontSize = Type.note.fontSize * k, lineHeight = Type.note.lineHeight * k, fontWeight = FontWeight.Medium, color = Mist)
        // (Hide: its words, 5 dp over and under them, and 2 dp clear of the place.)
        val room = foot.value - tall(hide, Type.note.copy(fontWeight = FontWeight.Medium)) - 10f - 2f - top.value
        fun free(nameK: Float, k: Float) = room - tall(ring.name, name(nameK)) - tall(ring.time, time(k)) - (ring.place?.let { tall(it, place(k)) } ?: 0f)
        /** The name's letters within the round edge, a dp and a half clear of it: their tops are three quarters of the size over their line. */
        fun inside(nameK: Float, lower: Float): Boolean {
            val style = name(nameK); val m = measured(ring.name, style)
            val y = top.value + lower + (m.firstBaseline - with(density) { style.fontSize.toPx() } * 0.75f) / density.density
            return m.size.width / density.density / 2 <= sqrt((r * r - (r - y) * (r - y)).coerceAtLeast(0f)) - 1.5f
        }
        var k = 1f
        while (k > 0.7f && free(k, k) < 0f) k -= 0.02f
        var nameK = k
        while (nameK > 0.45f && !inside(nameK, free(nameK, k).coerceAtLeast(0f))) nameK -= 0.02f
        val most = free(nameK, k).coerceAtLeast(0f)
        var lower = 0f
        while (lower < most && !inside(nameK, lower)) lower = (lower + 1f).coerceAtMost(most)
        RingFit(name(nameK), time(k), place(k), lower.dp)
    }
}

/** One line, centred, never wider than [modifier] allows (ellipsized). */
@Composable
private fun Text(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) =
    BasicText(text, modifier, style.copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
