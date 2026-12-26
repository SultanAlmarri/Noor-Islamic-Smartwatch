package com.noor.app.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.alerts.AlertPlayer
import com.noor.alerts.AlertScheduler
import com.noor.alerts.SoundLibrary
import com.noor.alerts.SoundSource
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.DailyConfig
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.adhan.open
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorMotion
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.components.rememberSingleLauncher
import com.noor.app.ui.components.withTick
import com.noor.app.ui.opening.LocalOpening
import com.noor.app.ui.opening.OpeningMode
import com.noor.app.ui.opening.OpeningState
import com.noor.app.ui.settings.SettingsViewModel
import com.noor.app.ui.theme.Kufi
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyDisc
import com.noor.app.ui.today.SkyGeometry
import com.noor.prayer.Prayer
import com.noor.prayer.TimedEvent
import com.noor.prayer.alerts.SoundIds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel
import com.noor.prayer.geo.clockIn

/**
 * First run (0.33: three moments on the home screen's own sky; docs/WELCOME_033_NOTES.md).
 *
 * Until 0.32 the welcome told what Minhad is (a cover with four rows of features) and then had a page for each thing
 * it asks for, four of them. Now it shows it, and asks for less:
 *
 * 1. **The cover** is the sky of a day as the home screen draws it ([WelcomeSky]): the Sun goes along its path from
 *    dawn to night, each prayer's mark lights as it passes and its name stands under the arch; a finger dragged across
 *    the sky takes the Sun with it (the home screen's own gesture). Minhad's mark, one line, one button.
 * 2. **The place**: "Use my location" or "Choose a city instead", with the reason in one line before Android asks.
 *    Allowed: the place's name and its next prayer appear in the sky, where the home screen has them, and the
 *    welcome goes on by itself. Refused, or a city instead: the location page opens, and closing it comes back here.
 * 3. **The Adhan**: a round button in the sky plays the first seconds of the Adhan's default voice; "Turn on the
 *    Adhan" asks for what Android needs for it, one after another in this same moment (notifications on Android 13
 *    and later; then, only where Android does not yet let Minhad ring at an exact time, the words change to say why
 *    and the button opens Android's page for it). "Not now" always ends the welcome. (Journeys, 25 December 2026:
 *    with notifications refused no alert can sound at all, so the words say that first, with the button to turn them
 *    on; exact alarms, which only make the Adhan late, are spoken of once notifications are allowed.)
 *
 * The way out: the words go, the Sun goes round to the hour it really is, and the home screen comes in over the same
 * sky with its own opening ([OpeningState.begin]).
 *
 * What each answer records is as it was (0.15 to 0.32): `setLocationMode(AUTO)` when the location is allowed,
 * `setAlertsEnabled(true)` on "Turn on the Adhan" (off again on "Not now" after going back), `completeOnboarding`
 * at the end. Two things are different. Background location ("Keep times right when you travel") is no longer asked
 * here: it is in Settings → Location, where it always was, with the same words. And a city is chosen before the
 * Adhan's moment, not after the welcome, so that everyone leaves through the home screen.
 */
@Composable
fun OnboardingScreen(contentPadding: PaddingValues, onChooseCity: () -> Unit, onFinished: () -> Unit, vm: SettingsViewModel = viewModel()) {
    // (Saved: Android's permission dialog and the location page can outlive this page, and the moment must still be there after.)
    var step by rememberSaveable { mutableIntStateOf(COVER) }
    /** The Adhan's second ask (exact alarms) is on show. */
    var exact by rememberSaveable { mutableStateOf(false) }
    /** The Adhan was turned on and notifications are off, so nothing can sound: said, with the way to turn them on. */
    var muted by rememberSaveable { mutableStateOf(false) }
    /** The Adhan was turned on here, so "Not now" after going back turns it off again. */
    var adhanChosen by rememberSaveable { mutableStateOf(false) }
    /** The location page was opened from here: coming back from it goes on to the Adhan. */
    var cityAsked by rememberSaveable { mutableStateOf(false) }
    /** The location was allowed just now: the place is being found, and shown for a moment before going on. */
    var seeking by rememberSaveable { mutableStateOf(false) }
    /**
     * (0.35 bug hunt) The location was allowed but the phone's location is switched off: nothing could be found, and the
     * welcome went on after three seconds without a word. The place's moment says so, and offers to turn it on.
     */
    var locationOff by rememberSaveable { mutableStateOf(false) }
    /** The welcome comes in once: not again when the screen is turned. */
    var arrived by rememberSaveable { mutableStateOf(false) }
    val ambient = LocalAmbientMotion.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val opening = LocalOpening.current
    val chooseCity by rememberUpdatedState(onChooseCity)
    val finished by rememberUpdatedState(onFinished)
    val settings by vm.settings.collectAsState()

    // ---- The day -------------------------------------------------------------------------------------------------
    val clock = remember { DayClock(if (ambient && !arrived) WelcomeDay.dawn else momentOf(step, ambient)) }
    LaunchedEffect(ambient) { clock.run(ambient) { haptics.feel(Feel.TICK) } }

    // ---- The place, once it is known: its name and its next prayer -------------------------------------------------
    val f = rememberAppFormatter()
    val placeLang = com.noor.app.ui.components.uiLang()
    val found by produceState<PlaceFound?>(null, settings, f, placeLang) {
        val s = settings
        val place = s?.let { PrayerProvider.place(it) }
        value = if (s == null || place == null) null else {
            val app = context.applicationContext as? NoorApplication
            val state = com.noor.app.util.orNull { DailyConfig.get(s, app?.container?.timetables)?.state(WelcomeDay.now()) }
            val next = state?.next
            PlaceFound(
                name = place.name(placeLang), fromPhone = place.fromGps,
                prayer = next?.let { f.prayerName(it.prayer, it.date) },
                time = next?.let { n -> n.at.clockIn(place.zone).toLocalTime().let { f.time(it.hour * 60 + it.minute) } },
                zone = place.zone, since = state?.current, upcoming = next,
            )
        }
    }
    val foundNow by rememberUpdatedState(found)

    // ---- The Adhan's preview ---------------------------------------------------------------------------------------
    val listen = remember { Listening(context.applicationContext) }
    DisposableEffect(listen) { onDispose { listen.stop() } }
    // (Never on after the app has gone to the background. Coming back, the alarm volume is looked at again.)
    LifecycleStartEffect(listen) { listen.recheck(); onStopOrDispose { listen.stop() } }
    // (The Adhan's moment says at once when the alarm volume is at nothing: the Adhan rings at that volume.)
    LaunchedEffect(step) { if (step == ADHAN) listen.recheck() }

    // ---- The way out -----------------------------------------------------------------------------------------------
    var leaving by remember { mutableStateOf(false) }
    val out = remember { Animatable(0f) }
    fun finish() {
        if (leaving) return
        leaving = true
        listen.stop()
        // The welcome is recorded as done at once; with motion allowed the words then leave and the day goes round
        // to the hour it is before the home screen is opened.
        val recorded = vm.completeOnboarding()
        scope.launch {
            if (ambient) {
                // (Where a place is known, from where its Sun stands: the model day is placed by its prayers.)
                val zone = foundNow?.zone ?: ZoneId.systemDefault()
                clock.rest(WelcomeDay.handOver(foundNow?.sky(WelcomeDay.now()) ?: (WelcomeDay.now().clockIn(zone).toLocalTime().toSecondOfDay() / 86400.0)))
                out.animateTo(1f, tween(LEAVE_MS, easing = LinearEasing))
            }
            // (Not before the record is written: it is written in this page's own scope, which ends when the page
            // is left. MainFlowTest caught the welcome left unrecorded.)
            recorded.join()
            // The home screen comes in as it does after a long while away: its sky runs on to this moment and its
            // parts settle, with no veil. (Never on the state that stands for "no opening": it is shared.)
            if (ambient && opening !== OpeningState.None) opening.begin(OpeningMode.FULL, veil = false, now = true)
            finished()
        }
    }

    // ---- What the buttons do -----------------------------------------------------------------------------------------
    // A tap acts once: from the tap until the next moment has settled nothing else is taken (0.33: two quick taps on
    // the cover's button used to answer the next page's question too).
    var armed by remember { mutableStateOf(arrived || !ambient) }
    var acts by remember { mutableIntStateOf(0) }
    LaunchedEffect(acts) { delay(if (acts == 0 && !armed) ENTER_ARM_MS else ARM_MS); armed = true }
    fun act(what: () -> Unit) {
        if (!armed || leaving) return
        armed = false; acts++
        what()
    }

    fun toCity() { cityAsked = true; listen.stop(); chooseCity() }
    val foreground = rememberSingleLauncher(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // Allowed (precise or approximate: Minhad works with either): the place follows the phone, and is shown.
        // Refused: a city is chosen by hand.
        if (result.values.any { it }) { vm.setLocationMode(LocationMode.AUTO); if (vm.locationServicesOn()) seeking = true else locationOff = true }
        else {
            // (Bug hunt, 11 December 2026) Remembered as every other location request does: refused twice here, Android
            // no longer asks, and the location page's "Use my current location" then did nothing at its first touch
            // (it opens Android's page for the app only once a refusal is on record, LocationScreen's HomePane).
            com.noor.app.ui.components.markRefused(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            toCity()
        }
    }
    // Back from Android's location settings: switched on, the place is looked for as after allowing it; still off, the
    // same words stay (a city can still be chosen instead).
    val locationSettings = rememberSingleLauncher(ActivityResultContracts.StartActivityForResult()) { _ ->
        if (vm.locationServicesOn()) { locationOff = false; vm.setLocationMode(LocationMode.AUTO); seeking = true }
    }
    // 0.25: since Android 12 an app may ring at an exact time only if the user allows "Alarms & reminders", and since
    // Android 14 that is off for a new install. So, only when the Adhan was turned on and exact alarms are not
    // allowed, the Adhan's moment says why and opens Android's page for it; either answer ends the welcome.
    // (Coming back from Android's page, whatever was chosen there, ends the welcome. A launcher, so that the moment is
    // not lost if Android rebuilt the activity meanwhile. Each of the three asks one thing at a time: a second tap
    // while Android's dialog is on its way does nothing, `rememberSingleLauncher`.)
    val exactAlarms = rememberSingleLauncher(ActivityResultContracts.StartActivityForResult()) { _ -> finish() }
    // What is still missing for the Adhan, one thing at a time and the worst first; with nothing missing, the way out.
    fun afterAdhan() {
        muted = !com.noor.app.ui.components.notificationsOn(context)
        exact = !muted && !AlertScheduler.canScheduleExact(context)
        if (!muted && !exact) finish()
    }
    // (Allowed, the countdown notification is shown at once, `rememberNotificationRequest`. Refused for good, the button
    // opens Android's page.)
    val notifications = com.noor.app.ui.components.rememberNotificationRequest { afterAdhan() }
    // Back from Android's settings (its page, or the shade): the words follow what is allowed there now.
    LifecycleResumeEffect(muted) {
        if (muted && !leaving && com.noor.app.ui.components.notificationsOn(context)) {
            com.noor.app.notify.StatusNotification.refreshAsync(context)
            afterAdhan()
        }
        onPauseOrDispose { }
    }
    fun primary() = act {
        when {
            step == COVER -> step = PLACE
            // (0.33 review) While the place is found and shown the button says "Continue": the way on is always there
            // (the welcome still goes on by itself a moment later; a tap only goes sooner).
            seeking -> { seeking = false; step = ADHAN }
            // Android shows its precise/approximate choice; Minhad works with either.
            step == PLACE && locationOff -> runCatching { locationSettings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }.onFailure { toCity() }
            step == PLACE -> foreground.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            // (Before Android 13 there is nothing to ask: notifications are turned on in Android's settings.)
            muted -> if (Build.VERSION.SDK_INT >= 33) notifications() else context.open(com.noor.app.ui.components.notificationSettings(context))
            !exact -> {
                listen.stop()
                vm.setAlertsEnabled(true); adhanChosen = true
                notifications()
            }
            // (Only met on Android 12 and later. A phone without that page: the Adhan tab says what to do.)
            else -> runCatching {
                exactAlarms.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
            }.onFailure { finish() }
        }
    }
    fun secondary() = act {
        when {
            seeking -> {}
            step == PLACE -> toCity()
            step == ADHAN && !exact && !muted -> { if (adhanChosen) { vm.setAlertsEnabled(false); adhanChosen = false }; finish() }
            step == ADHAN -> finish()
        }
    }
    fun back() {
        if (leaving) return
        listen.stop()
        when {
            seeking -> seeking = false
            locationOff -> locationOff = false
            muted -> muted = false
            exact -> exact = false
            step == ADHAN -> step = PLACE
            step == PLACE -> step = COVER
        }
    }
    // The way back: to the moment before (on the cover Android's own: it leaves the app, as it always did).
    BackHandler(enabled = step > COVER && !leaving) { back() }

    // Back from the location page: with a place chosen there, on to the Adhan; without one (Back, nothing chosen), the
    // place's question again. (0.33 code review: it went on to the Adhan whatever happened there, and the welcome could
    // end with no place at all. The question offers both ways, so nobody is held: "Choose a city instead" is always
    // there. The one way on without a place is the location allowed and not found within three seconds: it is being
    // followed and comes by itself, and until it does the home screen says "Set location".) Read from the store itself, not the screen's
    // copy of the settings, which can lag a moment behind what the location page has just written.
    LaunchedEffect(Unit) {
        if (!cityAsked) return@LaunchedEffect
        cityAsked = false
        val store = (context.applicationContext as? NoorApplication)?.container?.settings
        val now = runCatching { store?.current() }.getOrNull() ?: snapshotFlow { settings }.first { it != null }
        step = if (now?.let { PrayerProvider.place(it) } != null) ADHAN else PLACE
        // (0.35 bug hunt) "Use my current location" chosen there: the place is automatic and allowed, its first fix still
        // on its way. The question was asked again; now the place is waited for as after the welcome's own button (or,
        // with the phone's location off, that is said).
        if (step == PLACE && now?.locationMode == LocationMode.AUTO && vm.hasForegroundPermission()) {
            if (vm.locationServicesOn()) seeking = true else locationOff = true
        }
    }

    // The location was allowed: the place is looked for (in the app's own scope), shown for a moment when it is
    // found, and the welcome goes on; after three seconds without it, it goes on anyway (the name appears when it comes).
    val foundPulse = remember { Animatable(0f) }
    LaunchedEffect(seeking) {
        if (!seeking) return@LaunchedEffect
        val place = withTimeoutOrNull(SEEK_MS) { snapshotFlow { foundNow }.first { it != null } }
        if (place != null) {
            haptics.feel(Feel.CONFIRM)
            if (ambient) launch { foundPulse.snapTo(0f); foundPulse.animateTo(1f, tween(1100, easing = NoorMotion.Ease)) }
            delay(FOUND_MS)
        }
        seeking = false; step = ADHAN
    }

    // ---- The sky's moment for each step -------------------------------------------------------------------------------
    // (0.33 review) Once the place is known and shown (found, or on the Adhan's moment), the Sun goes to where the hour
    // is there, between the marks of the prayer whose time it is and of the next, the one the header names: never a
    // morning Sun under "Asr · 3:09 PM". Without a place: the morning for the place's question, the evening for the Adhan.
    val placed = found?.takeIf { (step == PLACE && seeking) || step == ADHAN }?.upcoming
    LaunchedEffect(step, ambient, placed) {
        if (leaving) return@LaunchedEffect
        if (step == COVER && ambient) {
            // (On a first start the day waits for the launch screen to go and the mark to settle.)
            if (!arrived) delay(900)
            clock.loop()
        } else clock.rest(foundNow?.takeIf { placed != null }?.sky(WelcomeDay.now()) ?: momentOf(step, ambient))
    }

    // The cover comes in behind the launch screen's dissolving veil: the mark from where the launch screen had it,
    // then the name, the Sun's path, the line and the button, one after another.
    val carry = remember { Animatable(if (ambient && !arrived) 0f else 1f) }
    val enter = remember { Animatable(if (ambient && !arrived) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!arrived && ambient) {
            delay(160)
            launch { carry.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 62f)) }
            // (The name and the rest wait until the mark has gone up past their place.)
            launch { enter.animateTo(1f, tween(1400, delayMillis = 380, easing = LinearEasing)) }
        }
        arrived = true
    }
    // What keeps the sky alive (the Sun's ring, the rings round the place, the Adhan's sound): only with ambient motion.
    val breath = if (ambient) rememberInfiniteTransition(label = "welcomeBreath").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "breath") else null

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val c = NoorTheme.colors
    val page = c.background
    val state = Shown(step = step, exact = exact, muted = muted, seeking = seeking, found = found, leaving = leaving)

    // What is in the sky comes and goes on springs (read in layers: nothing is recomposed by them).
    val motion = if (ambient) spring<Float>(dampingRatio = 0.82f, stiffness = 170f) else snap()
    val brand = animateFloatAsState(if (step == COVER) 1f else 0f, motion, label = "brand")
    val beacon = animateFloatAsState(if (step == PLACE && !leaving) 1f else 0f, motion, label = "beacon")
    val disc = animateFloatAsState(if (step == ADHAN && !leaving) 1f else 0f, motion, label = "disc")
    // (The place's question is asked under an empty sky, whatever was known before: its answer is what appears there.)
    val header = animateFloatAsState(if ((step == PLACE && seeking) || (step == ADHAN && found != null)) 1f else 0f, motion, label = "header")
    // (Whether each is there at all: composed again only when that turns, not at every frame of its spring.)
    val brandOn by remember { derivedStateOf { brand.value > 0.01f } }
    val discOn by remember { derivedStateOf { disc.value > 0.01f } }
    val headerOn by remember { derivedStateOf { header.value > 0.01f } }
    val leave: () -> Float = { (out.value * 3f).coerceIn(0f, 1f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(page)) {
        val titles = listOf(R.string.onboarding_tagline, R.string.perm_title, R.string.onb_adhan_title, R.string.welcome_exact_title, R.string.welcome_location_off_title, R.string.onb_adhan_title).map { stringResource(it) }
        val bodies = listOf(R.string.sky_scrub_hint_short, R.string.perm_body, R.string.onb_adhan_body, R.string.welcome_exact_body, R.string.welcome_location_off_body, R.string.adhan_warn_notifications).map { stringResource(it) }
        val warning = stringResource(R.string.adhan_warn_volume); val turnUp = stringResource(R.string.welcome_volume_up)
        val spec = rememberSpec(maxWidth, maxHeight, contentPadding, titles, bodies, warning, turnUp)
        val which = if (step == ADHAN && muted) MUTED else if (step == ADHAN && exact) 3 else if (step == PLACE && locationOff && !seeking) LOCATION_OFF else step
        val corner = if (spec.row) Alignment.TopStart else Alignment.TopCenter

        // ---- The sky -------------------------------------------------------------------------------------------------
        // (26 December 2026) No star where the mark and its name stand: one lay under the small "MINHAD" (3.4:1), and which letter it
        // met hung on a pixel of the name above it.
        var markAt by remember { mutableStateOf(Rect.Zero) }
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(spec.skyHeight)) {
            WelcomeSky(
                clock, spec.scene, page, stringResource(if (step == COVER) R.string.welcome_sky_desc else R.string.welcome_sky_still_desc), { f.prayerName(it) }, Modifier.fillMaxSize().testTag(WELCOME_SKY),
                interactive = step == COVER && !leaving,
                pathShown = { part(enter.value, 1, 5) }, beacon = { beacon.value * (1f - leave()) }, found = { foundPulse.value }, breath = { breath?.value ?: -1f }, starless = { markAt },
            )
            // Minhad's mark and name (the cover).
            if (brandOn) Brand(spec, { carry.value }, { enter.value }, Modifier.align(corner).onPlaced { markAt = Rect(it.positionInParent(), it.size.toSize()) }.padding(top = spec.brandTop, start = spec.cornerSide, end = spec.cornerSide).graphicsLayer {
                val b = brand.value
                alpha = markAlpha(b); val k = 0.9f + 0.1f * b; scaleX = k; scaleY = k; translationY = -(1f - b) * 12.dp.toPx()
            })
            // Whose time it is, beside the Sun (the cover).
            if (brandOn) BesideSun(clock, spec, Modifier.matchParentSize()) {
                MomentTag(clock, f::prayerName, spec, Modifier.testTag(WELCOME_TAG).graphicsLayer {
                    val p = brand.value * part(enter.value, 2, 5)
                    alpha = p; val k = 0.86f + 0.14f * p; scaleX = k; scaleY = k
                })
            }
            // The place and its next prayer, where the home screen has them (in once the mark has gone: never one through the other).
            if (headerOn) PlaceHeader(found, spec, Modifier.align(corner).padding(top = spec.headerTop, start = spec.cornerSide, end = spec.cornerSide).graphicsLayer {
                val v = placeAlpha(header.value, brand.value)
                alpha = v; translationY = (1f - v) * 12.dp.toPx(); val k = 0.94f + 0.06f * v; scaleX = k; scaleY = k
            })
            // The Adhan, to be heard.
            if (discOn) ListenButton(listen, { breath?.value ?: -1f }, spec.discSize, Modifier.align(Alignment.TopCenter).offset(y = spec.slot - spec.discSize / 2 - ListenHalo).graphicsLayer {
                val v = disc.value
                alpha = v; val k = 0.7f + 0.3f * v; scaleX = k; scaleY = k
            })
        }

        // ---- The words and the buttons ---------------------------------------------------------------------------------
        val volumeNote: @Composable () -> Unit = { VolumeCard(warning, turnUp, spec) { if (!listen.turnUp()) context.open(Intent(Settings.ACTION_SOUND_SETTINGS)) } }
        val block: @Composable (Int) -> Unit = { w ->
            WordsBlock(titles[w], bodies[w], spec, quietBody = w == COVER, bodyShown = { if (w == COVER && clock.touched) 0f else 1f }, enter = { if (w == COVER) enter.value else 1f },
                // (0.33 review) The alarm volume at nothing: said in the words themselves, with the way to turn it up
                // (it was a small capsule on the horizon, easy to miss).
                warning = if (w == ADHAN && listen.silent) volumeNote else null)
        }
        val words: @Composable (Modifier) -> Unit = { m ->
            if (ambient) AnimatedContent(
                targetState = which, modifier = m,
                transitionSpec = {
                    // Forward, the next words come from where reading goes; back, from where it came. The words before
                    // are gone before these are in: never two lines through each other.
                    // (The silenced Adhan's words come between its question and the exact alarms.)
                    val place = { w: Int -> if (w == MUTED) ADHAN + 0.5f else w.toFloat() }
                    val way = (if (place(targetState) > place(initialState)) 1 else -1) * (if (rtl) -1 else 1)
                    (fadeIn(tween(240, delayMillis = 130, easing = NoorMotion.Ease)) + slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 220f)) { way * it / 9 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(spring(dampingRatio = 1f, stiffness = 300f)) { -way * it / 14 })
                },
                contentAlignment = if (spec.row) Alignment.CenterStart else Alignment.TopCenter, label = "welcomeWords",
            ) { w -> block(w) }
            // (With ambient motion off the next words are simply there: an animated holder keeps the words before for a
            // few frames even when told not to animate, WelcomeDesignTest.)
            else Box(m, contentAlignment = if (spec.row) Alignment.CenterStart else Alignment.TopCenter) { block(which) }
        }
        // The buttons, always in the same place.
        val buttons: @Composable (Modifier) -> Unit = { m ->
            Column(m.testTag(WELCOME_BAR).graphicsLayer { alpha = part(enter.value, 4, 5) }, horizontalAlignment = Alignment.CenterHorizontally) {
                // (0.33 review: while the place was shown both buttons went, and the foot of the screen stood empty. The
                // main one stays, and says "Continue".)
                val busy = seeking
                GoldButton(stringResource(when {
                    step == COVER || busy -> R.string.welcome_continue; step == PLACE && locationOff -> R.string.locate_turn_on; step == PLACE -> R.string.perm_allow; muted -> R.string.adhan_action_notifications; !exact -> R.string.onb_adhan_on; else -> R.string.welcome_exact_allow
                }), ambient, spec.button, spec.label) { primary() }
                // The other way: quiet, but a button, and always there to be taken (not while the place is shown: there
                // is nothing to choose then, and TalkBack does not meet a button that cannot be seen).
                val second = step > COVER
                val other by animateFloatAsState(if (second && !busy) 1f else 0f, if (ambient) tween(NoorMotion.Standard) else snap(), label = "second")
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = Spec.Second).graphicsLayer { alpha = other }.then(if (busy) Modifier.clearAndSetSemantics { } else Modifier)) {
                    if (second) TextButton(onClick = withTick { secondary() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = Spec.Second), shape = ButtonShape) {
                        Label(stringResource(if (step == PLACE) R.string.perm_manual else R.string.welcome_not_now), ambient) {
                            Ink(it, color = c.goldText, style = spec.label)
                        }
                    }
                }
            }
        }
        // A swipe across the words: back to the moment before; on the cover, forward.
        val swipe = Modifier.pointerInput(rtl) {
            var run = 0f
            detectHorizontalDragGestures(onDragStart = { run = 0f }, onDragEnd = {
                val way = (if (rtl) -run else run) / 64.dp.toPx()
                if (way > 1f && step > COVER) back() else if (way < -1f && step == COVER) primary()
            }) { _, dx -> run += dx }
        }
        val under = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(spec.wordsHeight)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(bottom = contentPadding.calculateBottomPadding() + spec.foot)
            .graphicsLayer { alpha = 1f - leave() }.then(swipe)
        if (spec.row) {
            // A phone on its side: the words beside the buttons, under the whole width of the sky.
            Row(under.padding(horizontal = Spec.Side).wrapContentWidth().widthIn(max = 880.dp), verticalAlignment = Alignment.CenterVertically) {
                words(Modifier.weight(1f).fillMaxHeight())
                Spacer(Modifier.width(32.dp))
                buttons(Modifier.width(spec.column))
            }
        } else Column(under, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (spec.grouped) Arrangement.Center else Arrangement.Top) {
            // A phone: the words under the land, the buttons at the foot, within the thumb's reach. A screen with room
            // to spare (a tablet, an unfolded phone): the words and the buttons as one group in the middle of their
            // part, the words' height that of the longest, so the buttons never move.
            words((if (spec.grouped) Modifier.heightIn(min = spec.wordsMin).wrapContentHeight(Alignment.Top) else Modifier.weight(1f)).fillMaxWidth())
            // (Never closer than a breath, even where the largest text fills the words' part to its foot.)
            Spacer(Modifier.height(if (spec.grouped) spec.groupGap else Spec.Breath))
            buttons(Modifier.padding(horizontal = Spec.Side).wrapContentWidth().widthIn(max = spec.column))
        }
    }
    // (For tests: what is on show, and how often the welcome itself was composed.)
    androidx.compose.runtime.SideEffect { shownForTests = state; composedForTests++; dayForTests = clock }
}

internal const val COVER = 0
internal const val PLACE = 1
internal const val ADHAN = 2
/** (0.35) The words of the place's moment when the phone's location is off (not a step: the place's own moment). */
private const val LOCATION_OFF = 4
/** The words of the Adhan's moment when notifications are refused (not a step either). */
private const val MUTED = 5
/** The way out: the words go in the first third, the day turns to the hour it is. */
private const val LEAVE_MS = 900
/** After a tap, nothing else is taken for this long (the next moment's words are in by then). */
private const val ARM_MS = 420L
private const val ENTER_ARM_MS = 1200L
/** How long the place is looked for before the welcome goes on without its name, and how long the name is shown. */
private const val SEEK_MS = 3000L
private const val FOUND_MS = 1500L
internal const val WELCOME_BAR = "welcomeBar"
internal const val WELCOME_SKY = "welcomeSky"
internal const val WELCOME_PLACE = "welcomePlace"
internal const val WELCOME_LISTEN = "welcomeListen"
internal const val WELCOME_TAG = "welcomeTag"
internal const val WELCOME_TIME = "welcomeTime"
internal const val WELCOME_MARKER = "welcomeMarker"
internal const val WELCOME_VOLUME = "welcomeVolume"

/** What the welcome shows (for tests). */
internal data class Shown(val step: Int, val exact: Boolean, val muted: Boolean, val seeking: Boolean, val found: PlaceFound?, val leaving: Boolean)
@Volatile internal var shownForTests: Shown? = null
@Volatile internal var composedForTests = 0
/** For tests: the welcome's day (where its Sun stands). */
@Volatile internal var dayForTests: DayClock? = null

/** The place the times are for, and its next prayer, as the welcome writes them. */
@Immutable
internal data class PlaceFound(
    val name: String, val fromPhone: Boolean, val prayer: String?, val time: Pair<String, String?>?, val zone: ZoneId,
    /** The prayer whose time it is at the place, and the next (the one [prayer] names): where the Sun stands between them. */
    val since: TimedEvent? = null, val upcoming: TimedEvent? = null,
) {
    /** Where the welcome's Sun stands at [now] for this place (a fraction of the model day), or null when not known. */
    fun sky(now: java.time.Instant): Double? {
        val a = since ?: return null; val b = upcoming ?: return null
        val total = java.time.Duration.between(a.at, b.at).toMillis().toDouble()
        return WelcomeDay.between(a.prayer, b.prayer, if (total > 0) java.time.Duration.between(a.at, now).toMillis() / total else 0.0)
    }
}

private fun momentOf(step: Int, ambient: Boolean): Double = when (step) { COVER -> if (ambient) WelcomeDay.dawn else WelcomeDay.still; PLACE -> WelcomeDay.morning; else -> WelcomeDay.evening }

/** Glass over the sky that white words can be read on whatever the sky's hour (the home screen's hint has the same). */
internal val SmokedGlass = Color(0x800B1020)
/**
 * (Round 12b, the owner's wave, 9 December 2026) The moment's tag's glass, a little denser: it travels beside the Sun,
 * and on the wave a prayer's white mark can pass under its words (Asr's at eight in the morning on a small phone: 3.6:1
 * through [SmokedGlass]). At 60 % even pure white under it leaves the words 5:1.
 */
private val TagGlass = Color(0x990B1020)
/** Its edge, lit from above (the app's own glass edge, `glassEdge`). */
private val GlassTop = Color(0x52FFFFFF)
private val GlassLow = Color(0x14FFFFFF)
private val ButtonShape = RoundedCornerShape(28.dp)
/** A soft shade round words written on the sky itself, so white stays crisp on the palest sky (as the home screen's). */
private val SkyShade = Shadow(Color(0x66000820), Offset(0f, 1f), 10f)

/**
 * The mark and the place's header share the top of the sky, and are never seen through each other (the first motion
 * frames had "Asr" through "منهاد"): the mark fades in the first quarter of its spring ([brand] 1 → 0, so the place
 * can come in sooner), and the header only once the mark is gone. WelcomeMotionTest.
 */
internal fun markAlpha(brand: Float): Float = ((brand - MarkGone) / (1f - MarkGone)).coerceIn(0f, 1f)
internal fun placeAlpha(header: Float, brand: Float): Float = header * ((MarkGone - brand) / MarkGone).coerceIn(0f, 1f).let { it * it }
private const val MarkGone = 0.25f

/** How far the [order]-th of [of] pieces has come in, when the whole entrance is at [t] (0..1). */
private fun part(t: Float, order: Int, of: Int): Float {
    if (t >= 1f) return 1f
    val span = 0.46f
    val start = (1f - span) * order / (of - 1).coerceAtLeast(1)
    return NoorMotion.Ease.transform(((t - start) / span).coerceIn(0f, 1f))
}

private fun Modifier.arrives(enter: () -> Float, order: Int, of: Int, lift: Dp = 18.dp): Modifier = graphicsLayer {
    val p = part(enter(), order, of)
    alpha = p
    translationY = (1f - p) * lift.toPx()
}

/**
 * Where everything stands, for a screen of one size, one language and one size of text. One build for every screen: the
 * sky above at the whole width, the land flowing into the page, the words and the buttons on the page.
 *
 * - The horizon is as low as the words allow (the longest of the welcome's four texts, so that it never moves from
 *   one moment to the next), between a quarter and a little over half of the height.
 * - The arch is as high as the room under the mark allows, and never higher than two fifths of the width (higher, it is
 *   a spire). The mark stands over its name where that leaves the arch most of its height, else beside it.
 * - [grouped] (a tablet, an unfolded phone): the words and the buttons stand together in the middle of their part.
 * - [row] (a phone on its side): the mark in the corner where reading starts, so the arch has the sky's whole
 *   height; under it the words on the side where reading starts and the buttons beside them.
 */
@Immutable
internal class Spec(
    val row: Boolean, val compact: Boolean, val wide: Boolean,
    /** A tablet or a large unfolded screen: everything a size larger (0.33 review: the column was a phone's on a large canvas). */
    val large: Boolean,
    val skyHeight: Dp, val scene: SceneLayout,
    /** In the sky's box, from its top: the mark, the place's header, and the middle of what stands under the arch. */
    val brandTop: Dp, val headerTop: Dp, val slot: Dp, val discSize: Dp,
    /** The mark over its name (else beside it), and the place over its next prayer (else on one capsule): by the room over the arch. */
    val brandStacked: Boolean, val headerStacked: Boolean,
    /** The height of the words and buttons, from the foot; the air over the words; the least height of the words' part. */
    val wordsHeight: Dp, val wordsTop: Dp, val wordsMin: Dp,
    val column: Dp, val button: Dp, val foot: Dp,
    val title: TextStyle, val body: TextStyle, val hint: TextStyle, val label: TextStyle,
    /** The alarm volume's note: its words, and its sign; [cardStacked]: its "Turn up" under its words (large text). */
    val card: TextStyle, val cardIcon: Dp, val cardStacked: Boolean = false,
) {
    val grouped: Boolean get() = wide
    /** What stands in the sky's corner (a phone on its side) keeps this far from the screen's side. */
    val cornerSide: Dp get() = if (row) Side else 0.dp

    companion object {
        val Side = 24.dp
        val Second = 48.dp
        /** Between the words and the buttons: at least a breath on a phone; a group's own gap on a large screen. */
        val Breath = 8.dp
        val GroupGap = 28.dp
        val GroupGapLarge = 40.dp
    }
    /** Between the words and the buttons on a large screen. */
    val groupGap: Dp get() = if (large) GroupGapLarge else GroupGap
}

@Composable
private fun rememberSpec(width: Dp, height: Dp, pad: PaddingValues, titles: List<String>, bodies: List<String>, warning: String, turnUp: String): Spec {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val type = MaterialTheme.typography
    val top = pad.calculateTopPadding(); val bottom = pad.calculateBottomPadding()
    val arabic = isArabicUi()
    return remember(width, height, top, bottom, titles, bodies, warning, turnUp, density, type, arabic) {
        val row = height < 520.dp && width > height
        val wide = width >= 600.dp && !row
        val large = wide && minOf(width, height) >= 720.dp
        val compact = row || height < 700.dp
        val tiny = !row && height < 600.dp
        // Text made larger in Android's settings: the lines one reads grow all the way; what is large already (the
        // titles, the buttons' words) grows a part of it, as large titles do on an iPhone.
        fun grown(most: Float) = density.fontScale.let { if (it > most) most / it else 1f }
        val align = if (row) TextAlign.Start else TextAlign.Center
        // (A tablet: a size larger everywhere, as iPadOS sets its onboarding; 0.33 review: at 40 sp the column was a
        // phone's lost on a large canvas.)
        val title = type.headlineLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = (if (large) 48.sp else if (wide) 34.sp else if (tiny) 24.sp else if (compact) 26.sp else 30.sp) * grown(1.2f),
            lineHeight = (if (large) 57.sp else if (wide) 42.sp else if (tiny) 30.sp else if (compact) 33.sp else 38.sp) * grown(1.2f), lineBreak = LineBreak.Heading, textAlign = align)
        // Arabic: a point larger and its lines a little taller. Plex Sans Arabic at the Latin's size reads a size smaller
        // (its letters sit low in the line), and the marks over and under the letters need the room.
        val ar = if (arabic) 1 else 0
        val body = type.bodyLarge.copy(fontSize = ((if (large) 23 else if (wide) 18 else if (tiny) 16 else 17) + ar).sp,
            lineHeight = ((if (large) 34 else if (wide) 28 else if (tiny) 24 else 26) + 2 * ar).sp,
            lineBreak = LineBreak.Paragraph.copy(strategy = LineBreak.Strategy.Balanced), textAlign = align)
        val hint = type.bodyMedium.copy(fontSize = ((if (large) 19 else 15) + ar).sp, lineHeight = ((if (large) 27 else 22) + 2 * ar).sp, textAlign = align)
        val label = type.titleMedium.copy(fontSize = (if (large) 20.sp else 17.sp) * grown(1.3f), textAlign = TextAlign.Center)
        val card = hint.copy(textAlign = TextAlign.Start)
        // (The sign grows with the text, up to half as large again, so it still reads as the words' own at 200 %.)
        val cardIcon = (if (large) 26.dp else 22.dp) * density.fontScale.coerceIn(1f, 1.5f)
        val button = if (large) 64.dp else if (compact) 52.dp else 56.dp
        val foot = if (compact) 8.dp else 12.dp
        val column = if (row) 320.dp else if (large) 600.dp else if (wide) 480.dp else 520.dp
        val buttons = button + 4.dp + Spec.Second
        val disc = if (large) 100.dp else if (compact) 64.dp else 76.dp
        with(density) {
            val wordsWidth = if (row) minOf(width - Spec.Side * 2, 880.dp) - 32.dp - column else minOf(width - Spec.Side * 2, column)
            val px = wordsWidth.roundToPx().coerceAtLeast(1)
            fun high(text: String, style: TextStyle, w: Int) = measurer.measure(text, style, constraints = Constraints(maxWidth = w.coerceAtLeast(1))).size.height
            // (The alarm volume's note in the Adhan's words too: its plate is as tall as its words or its button.)
            val action = measurer.measure(turnUp, label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width + 24.dp.roundToPx()
            val beside = px - (14 + 12 + 4 + 4).dp.roundToPx() - cardIcon.roundToPx() - action
            // (Where the words beside "Turn up" would take four lines or more, large text on a phone, "Turn up" goes
            // under them: a narrow column of one or two words a line read badly.)
            val cardStacked = measurer.measure(warning, card, constraints = Constraints(maxWidth = beside.coerceAtLeast(1))).lineCount >= 4
            val note = (if (cardStacked) high(warning, card, px - (14 + 12 + 14).dp.roundToPx() - cardIcon.roundToPx()) + 8.dp.roundToPx() + Spec.Second.roundToPx() + 8.dp.roundToPx()
                else maxOf(high(warning, card, beside) + 16.dp.roundToPx(), Spec.Second.roundToPx())) + 8.dp.roundToPx()
            val words = maxOf(titles.indices.maxOf { i -> high(titles[i], title, px) + high(bodies[i], if (i == COVER) hint else body, px) }, high(titles[ADHAN], title, px) + note).toDp() + WordsGap
            // The land between the horizon and the words (the night's part of the Sun's path is drawn on it). (26 December 2026:
            // 14 dp more on a phone on its side, 12 on a tablet, where the constant curve's Fajr and Isha stood on its edge:
            // taken from the sky, so that the words stay where they are.)
            val more = if (row) 14.dp else if (large) 12.dp else 0.dp
            val land = (if (row) 40.dp else if (tiny || density.fontScale > 1.15f) 56.dp else 72.dp) + more
            // From the foot: the nav bar, the buttons, a breath, the words, a little air, and the land.
            val horizon = if (row) (height - (bottom + foot + maxOf(buttons, words + 8.dp)) - land).coerceIn(height * 0.36f - more, height * 0.52f - more)
                else (height - (bottom + foot + buttons + (if (large) Spec.GroupGapLarge else if (wide) Spec.GroupGap else Spec.Breath + 16.dp) + words + 12.dp) - land).coerceIn(height * 0.26f - more, height * (if (wide) 0.54f else 0.53f) - more)
            val archMost = minOf(if (large) 260.dp else if (wide) 220.dp else 172.dp, width * 0.40f)
            val stackedHeight = if (large) 172.dp else if (wide) 148.dp else 136.dp
            val archUnderStack = horizon - top - stackedHeight - 56.dp
            val brandStacked = !row && archUnderStack >= archMost * 0.7f
            // (Never so high that Fajr's and Isha's marks, as deep under the horizon as the arch asks, leave the land.)
            val archInLand = (land - 2.dp - WELCOME_DISC_DP.dp) / WelcomeDay.marksDeep - WELCOME_DISC_DP.dp
            val arch = (if (row) horizon - top - 20.dp else if (brandStacked) archUnderStack else horizon - top - 92.dp).coerceIn(64.dp, minOf(archMost, archInLand))
            val arcTop = horizon - arch
            val room = arcTop - top
            val brandHeight = if (brandStacked) stackedHeight else 44.dp
            val headerStacked = !row && room >= 104.dp
            val headerHeight = if (!headerStacked) 36.dp else if (large) 100.dp else 82.dp
            val skyHeight = horizon + land + 8.dp
            val wordsHeight = height - horizon - land
            Spec(row, compact, wide, large, skyHeight, stageLayout(arcTop / skyHeight, horizon / skyHeight, (horizon + land * 0.74f) / skyHeight),
                brandTop = if (row) top + 8.dp else top + ((room - brandHeight) / 2).coerceAtLeast(6.dp),
                headerTop = if (row) top + 10.dp else top + ((room - headerHeight) / 2).coerceAtLeast(6.dp),
                slot = arcTop + arch * 0.58f, discSize = minOf(disc, arch * 0.56f).coerceAtLeast(48.dp), brandStacked = brandStacked, headerStacked = headerStacked,
                wordsHeight = wordsHeight, wordsTop = if (row || wide) 0.dp else ((wordsHeight - bottom - foot - buttons - Spec.Breath - words) / 2).coerceIn(6.dp, 44.dp), wordsMin = words,
                column = column, button = button, foot = foot, title = title, body = body, hint = hint, label = label, card = card, cardIcon = cardIcon, cardStacked = cardStacked)
        }
    }
}

private val WordsGap = 10.dp

/**
 * The words of one moment: what it is for in a few large words, and one quiet line. Scrolling, with their last lines
 * fading, when they do not fit (a small screen with large text: the buttons stay where they are).
 */
@Composable
private fun WordsBlock(title: String, body: String, spec: Spec, quietBody: Boolean, bodyShown: () -> Float, enter: () -> Float, warning: (@Composable () -> Unit)? = null) {
    val c = NoorTheme.colors
    val scroll = rememberScrollState()
    val shown by animateFloatAsState(bodyShown(), if (LocalAmbientMotion.current) tween(NoorMotion.Entrance) else snap(), label = "hint")
    Column(
        if (spec.row) Modifier.fillMaxWidth().fadedEdges(scroll).verticalScroll(scroll)
        else Modifier.fillMaxWidth().fadedEdges(scroll).verticalScroll(scroll).padding(start = Spec.Side, end = Spec.Side, top = spec.wordsTop).wrapContentWidth().widthIn(max = spec.column),
        horizontalAlignment = if (spec.row) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        // (A moment of its own to TalkBack too: its title is said when it comes.)
        Ink(title, style = spec.title, color = c.textPrimary, modifier = Modifier.arrives(enter, 3, 5).semantics { heading(); paneTitle = title })
        Spacer(Modifier.height(WordsGap))
        // (Changes on whether there is a note, not on each new copy of it; the note last shown stays while it fades.)
        val held = remember { arrayOfNulls<@Composable () -> Unit>(1) }
        if (warning != null) held[0] = warning
        Label(warning != null, LocalAmbientMotion.current) { on ->
            if (on) held[0]?.invoke()
            else Ink(body, style = if (quietBody) spec.hint else spec.body, color = if (quietBody) c.textMuted else c.textSecondary,
                modifier = Modifier.graphicsLayer { alpha = shown * part(enter(), 4, 5) })
        }
    }
}

/**
 * (0.33 review) The alarm volume is at nothing, so the Adhan would be silent: said on a plate of its own in the
 * moment's words, with its sign, and "Turn up" beside it ([Listening.turnUp]: Android's own volume panel comes up).
 */
@Composable
private fun VolumeCard(text: String, action: String, spec: Spec, onTurnUp: () -> Unit) {
    val c = NoorTheme.colors
    val plate = Modifier.widthIn(max = spec.column).clip(CardShape).background(c.surfaceRaised).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite }.testTag(WELCOME_VOLUME)
    val sign: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Rounded.VolumeOff, null, tint = c.warning, modifier = Modifier.size(spec.cardIcon)) }
    val button: @Composable (Modifier) -> Unit = { m ->
        TextButton(onClick = withTick(onTurnUp), modifier = m.heightIn(min = Spec.Second), shape = ButtonShape) {
            Ink(action, style = spec.label.copy(fontWeight = FontWeight.SemiBold), color = c.goldText, maxLines = 1)
        }
    }
    // (Large text: the words take the plate's width, and "Turn up" stands under them at the end where reading ends.)
    if (spec.cardStacked) Column(plate) {
        // (The sign by the first line, on its middle.)
        val first = with(LocalDensity.current) { ((spec.card.lineHeight.toDp() - spec.cardIcon) / 2).coerceAtLeast(0.dp) }
        Row(Modifier.padding(top = 8.dp, end = 10.dp)) {
            Box(Modifier.padding(top = first)) { sign() }
            Spacer(Modifier.width(12.dp))
            Ink(text, style = spec.card, color = c.textPrimary)
        }
        button(Modifier.align(Alignment.End))
    } else Row(plate, verticalAlignment = Alignment.CenterVertically) {
        sign()
        Spacer(Modifier.width(12.dp))
        Ink(text, style = spec.card, color = c.textPrimary, modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp))
        Spacer(Modifier.width(4.dp))
        button(Modifier)
    }
}

private val CardShape = RoundedCornerShape(18.dp)

/** Where there is more to scroll to, the words fade away over the last lines, so that words cut between two lines do not look whole. */
private fun Modifier.fadedEdges(scroll: ScrollState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (scroll.canScrollBackward) {
            val e = 20.dp.toPx()
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = e), size = Size(size.width, e), blendMode = BlendMode.DstIn)
        }
        if (scroll.canScrollForward) {
            val e = 40.dp.toPx()
            drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - e, endY = size.height), Offset(0f, size.height - e), Size(size.width, e), blendMode = BlendMode.DstIn)
        }
    }

/**
 * Minhad's mark and its name, at the top of the cover's sky. On a first start the mark is drawn where the launch
 * screen drew it (behind the launch screen's dissolving veil, so nothing jumps) and settles from there into its
 * place: [carry] 0 → 1. A short screen has them side by side.
 */
@Composable
private fun Brand(spec: Spec, carry: () -> Float, enter: () -> Float, modifier: Modifier = Modifier) {
    // Wordmark: منهاد in Kufi is Minhad's logo (shown in both languages, like the icon); the Latin name beneath only in English.
    val name = MaterialTheme.typography.displayMedium.copy(fontFamily = Kufi, lineBreak = com.noor.app.ui.theme.KufiBreak, fontSize = (if (!spec.brandStacked) 30.sp else if (spec.large) 56.sp else if (spec.wide) 48.sp else 44.sp) * limitedGrowth(1f), fontWeight = FontWeight.Normal, shadow = SkyShade)
    if (!spec.brandStacked) Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LaunchMark(30.dp, carry)
        Spacer(Modifier.width(8.dp))
        Ink("منهاد", style = name, color = Sky.GoldOnSky, modifier = Modifier.arrives(enter, 0, 5))
    } else Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LaunchMark(if (spec.large) 68.dp else if (spec.wide) 60.dp else 54.dp, carry)
        Ink("منهاد", style = name, color = Sky.GoldOnSky, modifier = Modifier.arrives(enter, 0, 5))
        if (!isArabicUi()) Ink("MINHAD", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = (if (spec.large) 7.sp else 6.sp) * limitedGrowth(1f), fontSize = (if (spec.large) 13.sp else 11.sp) * limitedGrowth(1f), shadow = SkyShade), color = Sky.OnSky,
            modifier = Modifier.padding(start = 6.dp).arrives(enter, 0, 5))
    }
}

@Composable
private fun LaunchMark(crescent: Dp, carry: () -> Float) {
    val opening = LocalOpening.current
    val view = LocalView.current
    val mark = painterResource(R.drawable.ic_splash_mark)
    val field = crescent * (Mark.FIELD / (2f * Mark.R))
    var at by remember { mutableStateOf(Offset.Unspecified) }
    Canvas(Modifier.size(field * Mark.BOX).onGloballyPositioned { at = it.positionInWindow() + Offset(it.size.width / 2f, it.size.height / 2f) }.clearAndSetSemantics { }) {
        val p = carry()
        val mine = field.toPx()
        if (p >= 1f || !at.isSpecified) { drawMark(mark, mine, center); return@Canvas }
        // The launch screen's mark: its whole field in the launch icon's box (the middle of the window when unknown).
        val launch = opening.mark
        val theirs = launch?.width ?: 288.dp.toPx()
        val left = launch?.left ?: ((view.rootView.width - theirs) / 2f)
        val top = launch?.top ?: ((view.rootView.height - theirs) / 2f)
        val from = center + (Offset(left + theirs * Mark.CX / Mark.FIELD, top + theirs * Mark.CY / Mark.FIELD) - at)
        drawMark(mark, lerp(theirs, mine, p), lerp(from, center, p))
    }
}

/**
 * (0.33 review) Holds [content] beside the Sun ([SunTag]): it follows the Sun as the day passes and under the finger.
 * The place is set in the layer at each frame (read while placing, so nothing is composed or measured again).
 */
@Composable
private fun BesideSun(clock: DayClock, spec: Spec, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cache = remember { arrayOfNulls<Any>(3) }
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        val p = measurables.first().measure(Constraints())
        val w = constraints.maxWidth; val h = constraints.maxHeight
        // (The geometry once per size of the sky.)
        val g = (cache[2] as? SkyGeometry)?.takeIf { cache[0] == w && cache[1] == h }
            ?: welcomeGeometry(spec.scene, w.toFloat(), h.toFloat(), WELCOME_DISC_DP.dp.toPx()).also { cache[0] = w; cache[1] = h; cache[2] = it }
        val slot = Offset(w / 2f, spec.slot.toPx())
        val dp = density
        layout(w, h) {
            p.placeWithLayer(0, 0) {
                val c = SunTag.centre(g, clock.shown, p.width.toFloat(), p.height.toFloat(), slot, dp)
                translationX = c.x - p.width / 2f; translationY = c.y - p.height / 2f
            }
        }
    }
}

/** Whose time it is at the moment the sky shows: the prayer's own small sky and its name, on glass beside the Sun. */
@Composable
private fun MomentTag(clock: DayClock, name: (Prayer) -> String, spec: Spec, modifier: Modifier = Modifier) {
    val prayer by remember(clock) { derivedStateOf { WelcomeDay.prayerAt(clock.shown) } }
    val ambient = LocalAmbientMotion.current
    Row(
        modifier.heightIn(min = if (spec.large) 42.dp else 36.dp).clip(CircleShape).background(TagGlass).glassEdge(CircleShape, GlassTop, GlassLow).padding(start = 6.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(prayer, ambient) { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkyDisc(p, if (spec.large) 28.dp else 24.dp)
                Spacer(Modifier.width(8.dp))
                Ink(name(p), style = MaterialTheme.typography.titleSmall.copy(fontSize = (if (spec.large) 18.sp else 15.sp) * limitedGrowth(1.3f), fontWeight = FontWeight.SemiBold), color = Sky.OnSky, maxLines = 1)
            }
        }
    }
}

/**
 * The place and its next prayer, written in the sky where the home screen writes them: the place on a capsule of
 * glass, the prayer and its time under it. While the place is being found, the capsule says so.
 */
@Composable
private fun PlaceHeader(found: PlaceFound?, spec: Spec, modifier: Modifier = Modifier) {
    val ambient = LocalAmbientMotion.current
    val finding = stringResource(R.string.welcome_finding)
    // (TalkBack hears the place and its next prayer as one sentence.)
    val said = found?.let { p -> if (p.prayer != null && p.time != null) stringResource(R.string.welcome_place_next, p.name, p.prayer, p.time.first + (p.time.second?.let { " $it" } ?: "")) else p.name } ?: finding
    val whole = found?.prayer != null && found.time != null
    val small = MaterialTheme.typography.titleSmall.copy(fontSize = (if (spec.large) 18.sp else 15.sp) * limitedGrowth(1.3f), fontWeight = FontWeight.SemiBold)
    Column(modifier.padding(horizontal = Spec.Side).testTag(WELCOME_PLACE).semantics(mergeDescendants = true) { contentDescription = said; liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.heightIn(min = if (spec.large) 42.dp else 36.dp).clip(CircleShape).background(SmokedGlass).glassEdge(CircleShape, GlassTop, GlassLow).padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(if (found?.fromPhone == false) Icons.Rounded.Place else Icons.Rounded.NearMe, null, tint = Sky.GoldOnSky, modifier = Modifier.size(if (spec.large) 19.dp else 16.dp))
            Spacer(Modifier.width(7.dp))
            Label(found?.name ?: finding, ambient) {
                // (Journeys, 25 December 2026) Alone on its capsule it has the sky's whole width: at 220 dp "Dubai
                // International Financial …" was cut on a phone with free sky on both sides of it.
                Ink(it, style = small, color = Sky.OnSky, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (spec.headerStacked) Modifier else Modifier.widthIn(max = 132.dp))
            }
            // (Where there is no room for a line under it, the prayer and its time follow the place on its capsule.)
            if (whole && !spec.headerStacked) {
                Ink("  ·  ", style = small, color = Sky.OnSkySecondary)
                Ink(found!!.prayer!!, style = small, color = Sky.OnSky, maxLines = 1)
                // (The AM/PM after a space, as the rest of the app writes a time ("3:09 م"), one that never breaks the
                // time from its marker.)
                Ink(" " + found.time!!.first + (found.time.second?.let { "\u00A0$it" } ?: ""), style = small.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"), color = Sky.OnSky, maxLines = 1)
            }
        }
        if (whole && spec.headerStacked) {
            Spacer(Modifier.height(10.dp))
            // (The prayer, a dot, its time, in the reading order of the language.)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val grow = limitedGrowth(1.2f) * (if (spec.large) 1.3f else 1f)
                val digits = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp * grow, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum", shadow = SkyShade)
                Ink(found!!.prayer!!, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp * grow, fontWeight = FontWeight.SemiBold, shadow = SkyShade), color = Sky.OnSky, maxLines = 1)
                Ink("  ·  ", style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp * grow, shadow = SkyShade), color = Sky.OnSky)
                Ink(found.time!!.first, style = digits, color = Sky.OnSky, maxLines = 1, modifier = Modifier.testTag(WELCOME_TIME))
                // The AM/PM one space after the time, the space of its own type, as the rest of the app writes a time
                // ("3:09 م", the home screen's list: " " + the marker). Here the space was written into the marker's own
                // text ("<space>م"), and in Arabic a space at the start of a right-to-left text was lost: "م3:09" (0.33
                // review). Now it is a space of its own between the two, in either reading order.
                val marker = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp * grow, fontWeight = FontWeight.SemiBold, shadow = SkyShade)
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val space = remember(marker, density) { with(density) { measurer.measure(" ", marker.copy(shadow = null)).size.width.toDp() } }
                found.time.second?.let { m ->
                    Spacer(Modifier.width(space))
                    Ink(m, style = marker, color = Sky.OnSky, modifier = Modifier.padding(top = 6.dp).testTag(WELCOME_MARKER))
                }
            }
        }
    }
}

/** What makes the preview's sound: the app's own alert player on a phone; a stand-in in tests, where nothing can be heard. */
internal interface Voice {
    /** Plays the asset [file] at [percent] of the alarm volume; [onEnd] when it has ended by itself. */
    fun play(file: String, percent: Int, onEnd: () -> Unit)
    fun stop()
}

@Volatile internal var voiceForTests: Voice? = null

private class PlayerVoice(app: android.content.Context) : Voice {
    private val player = AlertPlayer(app)
    // (It rises over a second, so it never starts at full voice, and is never longer than twenty seconds.)
    override fun play(file: String, percent: Int, onEnd: () -> Unit) = player.play(SoundSource.Asset(file), percent, gradualSeconds = 1, maxSeconds = 20) { onEnd() }
    override fun stop() = player.stop(notify = false)
}

/**
 * The Adhan's preview: the opening of the default voice (its first two takbirs, some fifteen seconds), through the
 * app's own alert player, so it sounds as the Adhan will. It never plays on after the moment is left or the app goes
 * to the background.
 */
@Stable
internal class Listening(private val app: android.content.Context) {
    private val voice: Voice by lazy { voiceForTests ?: PlayerVoice(app) }
    var playing by mutableStateOf(false)
        private set
    /** The length of what plays (ms). */
    var lengthMs by mutableFloatStateOf(0f)
        private set
    /** The alarm volume is at nothing: there is nothing to hear. */
    var silent by mutableStateOf(false)
        private set

    fun toggle() { if (playing) stop() else play() }

    private val audio get() = app.getSystemService(android.media.AudioManager::class.java)
    private fun alarmVolume(): Int = audio?.let { a -> runCatching { a.getStreamVolume(android.media.AudioManager.STREAM_ALARM) }.getOrNull() } ?: 1

    /**
     * (0.33 review) Looks at the alarm volume again: when the Adhan's moment comes, when Minhad comes back to the front
     * (the volume may have been changed meanwhile), and before playing. The Adhan rings on the alarm volume, so at
     * nothing it would be silent: the moment says so, with a way to turn it up.
     */
    fun recheck() { silent = alarmVolume() == 0 && !com.noor.alerts.AlertPlayer.ownVolume(app) }

    /**
     * "Turn up", the user's own tap: the alarm volume is set to six tenths of its range, with Android's own volume panel
     * shown (so it is seen, and can be set further), and the opening plays at it. Where Android does not let an app
     * change it (Do Not Disturb on some phones), Android's sound settings are opened instead. Returns whether it is up.
     */
    fun turnUp(): Boolean {
        val a = audio ?: return false
        runCatching {
            val most = a.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM)
            a.setStreamVolume(android.media.AudioManager.STREAM_ALARM, kotlin.math.round(most * 0.6f).toInt().coerceIn(1, most.coerceAtLeast(1)), android.media.AudioManager.FLAG_SHOW_UI)
        }
        recheck()
        if (silent) return false
        play()
        return true
    }

    fun play() {
        val audio = this.audio
        recheck()
        if (silent) return
        val entry = runCatching { SoundLibrary.get(app).byId(SoundIds.DEFAULT_ADHAN) }.getOrNull() ?: return
        val file = entry.shortFile ?: entry.file ?: return
        val seconds = (if (entry.shortFile != null) entry.shortSeconds else null) ?: minOf(entry.seconds, 20.0)
        // A phone set to silent or to vibrate still plays what a finger asked for, but softly.
        val quiet = audio != null && runCatching { audio.ringerMode }.getOrDefault(android.media.AudioManager.RINGER_MODE_NORMAL) != android.media.AudioManager.RINGER_MODE_NORMAL
        lengthMs = (seconds * 1000).toFloat()
        playing = true
        runCatching { voice.play(file, if (quiet) 35 else 70) { playing = false } }.onFailure { playing = false }
    }

    fun stop() {
        if (!playing) return
        playing = false
        runCatching { voice.stop() }
    }
}

/**
 * The round button that plays the Adhan's opening: a disc of glass with the sign to play (or to stop), its sound
 * going out in rings while it plays, and a line of gold round it for how far it has come.
 */
@Composable
private fun ListenButton(listen: Listening, breath: () -> Float, disc: Dp, modifier: Modifier = Modifier) {
    val ambient = LocalAmbientMotion.current
    val play = stringResource(R.string.welcome_listen); val stop = stringResource(R.string.welcome_stop)
    // How far the sound has come, 0..1: counted on the frame clock while it plays.
    val progress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(listen.playing) {
        progress.floatValue = 0f
        if (!listen.playing || !ambient) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (progress.floatValue < 1f) { val t = frameOfEndless() ?: break; progress.floatValue = ((t - start) / 1e6f / listen.lengthMs.coerceAtLeast(1f)).coerceIn(0f, 1f) }
    }
    val on by animateFloatAsState(if (listen.playing) 1f else 0f, if (ambient) spring(dampingRatio = 0.8f, stiffness = 300f) else snap(), label = "playing")
    val touch = remember { MutableInteractionSource() }
    Box(modifier.size(disc + ListenHalo * 2), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(disc + ListenHalo * 2).clearAndSetSemantics { }) {
            val r = disc.toPx() / 2f
            val t = breath()
            // The sound, going out: two rings, one after the other.
            if (on > 0.01f) for (i in 0..1) {
                val u = if (t < 0f) 0.35f + 0.4f * i else (t * 2f + i * 0.5f) % 1f
                drawCircle(Color.White.copy(alpha = 0.42f * on * (1f - u)), r + 6.dp.toPx() + 30.dp.toPx() * u, center, style = Stroke(1.5.dp.toPx()))
            }
            drawCircle(Color.White.copy(alpha = 0.10f), r + 7.dp.toPx(), center)
            if (on > 0.01f && progress.floatValue > 0f) drawArc(Sky.GoldOnSky.copy(alpha = on), -90f, 360f * progress.floatValue, false,
                Offset(center.x - r - 3.5.dp.toPx(), center.y - r - 3.5.dp.toPx()), Size(2 * r + 7.dp.toPx(), 2 * r + 7.dp.toPx()), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        Box(
            Modifier.size(disc).testTag(WELCOME_LISTEN).clip(CircleShape).background(SmokedGlass).glassEdge(CircleShape, Color.White.copy(alpha = 0.55f), GlassLow, 1.dp)
                .clickable(interactionSource = touch, indication = ripple(color = Color.White), role = Role.Button, onClick = withTick { listen.toggle() })
                .semantics { contentDescription = if (listen.playing) stop else play },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (listen.playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, tint = Sky.OnSky, modifier = Modifier.size(disc * 0.46f).offset(x = if (listen.playing) 0.dp else 1.5.dp))
        }
    }
}

private val ListenHalo = 36.dp

/** For tests: the welcome drawn without its words (what is left is what the words are read against). */
internal val LocalWelcomeBare = staticCompositionLocalOf { false }

/** The welcome's words: every one of them is written through here ([LocalWelcomeBare]). */
@Composable
private fun Ink(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE,
                overflow: TextOverflow = TextOverflow.Clip, textAlign: TextAlign? = null) =
    Text(text, modifier = if (LocalWelcomeBare.current) modifier.graphicsLayer { alpha = 0f } else modifier, color = color, style = style, maxLines = maxLines, overflow = overflow, textAlign = textAlign)

/** The main button: a capsule of gold that gives a little under the finger. */
@Composable
private fun GoldButton(text: String, ambient: Boolean, height: Dp, label: TextStyle, onClick: () -> Unit) {
    val c = NoorTheme.colors
    val touch = remember { MutableInteractionSource() }
    Button(
        onClick = withTick(onClick), interactionSource = touch, shape = ButtonShape, elevation = null,
        colors = ButtonDefaults.buttonColors(containerColor = c.goldFill, contentColor = c.onGold, disabledContainerColor = c.goldFill, disabledContentColor = c.onGold),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxWidth().pressScale(touch).heightIn(min = height),
    ) { Label(text, ambient) { Ink(it, style = label.copy(fontWeight = FontWeight.SemiBold, fontSize = label.fontSize * (18f / 17f))) } }
}

/** Words that change in place: the new ones come as the old ones go (at once without ambient motion). */
@Composable
private fun <T> Label(value: T, ambient: Boolean, content: @Composable (T) -> Unit) {
    // (Never clipped while the size changes: the new words are drawn whole from their first frame, never cut by the
    // old words' box, "Jse my locatior" in the first renders.)
    if (ambient) AnimatedContent(value, transitionSpec = { (fadeIn(tween(NoorMotion.Standard, delayMillis = 70)) togetherWith fadeOut(tween(NoorMotion.Quick))).using(SizeTransform(clip = false)) },
        contentAlignment = Alignment.Center, label = "label") { content(it) }
    else content(value)
}
