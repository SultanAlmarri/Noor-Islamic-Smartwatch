package com.noor.app.ui.today

import androidx.compose.animation.AnimatedContent
import com.noor.app.ui.components.uiWords
import java.time.temporal.ChronoUnit
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.draw.shadow
import com.noor.app.ui.opening.LocalOpening
import com.noor.app.ui.opening.Opening
import com.noor.app.ui.opening.arrives
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import com.noor.app.ui.components.findActivity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag as semanticsTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.gestures.detectTapGestures
import com.noor.app.sky.Biome
import com.noor.app.sky.RealSky
import com.noor.app.sky.RealSkyBridge
import com.noor.app.sky.RealSkyLayer
import com.noor.app.sky.RealSkySetup
import com.noor.app.R
import com.noor.app.data.ResolvedDay
import com.noor.app.data.ResolvedPlace
import com.noor.app.ui.components.NoorMotion
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.theme.Kufi
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.theme.tight
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.PrayerDay
import com.noor.prayer.astro.SunPath
import com.noor.prayer.authority.SourceKind
import com.noor.prayer.geo.Flags
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

@Composable
fun TodayScreen(contentPadding: PaddingValues, onOpenLocation: () -> Unit, onOpenSource: () -> Unit, vm: TodayViewModel = viewModel(), onOpenPrayer: (Prayer) -> Unit = {},
                onOpenTimetable: ((com.noor.app.ui.timetable.TableMonth) -> Unit)? = null, onOpenDua: (() -> Unit)? = null) {
    val uiState = vm.ui.collectAsStateWithLifecycle()
    val ui = uiState.value
    // (0.22) Each time the app comes back to the front, not only when the home screen is first composed: until 0.22 an
    // app left in the background (Android keeps it for hours) came back with the place where it was opened first, the
    // name and the times of where the user had been, until it was closed or the background updates' six hours.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.refreshTimetables(); vm.refreshIfStale(); vm.resumedForLocate(); vm.checkAlerts(); onPauseOrDispose { } }
    val locate = rememberLocate(vm, onOpenLocation)
    val notifications = com.noor.app.ui.components.rememberNotificationRequest { vm.checkAlerts() }
    val u = ui ?: return Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = NoorTheme.colors.gold, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
    }
    // (0.18.2) The clock ticks every second, the rest of the home screen changes once a minute at most: the screen is
    // given the same state all minute (the moment to the minute; the countdown, the gold line and "in 2 h 5 min" read
    // the clock themselves), so that only they are worked out again each second. Until 0.18.1 every part of the
    // screen, the sky header and the three pages of times among them, was composed anew every second.
    // (0.33) The clock is the screen's own state, read where the seconds are counted. Until 0.32 it was a second state
    // written here, while this was being composed: what had read it (the countdown, the next prayer's "in 2 h 5 min")
    // was composed for the new second and then, the write being noticed only once the composition was done, composed
    // a second time in the next frame, every second.
    val clock = remember(uiState) { { uiState.value?.now ?: java.time.Instant.now() } }
    val minuteState = u.copy(now = u.now.truncatedTo(ChronoUnit.MINUTES), state = u.state?.copy(untilNext = java.time.Duration.ZERO, progress = 0f))
    val held = remember { arrayOfNulls<TodayUi>(1) }
    if (held[0] != minuteState) held[0] = minuteState
    val m = held[0]!!
    // Back from the background, the view model first hands over the state it held when the app went away, until its
    // fresh one is ready (a frame or two; longer over midnight, when the new day is worked out): a moment on show is
    // this moment's when it is the clock's minute or the one before.
    val fresh = remember { { t: java.time.Instant -> !t.isBefore(HomeClock.now().minusSeconds(120)) } }
    val bell = rememberBellCycle()
    // (0.34) The place's locate button asks for the permission when it is missing, at the moment its reason is plain.
    LaunchedEffect(vm) { vm.askLocation.collect { locate.ask() } }
    TodayContent(m, contentPadding, dayFor = { vm.day(m, it) }, onRefresh = locate.tap, onLocateTurnOn = locate.turnOn, onOpenLocation = onOpenLocation, onOpenSource = onOpenSource, onOpenPrayer = onOpenPrayer, onScrubbed = vm::scrubLearned,
        onToggleAlert = { p, _ ->
            // (The first alert turned on asks for Android's notification permission, at the moment its reason is plain.)
            if (!m.settings.alerts.enabled && android.os.Build.VERSION.SDK_INT >= 33) notifications()
            bell(p, m.settings.alerts)
        }, onAskNotifications = notifications, onUsePhone = { vm.usePhone(); if (m.readiness.canRequestNotifications) notifications() }, clock = clock, fresh = fresh, onOpenTimetable = onOpenTimetable, onOpenDua = onOpenDua)
}

/** (0.34) What the locate button does: [tap] it; [ask] for the permission; [turnOn] the phone's location. */
internal class LocateActions(val tap: () -> Unit, val ask: () -> Unit, val turnOn: () -> Unit)

/**
 * (0.36) Gives the sky the real weather of [today] out of [forecast] (none: the switch is off, or no forecast yet).
 * (25 December 2026) Before the sky is drawn, not in an effect after it: at midnight the new day's first picture had no
 * real weather yet, and an overcast or rainy sky was a clear one of the app's own for a frame. SkyFollowsTheWeatherTest.
 */
@Composable
internal fun SkyFollowsTheWeather(forecast: com.noor.app.weather.Forecast?, today: LocalDate, zone: java.time.ZoneId) {
    remember(forecast, today, zone) {
        val sky = com.noor.app.sky.Observed.today
        sky.value = forecast?.let {
            val start = today.atStartOfDay(zone).toInstant(); val end = today.plusDays(1).atStartOfDay(zone).toInstant()
            val nowH = (java.time.Instant.now().epochSecond - start.epochSecond) / 3600f
            com.noor.app.sky.Observed.of(it, start, end)?.keeping(sky.value, nowH + 1.5f)
        }
        today
    }
}

/**
 * (0.34) The locate button's touch: with the location permission, the search ([TodayViewModel.relocate]); without it,
 * Android's own dialog (precise and approximate together, as the location page asks). Refused: the answer says the
 * place on show stays; refused for good (Android no longer shows its dialog): Minhad's location page, where a city can
 * be chosen by hand. Allowed: the search at once.
 */
@Composable
internal fun rememberLocate(vm: TodayViewModel, onOpenLocation: () -> Unit): LocateActions {
    val context = androidx.compose.ui.platform.LocalContext.current
    val open by androidx.compose.runtime.rememberUpdatedState(onOpenLocation)
    val refusal = com.noor.app.ui.components.rememberRefusal(android.Manifest.permission.ACCESS_COARSE_LOCATION)
    val permission = com.noor.app.ui.components.rememberSingleLauncher(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) vm.relocate()
        else if (refusal.forGood()) open() else vm.locateRefused(vm.ui.value?.place)
    }
    return remember(vm, permission, refusal) {
        val ask = { refusal.asking(); permission.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }
        LocateActions(
            tap = { if (vm.locatePermitted()) vm.relocate() else ask() },
            ask = ask,
            turnOn = {
                vm.awaitLocationSettings()
                // (From the activity where there is one; otherwise as a new task, which Android requires.)
                val from = context.findActivity() ?: context
                fun go(i: android.content.Intent) = from.startActivity(if (from is android.app.Activity) i else i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                runCatching { go(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    .onFailure { runCatching { go(com.noor.app.ui.components.appDetailsSettings(context)) } }
            },
        )
    }
}

/**
 * 0.27: a prayer's bell on the home screen goes round Sound → Notification → Silent → Sound (the owner, 28 November
 * 2026: "turn on the sound or press it again for the notification and press it again for silent";
 * [com.noor.prayer.alerts.AlertSettings.bellNext]). The change is saved in the app's scope, as any setting is.
 * (0.35) Its row itself says what it is now ([TimelineRow]'s answer); until 0.34 an Android toast at the screen's foot
 * did, over the times.
 */
@Composable
private fun rememberBellCycle(): (Prayer, com.noor.prayer.alerts.AlertSettings) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val container = (context.applicationContext as com.noor.app.NoorApplication).container
    return remember(container) {
        { p, _ -> container.scope.launch { container.settings.updateAlerts { it.bellNext(p) } } }
    }
}

/**
 * How the home screen shares its height (0.9.2): the day's six times always fit above the tab bar without scrolling
 * (at the default text size), and the sky takes whatever height is left, within limits. Tests render it on small,
 * common and large phones and fail if any prayer is cut off.
 *
 * (0.21) With larger text the rows grow with it ([textScale], the phone's font size): the sky gives them the room, so
 * the day still fits above the tab bar (and the tester's banner) where it can; until then Isha went under them.
 */
// (0.33: a data class. The home screen works its layout out again whenever it is composed; the same measures in a new
// object looked like a change to every list of times it was handed to, and all three were composed again.)
internal data class HomeLayout(val heroHeight: Dp, val rowHeight: Dp, val shuruqHeight: Dp, val compact: Boolean, val columns: Int = 1) {
    companion object {
        private val GAP = 10.dp
        /** From this width the day's times stand in two columns (0.25). */
        val TWO_COLUMNS_FROM = 600.dp
        /**
         * (0.25) [width]: on a wide screen (a folding phone opened out, a tablet, a phone on its side) the day's times
         * stand in two columns of three (Fajr, Shuruq, Dhuhr | Asr, Maghrib, Isha), so the sky keeps its height: in one
         * column the opened Galaxy Fold left the sky so little that the Sun's path lay flat and ran through the
         * countdown's caption.
         */
        fun of(viewport: Dp, top: Dp, bottom: Dp, textScale: Float = 1f, width: Dp = 0.dp): HomeLayout {
            val two = width >= TWO_COLUMNS_FROM
            // (In two columns Shuruq's row is as tall as the others, so the rows of the two columns line up.)
            fun make(hero: Dp, row: Dp, sh: Dp, compact: Boolean) = HomeLayout(hero, row, if (two) row else sh, compact, if (two) 2 else 1)
            if (viewport == Dp.Infinity || viewport <= 0.dp) return make(top + 330.dp, 54.dp, 44.dp, false)
            // (Rows grow less than their text: only the lines of text grow, not the discs or the spacing.)
            val k = 1f + 0.4f * (textScale.coerceIn(1f, 2f) - 1f)
            fun hero(date: Dp, row: Dp, sh: Dp) = viewport - ((date + if (two) row * 3 else row * 5 + sh) * k + GAP + bottom)
            val regular = hero(58.dp, 54.dp, 44.dp)
            // (A wide screen has the room for a taller sky, there the path is as wide as the screen; but the sky is not
            // more than about half the page, or the times look pushed off it.)
            val cap = if (two) minOf(top + 520.dp, viewport * 0.54f) else top + 430.dp
            // (0.25) The roomy rows only where they leave the sky its height (a sky of 300 dp under the status bar):
            // until 0.24 a 360 x 780 dp phone, the commonest size there is, kept them and a sky of 258 dp, in which the
            // Sun's arch was 30 dp high and ran through the countdown's caption.
            if (regular >= top + 300.dp) return make(regular.coerceAtMost(cap), 54.dp, 44.dp, false)
            val compact = hero(56.dp, 48.dp, 38.dp)
            if (compact >= top + 214.dp) return make(compact, 48.dp, 38.dp, true)
            // Very short screens: slimmer rows, and the sky header puts the name and the countdown side by side.
            return make(hero(52.dp, 44.dp, 34.dp).coerceAtLeast(top + 150.dp), 44.dp, 34.dp, true)
        }
    }
}

/**
 * (22 December 2026) Room for the Sun's arch: the header's words raised into the empty band under a tall status bar (up
 * to 16 dp, never nearer than 30 dp to the screen's top), the horizon lowered (18 dp in a roomy sky, 10 in a compact one;
 * the land under it stays over 60 dp, and 40 in a compact one). On a 411 x 914 dp phone the arch was 28 dp high, and
 * the Sun's foot had to be bent to clear the land (the lead, 22 December: "it reads as a bent wire").
 * [textUp] and [horizonDown], when set, replace the rule (design sheets).
 */
internal object HeroTuning {
    var textUp: Dp? by androidx.compose.runtime.mutableStateOf(null)
    var horizonDown: Dp? by androidx.compose.runtime.mutableStateOf(null)
    fun up(top: Dp): Dp = textUp ?: minOf(16.dp, (top - 30.dp).coerceAtLeast(0.dp))
}

/** Where the weather's words begin in the header (under the place's line, as tall as it is there: [HeroGeometry.slimPlace]). */
internal fun wxWordsTop(top: Dp, heroHeight: Dp): Dp = top + 6.dp - HeroTuning.up(top) + (if (HeroGeometry(top, heroHeight).slimPlace) 40.dp else 48.dp)

/** (25 December 2026) The weather's words over the sky, the land's foot under them and the first card below. */
internal object WxMelt {
    /**
     * The height the words have at least before the first card begins, whatever the screen: with 4 dp of air, what the tallest
     * of the 11 languages needs (Bengali: 159 dp, 166 at the header's largest text, 1.15; the others 152 and 159).
     */
    fun words(fontScale: Float): Dp = maxOf(164.dp, 156.dp * fontScale.coerceIn(1f, 1.15f))
    /** How tall the land's melt into the weather's colours is: over the land and under the words. */
    val MELT = 48.dp
    /** How far under the header's foot the weather's ground goes on: past the top of the cards, on the shortest screen too. */
    val UNDER = 100.dp
    /** ... and while the cards are still coming in: down the whole page, of any screen (it ended in an edge across the times). */
    val PAGE = 2000.dp
    /** The cards' column begins this much over its first card. */
    val CARD = 22.dp
    /**
     * How far the cards' column rises over the header's foot: to 40.5% of the [screen] less the [melt], as Samsung's stands
     * (measured), or less where the words, from [wordsTop] down, need the room: on a 360 x 640 dp screen the first card
     * began 132 dp under their top, and the high, the low and "Feels like" were not there at all.
     */
    fun lift(heroHeight: Dp, screen: Dp, wordsTop: Dp, melt: Dp, fontScale: Float): Dp =
        minOf((heroHeight + 10.dp - screen * 0.405f).coerceAtLeast(0.dp) + melt, heroHeight + CARD - wordsTop - words(fontScale))
}

/**
 * (25 December 2026) How much height the weather's words have: from the top of their box to the top of the first card, at least
 * [WxMelt.words], on every sky. Nothing is laid over them there. Null: not in the home header.
 */
internal val LocalWxMeltTop = androidx.compose.runtime.compositionLocalOf<Dp?> { null }

/** Where things sit in the sky header, from its height (including the status bar): text on top, then the arc, then land. */
internal class HeroGeometry(top: Dp, height: Dp) {
    private val inner = height - top
    /** Short headers put the prayer's name and the countdown side by side. */
    val sideBySide: Boolean = inner < 230.dp
    /** Below this height the place pill shows the place on one line, without "Chosen city" under it. */
    val slimPlace: Boolean = inner < 300.dp
    val countdownMax: Float = when { sideBySide -> 40f; inner >= 340.dp -> 72f; inner >= 300.dp -> 60f; else -> 50f }
    val titleSize: Float = when { sideBySide -> 22f; inner >= 300.dp -> 28f; else -> 25f }
    private val place: Dp = if (slimPlace) 40.dp else 48.dp
    /** First estimate of where the text ends; replaced by the measured bottom once laid out. */
    val textBottom: Dp = top + 6.dp - HeroTuning.up(top) + place + 2.dp + if (sideBySide) 54.dp else (titleSize * 1.4f).dp + (countdownMax * 1.2f).dp + 16.dp
    val landDepth: Dp = when { sideBySide -> 50.dp; inner >= 300.dp -> 82.dp - (HeroTuning.horizonDown ?: 18.dp); else -> 58.dp - (HeroTuning.horizonDown?.let { it * 10f / 18f } ?: 10.dp) }
    /**
     * (0.25) The line under the countdown that says what it counts ("since Asr began") only where the sky has the
     * height for it and for the Sun's arch: in a short sky the arch ran through it. The sign says it too (− until,
     * + since), as on the watch and in the notification, which have no such line.
     */
    val caption: Boolean = inner >= 320.dp
    /** (0.25) The hint's capsule sits lower in a short sky, clear of the horizon and of the path's ends. */
    val hintBottom: Dp = if (inner >= 320.dp) 18.dp else 5.dp
    val horizon: Dp = height - landDepth
    val ground: Dp = height - 6.dp
    /**
     * (22 December 2026) The horizon under text that ends at [textBottom]: where the arch would be under [ARCH_MIN] (a
     * 360 x 840 dp phone, the owner's Samsung's shape, with its 72 sp countdown: 48 dp), lowered by up to 8 dp more, the
     * land under it no less than 56 dp. Not in a compact sky, which keeps its own.
     */
    fun horizonFor(textBottom: Dp): Dp {
        if (sideBySide || inner < 300.dp) return horizon
        return horizon + (ARCH_MIN - (horizon - textBottom - 16.dp)).coerceIn(0.dp, 8.dp)
    }
    /**
     * The noon Sun sits a little below the text, never behind it, while leaving the arc some height: 16 dp under the
     * text, or down to 12 where the arch would still be under [ARCH_MIN] (the disc, at most 6 dp across its middle,
     * still clear of the letters).
     */
    fun arcTop(textBottom: Dp, horizon: Dp = this.horizon): Dp {
        val gap = (16.dp - (ARCH_MIN - (horizon - textBottom - 16.dp)).coerceAtLeast(0.dp)).coerceAtLeast(12.dp)
        return minOf(textBottom + gap, horizon - 28.dp)
    }
    private companion object { val ARCH_MIN = 60.dp }

}

/** (0.18) Reads the moment shown in a scope of its own, so only [content] is composed again as it moves. */
@Composable
private fun AtMoment(shown: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, content: @Composable (Double) -> Unit) {
    content(shown.value.toDouble())
}

/** The whole Today screen for a given state; stateless so previews and tests can render any date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayContent(
    u: TodayUi,
    contentPadding: PaddingValues,
    dayFor: (LocalDate) -> ResolvedDay?,
    onRefresh: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenSource: () -> Unit,
    initialDate: LocalDate? = null,
    calendarOpenInitially: Boolean = false,
    /** For previews and tests: show the sky as if the Sun had been drawn to this fraction of the day. */
    previewScrub: Double? = null,
    /** For previews and tests: the moment in the sky's ambient cycle (0–1) to show when animations are off. */
    previewSkyTime: Float? = null,
    /** A prayer's row was touched (0.14): its alert opens. */
    onOpenPrayer: (Prayer) -> Unit = {},
    /** The sky was drawn along for the first time (0.15): its hint is no longer needed. */
    onScrubbed: () -> Unit = {},
    /** A prayer's bell was touched (0.15): its alert on or off. */
    onToggleAlert: (Prayer, Boolean) -> Unit = { _, _ -> },
    /** (25 December 2026) The bell of an alert Android stops was touched: ask for the notifications it needs. */
    onAskNotifications: () -> Unit = {},
    /** (25 December 2026) The bell of an alert no watch will ring was touched: this phone alerts instead. */
    onUsePhone: () -> Unit = {},
    /** (0.18.2) The moment to the second, for what counts seconds; [u]'s moment may be to the minute. */
    clock: () -> java.time.Instant = { u.now },
    /** Whether a moment on show is this moment (false for the old state shown a frame or two after a return, see [TodayScreen]). */
    fresh: (java.time.Instant) -> Boolean = { true },
    /** The date sheet's button for the month's timetable (ui/timetable); null: the sheet has no such button. */
    onOpenTimetable: ((com.noor.app.ui.timetable.TableMonth) -> Unit)? = null,
    /** (0.27) The page of the times of du'a (ui/dua): from the sky's sign (0.30: always there; no longer the date sheet). */
    onOpenDua: (() -> Unit)? = {},
    /** For tests: an Islamic day's sheet open, or the coming great days. */
    daySheetInitially: com.noor.prayer.calendar.IslamicEvent? = null,
    comingOpenInitially: Boolean = false,
    /** (0.34) The locate button's answer "Location is off": its "Turn on" (the phone's location settings). */
    onLocateTurnOn: () -> Unit = {},
) {
    val ar = isArabicUi()
    // (Kept between the screen's once-a-second updates: a new formatter each second made every row of the day's
    // times, the date bar and the place look changed, so all of them were worked out again each second. 0.14.)
    val uiw = uiWords()
    val f = remember(ar, uiw, u.settings.numerals, u.settings.timeFormat) { Formatter(ar, u.settings.numerals, u.settings.timeFormat, uiw) }
    val today = u.today
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val scroll = rememberScrollState()
    val top = contentPadding.calculateTopPadding()

    if (today == null || u.state == null || u.place == null) {
        NoLocation(top, contentPadding.calculateBottomPadding(), onOpenLocation)
        return
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val home = HomeLayout.of(maxHeight, top, contentPadding.calculateBottomPadding(), LocalDensity.current.fontScale, maxWidth)
    val pageHeight = maxHeight
    // The real sky (0.10): the whole screen is the window. The scene is drawn behind everything by its own renderer;
    // the day's times lie on frosted glass over its lower part. Where it cannot run, the 0.9 sky fills the header.
    val skyContext = androidx.compose.ui.platform.LocalContext.current
    // (0.19) The graphics level: High the real sky (where it can run; otherwise Medium), Medium the 0.9 sky, Low the
    // simplest sky. Automatic chooses for the phone and may step down (SkyLevels).
    @Suppress("UNUSED_VARIABLE") val autoNow = com.noor.app.sky.SkyLevels.autoLevel.value   // (read: a step down recomposes)
    val level = com.noor.app.sky.SkyLevels.resolve(skyContext, u.settings.skyGraphics)
    val realSky = level == com.noor.app.sky.SkyLevel.HIGH && RealSky.usable(skyContext, u.settings.skyGraphics) && RealSky.unusable.intValue == 0
    val simpleSky = level == com.noor.app.sky.SkyLevel.LOW
    SkyText.real = realSky
    // (0.20) The scenery's skyline: only to show where the Sun is while the land stands in front of it (SunLift).
    SunLift.skyline = if (realSky) remember(u.settings.scenery, u.place) {
        RealSky.skyline(skyContext, Biome.of(u.settings.scenery))
    } else null
    // (0.36) Real weather: fetched for the place of the prayer times while its switch is on; the degrees on the sky open
    // the weather here, over the same live sky (the prayers step back, the weather's words and cards come in).
    val wxRepo = remember { (skyContext.applicationContext as? com.noor.app.NoorApplication)?.container?.weather }
    val wxOn = u.settings.realWeather && wxRepo != null
    val forecastKept = wxRepo?.forecast?.collectAsStateWithLifecycle()?.value
    // (Bug hunt, 9 Dec 2026) Only while the app is in view: in the background the loop went on fetching every half hour
    // while Android kept the process (the background job does that work, rarely).
    val wxLife = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    if (wxOn) LaunchedEffect(u.place.point, u.place.zone, wxLife) {
        wxLife.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            // (12 Dec 2026) Sooner than ten minutes when Open-Meteo's refusal ends sooner: the weather comes as soon as it may.
            while (true) { runCatching { wxRepo!!.refresh(u.place.point, u.place.zone) }; kotlinx.coroutines.delay(wxRepo!!.nextAskInMs(10 * 60_000L)) }
        }
    }
    // (12 Dec 2026) Open-Meteo refusing for now (too many requests from this network): the weather says it is busy.
    val wxBusy = (wxRepo?.busyUntil?.collectAsStateWithLifecycle()?.value ?: 0L) > u.now.toEpochMilli()
    val wxDays = remember(today, u.settings, u.place, u.profile, u.tablesVersion) { listOfNotNull(dayFor(today)?.day, dayFor(today.plusDays(1))?.day) }
    // (Bug hunt) Only a forecast asked for this place and time zone: after a move, the last place's is not shown.
    val forecast = forecastKept?.takeIf { it.isFor(u.place.point, u.place.zone) }
    val reading = if (wxOn && forecast != null && forecast.covers(u.now)) remember(forecast, u.now, wxDays) {
        com.noor.app.ui.weather.WeatherReading(forecast, u.now, u.place.zone, wxDays.flatMap { d -> Prayer.entries.mapNotNull { p -> d.instant(p)?.let { p to it } } }.sortedBy { it.second })
    } else null
    // (0.36) The sky follows the real weather of today (see com.noor.app.sky.Observed); a newer forecast changes only
    // the hours still to come, so the clouds on show are not swapped when it arrives.
    SkyFollowsTheWeather(forecast.takeIf { wxOn }, today, u.place.zone)
    var wxOpenTarget by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wxOn) { if (!wxOn) wxOpenTarget = false }
    val wxPending = com.noor.app.ui.weather.WeatherNav.pending.value
    // (Bug hunt, 9 Dec 2026) The switch as it is now, not as this screen last saw it: coming back to Today just after
    // Real weather was turned off, the first frame still had it on, the Weather tab's tap was used up and the weather
    // closed again, and the "Turn on" question never showed (seen on the emulator).
    val wxSettings = remember { (skyContext.applicationContext as? com.noor.app.NoorApplication)?.container?.settings }
    LaunchedEffect(wxPending, wxOn) {
        if (wxPending && wxOn && wxSettings?.current()?.realWeather != false) { wxOpenTarget = true; com.noor.app.ui.weather.WeatherNav.pending.value = false }
    }
    // (0.36, the Weather tab) The Today tab closes the weather; with Real weather off, the Weather tab says what it is and
    // offers to turn it on (never on by itself: it sends the place's rounded position to Open-Meteo).
    val wxClosing = com.noor.app.ui.weather.WeatherNav.closing.value
    // (Bug hunt, 9 Dec 2026) At once, before anything is drawn: the Today tab tapped from another tab comes back with the
    // weather's saved state, and the weather would show, then slide away.
    if (wxClosing && wxOpenTarget) wxOpenTarget = false
    LaunchedEffect(wxClosing) { if (wxClosing) { wxOpenTarget = false; com.noor.app.ui.weather.WeatherNav.closing.value = false } }
    // (The owner, 10 Dec 2026: "if you already added the weather to the bottom navigation bar, why ... do I have to turn
    // it on?") The Weather tab is the choice: tapped with Real weather off, it turns it on and opens the weather; no
    // question first. Settings still turns it off (and deletes what was kept); docs/PRIVACY.md says so.
    if (wxPending && !wxOn) {
        val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.noor.app.NoorApplication
        LaunchedEffect(Unit) { if (wxSettings?.current()?.realWeather != true) com.noor.app.weather.WeatherGlance.setRealWeather(appCtx, true) }
    }
    androidx.activity.compose.BackHandler(enabled = wxOpenTarget) { wxOpenTarget = false }
    // (0.36) The weather map, opened from the weather page; Back closes it first. While the weather is open the app's
    // tab bar steps aside, so the weather is its own app (WeatherNav.open).
    var wxMapOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wxOpenTarget) { if (!wxOpenTarget) wxMapOpen = false }
    androidx.activity.compose.BackHandler(enabled = wxMapOpen) { wxMapOpen = false }
    androidx.compose.runtime.SideEffect { com.noor.app.ui.weather.WeatherNav.open.value = wxOpenTarget; com.noor.app.ui.weather.WeatherNav.mapOpen.value = wxMapOpen }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.noor.app.ui.weather.WeatherNav.open.value = false; com.noor.app.ui.weather.WeatherNav.mapOpen.value = false } }
    // (11 December 2026, the owner: "the prayer time indicator is very choppy and it's bouncing in a weird choppy way ... the
    // transition as a whole is not good".) One progress for everything that changes between the prayers and the weather,
    // on an eased curve that never overshoots (it was a spring that went past 1 and came back), begun one frame after the
    // frame that builds the coming page, so that frame's work is not taken out of the movement as a jump. Turned back
    // half way, it goes back from where it is, in the time the rest of the way needs.
    val wxOpenAnim = remember { androidx.compose.animation.core.Animatable(if (wxOpenTarget) 1f else 0f) }
    LaunchedEffect(wxOpenTarget) {
        val to = if (wxOpenTarget) 1f else 0f
        if (wxOpenAnim.value == to) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        val ms = (WxMotion.MS * abs(to - wxOpenAnim.value)).roundToInt().coerceAtLeast(WxMotion.MS / 3)
        wxOpenAnim.animateTo(to, tween(ms, easing = WxMotion.Ease))
    }
    val wxOpenState: androidx.compose.runtime.State<Float> = wxOpenAnim.asState()
    // (10 December 2026, measured on the owner's Samsung recording: the name's capsule comes in once the page has gone
    // 14..24 dp; the scene behind the cards is wholly out of focus once it has gone 158 dp.)
    val wxPinFrom = with(LocalDensity.current) { 18.dp.toPx() }
    val wxBlurSpan = with(LocalDensity.current) { 158.dp.toPx() }
    // (10 December 2026) Each way begins at its top: the scene stands still behind the weather and goes with the prayers'
    // page, so a page left scrolled would have taken the scene with it as the two crossed.
    LaunchedEffect(wxOpenTarget) { if (scroll.value > 0) scroll.animateScrollTo(0, tween(NoorMotion.Standard, easing = NoorMotion.Ease)) }
    val wxVisible by remember { androidx.compose.runtime.derivedStateOf { wxOpenTarget || wxOpenState.value > 0.001f } }
    /** The weather wholly open: what only the prayers have (the du'a sign) is gone, and takes no touch. */
    val wxFull by remember { androidx.compose.runtime.derivedStateOf { wxOpenTarget && wxOpenState.value > 0.98f } }
    /** The top of the sky line's touch boxes: centred on the place's capsule's row, which stands 6 dp under the status bar
     *  (SkyHeader) and is 48 dp tall, 40 dp in a slim sky (HeroGeometry.slimPlace): so top + 6 dp, or top + 2 dp. */
    val lineTop = top + 6.dp - HeroTuning.up(top) + ((if (home.heroHeight - top < 300.dp) 40.dp else 48.dp) - SkyBar.TOUCH) / 2
    val swAwayPx = with(LocalDensity.current) { home.heroHeight.toPx() } * 0.5f
    val rtlSign = if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    // (Plan 036 places) The weather's places, swiped between: the prayer place first, then those the user added
    // (ui/weather/PlacesWeather.kt). The degrees, the sky, the map and the notification stay the prayer place's.
    val wxPlaces = if (wxOn) com.noor.app.ui.weather.rememberWxPlaces(wxOn, wxOpenTarget, u.place, u.settings, u.now) else null
    var wxAt by remember { mutableStateOf<java.time.Instant?>(null) }
    val units = remember(f, u.settings.fahrenheit) { com.noor.app.ui.weather.WxUnits(f, u.settings.fahrenheit) }
    // (Round 11) The width of the capsule at the sky's start (the degrees, or the way back from the weather): the place's capsule keeps clear of it.
    /** The switch's width as the degrees, and as the way back (where the weather's place stands after it). */
    val degreesChipPx = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val prayerChipPx = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // (11 December 2026, the owner's "choppy" change between the prayers and the weather) The place's capsule keeps clear of
    // the switch as it changes width. It was told the switch's width once the switch had been laid out (onSizeChanged),
    // so it followed a frame behind, at every frame of the change. Now it works the width out itself, from the two ends
    // and the one progress, in the frame it is laid out.
    val chipGone = reading == null && !wxOpenTarget
    val startChip: () -> Int = {
        if (chipGone) 0 else {
            val o = wxOpenState.value.coerceIn(0f, 1f)
            (degreesChipPx.intValue + (prayerChipPx.intValue - degreesChipPx.intValue) * o).roundToInt()
        }
    }
    // (The owner, 10 Dec 2026: the scenery placed as Samsung's) How far the sky and its land rise while the weather is open.
    val wxSkyLift = (home.heroHeight - maxHeight * 0.385f + 20.dp).coerceAtLeast(0.dp)
    // How far the weather's cards rise over the header's foot ([WxMelt.lift]), and how far down their sheet is whole: why
    // these figures, at the cards below.
    val wxMelt = 32.dp
    val wxWords = wxWordsTop(top, home.heroHeight)
    val wxLift = WxMelt.lift(home.heroHeight, maxHeight, wxWords, wxMelt, LocalDensity.current.fontScale)
    // (25 December 2026) The scenery's ground as the weather's colours have it (set at the cards), for the land's melt.
    val wxGround = remember { mutableStateOf(Color.Transparent) }
    val bridge = remember { RealSkyBridge() }
    val pagePx = with(LocalDensity.current) { Triple(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), home.heroHeight.toPx()) }
    val glassRadius = with(LocalDensity.current) { 28.dp.toPx() }
    val pageColor = NoorTheme.colors.background
    val realSetup = if (realSky) remember(bridge, u.settings.scenery, u.settings.seasons, u.settings.trueStars, u.place, pagePx, pageColor) {
        RealSkySetup(
            bridge, Biome.of(u.settings.scenery),
            pagePx.first, pagePx.second, pagePx.third, glassRadius, pageColor.luminance() > 0.5f, floatArrayOf(pageColor.red, pageColor.green, pageColor.blue),
            seasons = u.settings.seasons, trueStars = u.settings.trueStars,
        )
    } else null
    if (realSky) {
        // Until the scene's first picture (a moment; longer the very first time, while the phone prepares its
        // shaders) a still, dusky sky holds its place over the page, so the white text written on the sky reads in
        // either theme. The renderer brings the scene in out of these same colours (final.frag).
        // (25 December 2026) With the weather open it stands still and reaches the screen's foot, as the scene does.
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = -scroll.value.toFloat() * (1f - wxOpenState.value) }.background(RealSky.WAITING_SKY)) {
            Box(Modifier.fillMaxSize().padding(top = home.heroHeight).graphicsLayer { alpha = 1f - wxOpenState.value }.background(pageColor, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)))
        }
        // (Bug hunt, 10 December 2026) Hidden while the weather map (opaque, the whole screen) is over it: the sky went on
        // drawing unseen under the map.
        // (10 December 2026, the owner's recording: "look at the Samsung app ... the transition between the scenery and the
        // data") With the weather open the scene stands still behind the page, as Samsung's picture does: the cards pass
        // over it, and it darkens as they come up. (It went up with the page, and an opaque sheet under the cards cut it off.)
        realSetup?.weatherOpen = { wxOpenState.value }
        realSetup?.weatherBlur = { wxOpenState.value * (scroll.value / wxBlurSpan).coerceIn(0f, 1f) }
        // (Second look, the same day: risen by [wxSkyLift], the picture ended above the screen's foot and the strip under
        // it was filled with a colour that read as a dark band behind the tab bar. Samsung's picture fills its whole
        // screen.) So the scene is enlarged from its foot instead of moved: the horizon rises by the same [wxSkyLift]
        // (it stands some 60% of the screen above the foot), the land still reaches the screen's foot, and only the
        // top of the sky goes out of the view.
        RealSkyLayer(Modifier.fillMaxSize().graphicsLayer {
            val o = wxOpenState.value
            translationY = -scroll.value.toFloat() * (1f - o)
            val k = 1f + o * wxSkyLift.toPx() / (size.height * 0.6f).coerceAtLeast(1f)
            scaleX = k; scaleY = k
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
        }, hidden = wxMapOpen && reading != null) { bridge.frame.value?.invoke() }
    }
    // (10 December 2026, the owner, twice: "it puts like a dark effect behind the location name and that back button" and
    // "I can still see the dark band".) The cards are the scene itself a little darkened now, as Samsung's (WeatherPage's
    // GlassTop), and they go on up under the controls to the status bar as Samsung's do ("this is what I meant"); only
    // the screen's very top edge, under the status bar's icons, melts them away.
    val wxFadeSpan = with(LocalDensity.current) { (top * 0.5f).toPx() }
    // (Polish hunt, 16 December 2026) Scrolled, the cards' words ran on up between the pills ("2 A… AM" between the way
    // back and the place) and under the status bar's icons ("Clear tonight, 20° by Fajr." against the clock). Still no
    // band and nothing darkened (the owner's rule above): the cards themselves fade out as they pass under the line of
    // pills, clear down to the pills' foot, whole again 24 dp under them. It comes with the scroll's first 24 dp, so the
    // page at rest is as before, and never at a stroke.
    val wxClearTo = with(LocalDensity.current) { (lineTop + 44.dp).toPx() }
    val wxSolidAt = with(LocalDensity.current) { (lineTop + 48.dp + 24.dp).toPx() }
    val wxFadeIn = with(LocalDensity.current) { 24.dp.toPx() }
    // (Polish hunt, 16 December 2026) And at the foot: the tab bar stays while the weather is open, and the weather
    // scrolls, but the bar was given no fade on the home screen (whose day does not scroll), so "Unhealthy for sensitive
    // groups (113)" was read through the glass, across "Today". The cards fade out behind the bar as every scrolling
    // page's foot does (TabBarFade: from ABOVE over the bar to its middle), into the scene rather than a colour.
    val wxBarTop = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this) + (10.dp + 64.dp).toPx() }
    val wxBarFade = with(LocalDensity.current) { com.noor.app.TabBarFade.ABOVE.toPx() to 32.dp.toPx() }
    // ([page]: the screen's own rectangle in what is drawn.)
    val wxFade: androidx.compose.ui.graphics.drawscope.DrawScope.(androidx.compose.ui.geometry.Rect) -> Unit = { page ->
        val o = wxOpenState.value
        if (o > 0f) {
            val k = (scroll.value / wxFadeIn).coerceIn(0f, 1f) * o
            val solid = wxFadeSpan + (wxSolidAt - wxFadeSpan) * k
            val clear = (wxClearTo * k / solid).coerceIn(0f, 0.999f)
            val gone = Color.Black.copy(alpha = 1f - o)
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to gone, clear to gone, 1f to Color.Black, startY = page.top, endY = page.top + solid), page.topLeft, page.size,
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            val barTop = page.bottom - wxBarTop
            val steps = 8
            val stops = Array(steps + 1) { i -> (i / steps.toFloat()) to Color.Black.copy(alpha = 1f - o * com.noor.app.TabBarFade.alpha(i / steps.toFloat())) }
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*stops, startY = barTop - wxBarFade.first, endY = barTop + wxBarFade.second), page.topLeft, page.size,
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }
    }
    // (25 December 2026) The medium and low skies are part of this page, not a scene behind it: the fade took them away
    // with the cards, and the page's light grey showed under the clock and behind the tab bar (light theme, at night).
    // There it is laid over the weather's words and cards alone ([wxFades]), and the sky and the weather's colours stay
    // to both edges. [top]: where the screen begins in what is drawn.
    fun wxFades(top: () -> Float): Modifier = if (realSky) Modifier else Modifier.drawWithContent {
        if (wxOpenState.value <= 0f) { drawContent(); return@drawWithContent }
        val page = androidx.compose.ui.geometry.Rect(Offset(0f, top()), androidx.compose.ui.geometry.Size(size.width, pagePx.second))
        drawContext.canvas.saveLayer(page, androidx.compose.ui.graphics.Paint())
        drawContent()
        wxFade(page)
        drawContext.canvas.restore()
    }
    Column(Modifier.fillMaxSize()
        .graphicsLayer { compositingStrategy = if (realSky && wxOpenState.value > 0f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
        .drawWithContent {
            drawContent()
            if (realSky) wxFade(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
        }
        .verticalScroll(scroll)) {
        val todayDay = remember(today, u.settings, u.place, u.profile, u.tablesVersion) { dayFor(today)?.day }
        // (Whether the list shows today: the sky's hint keeps out of the way of "Today" while another day is shown.)
        var viewingToday by remember { mutableStateOf(true) }
        // (0.21) The sky's own words are already large: they follow the phone's text size up to 15% larger, no further.
        // Beyond it, as the rows below took the room they need, the sky's text ran down over the Sun's path.
        val d = LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(d.density, minOf(d.fontScale, 1.15f))) {
        Box {
        // (0.32) The medium and low skies fade at their foot into the page as it is there: the backdrop's colour at that
        // height (LocalBackdrop, the page's own sky). Until 0.31 they faded into the theme's plain background, darker
        // (dark theme: 8, 12, 20 against the page's 27, 45, 68 at noon) or paler than the page under it: a dark (or pale)
        // band across the screen at the foot of the scenery, ending in a hard line (seen on the emulator).
        val headerFoot = com.noor.app.ui.theme.LocalBackdrop.current.at((home.heroHeight / pageHeight).coerceIn(0f, 1f))
        // (Round 11) The width of the capsule at the sky's start (the degrees, or the way back from the weather), so that the
        // place's capsule keeps clear of it (PlaceRow).
        // ([startChip]: none while there is no switch.)
        // (The owner, 10 Dec 2026: one Moon page) With the weather on, a tap on the Moon opens the weather and its Moon page
        // (its compass and its travel through the month are there); with it off, the Moon page of its own.
        val outerMoon = com.noor.app.ui.moon.LocalOpenMoon.current
        val moonHere: (() -> Unit)? = if (wxOn && outerMoon != null) ({ com.noor.app.ui.weather.WeatherNav.openMoon.value = true; wxOpenTarget = true }) else outerMoon
        androidx.compose.runtime.CompositionLocalProvider(com.noor.app.ui.moon.LocalOpenMoon provides moonHere) {
        SkyHeader(u, f, todayDay, top, home.heroHeight, scroll, startChip = startChip, onOpenLocation = onOpenLocation, onRefresh = onRefresh, previewScrub = previewScrub, previewSkyTime = previewSkyTime, real = realSetup, simple = simpleSky, page = headerFoot,
            showScrubHint = !u.settings.scrubHintDone && previewScrub == null && viewingToday && !wxOpenTarget, onScrubbed = onScrubbed, viewingToday = viewingToday, clock = clock, fresh = fresh,
            wxOpen = { wxOpenState.value }, wxHolds = wxOpenTarget, onShownAt = { wxAt = it },
            // (The owner, 10 Dec 2026: "I really hate that the scenery is not ... moved up a bit in the weather section, like
            // the Samsung app") The land rises with the weather so that it lies whole under the temperature, as Samsung's
            // scene does, its foot melting into the cards (it lay behind the first card until then).
            wxSkyLift = wxSkyLift, wxGround = { wxGround.value }, wxMeltTop = home.heroHeight - wxLift + WxMelt.CARD - wxWords, wxCovered = { wxMapOpen }, wxBlur = { wxOpenState.value * (scroll.value / wxBlurSpan).coerceIn(0f, 1f) },
            wxFade = wxFades { scroll.value.toFloat() },
            wxVeil = if (wxVisible) ({ com.noor.app.ui.weather.PlacesVeil(wxPlaces, { wxOpenState.value }, wxAt ?: u.now) }) else null,
            wxHero = if (wxVisible) { at, away, onNow -> com.noor.app.ui.weather.PlacesHero(wxPlaces, units, at, away, onNow) {
                if (reading != null) com.noor.app.ui.weather.WeatherHero(reading, units, at, away, onNow)
                else com.noor.app.ui.weather.HeroWait { Text(stringResource(com.noor.app.weather.ForecastWaitWords.of(forecast != null, wxBusy)), style = MaterialTheme.typography.titleMedium, color = Sky.OnSky) }
            } } else null)
        }
        // (0.36) The degrees, top start (the du'a sign's mirror): only with real weather on and a forecast for now.
        // (10 December 2026) One switch for both ways, in the one place (SkyBar.kt): the degrees turn into the way back.
        // It stands on the sky line's centre, as the place's capsule and the du'a sign do (it was 7 dp above them).
        // (Round 11, the owner: "it's not clear where I can go back to the prayer home screen ... Exactly where you put the
        // temperature on the home screen ... put a button in the same place") With the weather open, the degrees' place
        // holds the way back: the Today tab's sign and the next prayer, in the same glass capsule.
        // (Plan 036 places) On an added place's page, its name where the prayer place's stands (which its veil hides).
        // (10 December 2026) An added place's name is the one at the top start now (PinnedPlace): no second title here.
        // (0.27; 0.30 always) The sign of the times of du'a in the sky's upper corner, level with the place: lit while a
        // time is under way, unlit otherwise (the owner: "I want that icon to always remain there").
        // (The owner, 10 December 2026: "once you click the temperature, some things need to disappear, like the ... times of
        // dua icon.") Not while the weather is open; the way back to the prayers stands in its corner.
        if (onOpenDua != null && !wxFull) {
            val dua = remember(u.now, u.place, u.settings, u.profile, u.tablesVersion) { com.noor.app.ui.dua.duaWindowNow(u.now, u.place.zone, u.settings.hijriAdjust) { dayFor(it)?.day } }
            val duaNext = remember(u.now, u.place, u.settings, u.profile, u.tablesVersion, dua == null) {
                if (dua != null) null else com.noor.app.ui.dua.duaWindowNext(u.now, u.place.zone, u.settings.hijriAdjust) { dayFor(it)?.day }
            }
            // (0.32) In the column of the day's arrows below (the panel's side, 16 dp in, and the arrows' own 48 dp box and
            // 36 dp disc, as the sign's): its disc stands over the next-day arrow, 22 dp from the screen's edge, level
            // with the place. Until 0.31 it stood 4 dp in, its disc 10 dp from the edge (the owner, 29 November 2026:
            // "The place is good, but the alignment ... it's too close to the side").
            Box(Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                com.noor.app.ui.dua.HomeDuaSign(dua, u.now, clock, f, onOpenDua, Modifier.align(Alignment.TopEnd).padding(top = lineTop)
                    // (It goes with the weather's opening, on the same spring, rather than at a stroke.)
                    .graphicsLayer { val o = wxOpenState.value; alpha = (1f - o) * (1f - scroll.value / (home.heroHeight.toPx() * 0.5f)).coerceIn(0f, 1f); scaleX = 1f - 0.15f * o; scaleY = scaleX }, next = duaNext)
            }
        }
        // (0.34) The locate button's answer, under the place's capsule, over the sky's words for a few seconds.
        Box(Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
            LocateAnswer(u.lastRefresh?.takeIf { it.asker == com.noor.app.data.Relocator.Asker.HOME }, f.arabic, onLocateTurnOn, Modifier.align(Alignment.TopCenter).padding(top = top + locateAnswerTop(HeroGeometry(top, home.heroHeight).slimPlace)))
        }
        }
        }

        // (0.36) The day shown, the day the list last took for today and the sheets open over it, held here rather than in
        // the day's times below: those leave the composition while the weather is open, and until now closing the weather
        // brought the list back at today with its sheets closed.
        val pager = rememberPagerState(initialPage = DateWindow.pageOf(initialDate ?: today)) { DateWindow.pageCount }
        var lastTodayPage by rememberSaveable { mutableIntStateOf(DateWindow.pageOf(today)) }
        var calendarOpen by rememberSaveable { mutableStateOf(calendarOpenInitially) }
        // (0.30) An Islamic day's sheet (its hadith), from the date line or the calendar; the coming great days.
        var daySheet by rememberSaveable { mutableStateOf(daySheetInitially) }
        var comingOpen by rememberSaveable { mutableStateOf(comingOpenInitially) }
        // (0.36) The weather's cards take the place of the day's times while it is open.
        val risePx = with(LocalDensity.current) { 72.dp.roundToPx() }
        // (10 December 2026, the owner: "make sure that the transition between the prayer section and the weather section is
        // absolutely breathtaking ... the smoothest ... but of course, don't make it annoying.") The cards rise into place
        // as the day's times settle down and away beneath them; going back, the times rise and the cards sink.
        // (11 December 2026, the owner: "the prayer time indicator is very choppy and it's bouncing in a weird choppy way".)
        // Until then an AnimatedContent on springs of its own (past their end and back), which animated the page's height
        // at every frame (SizeTransform: the whole page laid out again, frame by frame) and built the day's times anew each
        // time the weather closed (three days of them, the third a frame later, during the movement). Now both stay built
        // while they cross, are moved only as pictures (graphicsLayer) on the one progress [wxOpenState] that moves the sky,
        // the switch and the words, and the page's height changes once, at an end ([WxCrossing]).
        val wxSettled: () -> Boolean = { wxOpenState.value >= 1f }
        androidx.compose.runtime.CompositionLocalProvider(com.noor.app.ui.weather.LocalWxSettled provides wxSettled) {
        WxCrossing(open = { wxOpenState.value }, weatherIn = wxOn && wxVisible, prayersIn = !(wxOn && wxFull), rise = risePx.toFloat(), up = wxLift, weather = {
            // (Round 5: the sky goes on under the cards, as in Samsung's, rather than a block of colour: from the land
            // into the sky's own blue by day, its night blue by night, deepening downwards.)
            // (Round 8) The colours follow the sky's mood at the moment shown: day, cloud and rain, dust, dawn and dusk, night.
            val mood = (wxPlaces?.reading(wxPlaces.pager.currentPage) ?: reading)?.let { com.noor.app.ui.weather.weatherMood(it, wxAt ?: u.now) }
                ?: listOf(Color(0x0017357F), Color(0xFF17357F), Color(0xFF0A2766), Color(0xFF07215A))
            val t1 by androidx.compose.animation.animateColorAsState(mood[1], tween(700), label = "mood1")
            val t2 by androidx.compose.animation.animateColorAsState(mood[2], tween(700), label = "mood2")
            val t3 by androidx.compose.animation.animateColorAsState(mood[3], tween(700), label = "mood3")
            val skyTones = listOf(t1.copy(alpha = 0f), t1, t2, t3)
            val toneEnd = with(LocalDensity.current) { 1400.dp.toPx() }
            // (0.36, the owner's Samsung screenshot, measured: 1080 x 2520, the first card starts 970 px down, 38.5% of the
            // screen, and the scene melts into the sky's colour over the 4% above it, with no edge.) Here the scene had 47%
            // and ended in the page's hard rounded edge. The cards rise so that the first starts at 38.5% of the screen, and
            // the weather's sky colour fades in over the [FADE] above it, covering that edge.
            // (The owner, 10 December 2026: "the transition between ... the data and the scenery is very abrupt. Like you go
            // from sand dunes, which have a brownish color, immediately to dark blue ... it should match each scenery.")
            // Until then 48 dp from clear to the weather's colour. Now three times as tall, on an eased curve, and through
            // the scenery's own ground first (sand under the dunes, green under the meadow and the forest, red rock under
            // the canyon, ice in the Arctic, the sea's blue), darkened with the hour, so the land dissolves into the page.
            // (Second look, the same day: 140 dp of it lay over the hero's last lines, the high and low hidden.) The melt is
            // Samsung's length (about 30-40 dp, measured), into the land's own colour, opaque; the land's colour then turns
            // into the weather's over [TURN] under the first cards, so nowhere is there a line from sand to blue.
            // (Measured: Samsung's first card starts 970 px down its 2520, 55 dp under the hero's last line; on a shorter
            // screen 38.5% left only 32 dp, and the melt lay over "Feels like". 40.5%, and a 32 dp melt.)
            // (Measured against the owner's own Samsung recording on the same screen: its first card starts 965 px down
            // its 2520, 59 px above where this one stood: 20 dp higher.)
            val fade = wxMelt
            val lift = wxLift
            val cardsAt = with(LocalDensity.current) { (home.heroHeight - lift).toPx() }
            val fadeAt = with(LocalDensity.current) { fade.toPx() } / toneEnd
            val ground = sceneryFoot(Biome.of(u.settings.scenery), t1)
            androidx.compose.runtime.SideEffect { wxGround.value = ground }
            val turnAt = with(LocalDensity.current) { 260.dp.toPx() } / toneEnd
            Box(Modifier.fillMaxWidth()
                .heightIn(min = pageHeight - home.heroHeight + lift)
                // (10 December 2026, the owner's recording: "some of the information is just hidden through that gradual
                // fade-in effect" and "the transition between the scenery and the data is still so abrupt") No sheet of
                // colour under the cards any more: they stand on the scene itself, which stays still behind them, as
                // Samsung's do. "Feels like" is never under a fade.
                // (16 December 2026) Under the medium and low skies, the land's melt into the weather's colours stands
                // still on the screen with the sky above it, as the real sky's scene does, while the cards pass over both:
                // it went up with the cards over a sky that went at half their pace, and cut the land to a sliver.
                // (25 December 2026) The melt itself is the header's ([SkyHeader]), over the land and under the weather's
                // words. It was part of this sheet, begun 44 dp higher and laid over both, and on a short screen the words
                // lay in it. This sheet takes over from the same ground just under the first card's top, where no word is.
                .then(if (realSky) Modifier else Modifier.drawBehind {
                    val brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to ground.copy(alpha = 0f), fadeAt * (WxMelt.CARD / fade) to ground.copy(alpha = 0f), fadeAt to ground,
                        fadeAt + turnAt * 0.5f to androidx.compose.ui.graphics.lerp(ground, skyTones[1], 0.55f), fadeAt + turnAt to skyTones[1],
                        maxOf(0.45f, fadeAt + turnAt + 0.05f) to skyTones[2], 1f to skyTones[3], startY = 0f, endY = toneEnd)
                    // (Wider than the page by what the cards' box still lacks, 97% on its way: the light page stood at both its sides as a white line.)
                    translate(top = scroll.value.toFloat()) { drawRect(brush, topLeft = androidx.compose.ui.geometry.Offset(-0.02f * size.width, 0f), size = androidx.compose.ui.geometry.Size(1.04f * size.width, size.height)) }
                })
                .then(wxFades { scroll.value - cardsAt - risePx * (1f - wxOpenState.value) }),
                contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(start = com.noor.app.ui.weather.CardMargin, end = com.noor.app.ui.weather.CardMargin, top = fade - 10.dp)) {
                    com.noor.app.ui.weather.PlacesPager(wxPlaces, units, wxAt ?: u.now, u.now) {
                    if (reading != null) com.noor.app.ui.weather.WeatherCards(reading, units, wxAt ?: u.now, u.place.point,
                        com.noor.prayer.qibla.Qibla.from(u.place.point).bearingDeg, com.noor.app.ui.weather.hijriText(f, today, u.settings.hijriAdjust),
                        com.noor.app.ui.moon.LocalOpenMoon.current, onOpenMap = { wxMapOpen = true }, hijriAdjust = u.settings.hijriAdjust)
                    }
                    // (0.36, the Weather tab) The tab bar stays while the weather is open: room for it under the last card.
                    Spacer(Modifier.height(contentPadding.calculateBottomPadding() + 24.dp))
                }
            }
        }) {
        // The page is the land: its nearest ridge is the page colour, so the day's times sit on the ground under the sky.
        // (0.25: on a very wide screen the times keep a readable width, in the middle.)
        Column(Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
            val shown = DateWindow.dateOf(pager.currentPage)
            val todayPage = DateWindow.pageOf(today)
            // (25 December 2026) At 00:00 the list follows a frame after the new day has come (just below): still on the day
            // it took for today, it is not on another day, and the header's line read "Today, now" for that moment.
            androidx.compose.runtime.SideEffect { viewingToday = shown == today || (todayPage != lastTodayPage && pager.currentPage == lastTodayPage) }

            // Follow the calendar over midnight when the user was looking at "today".
            LaunchedEffect(todayPage) {
                if (todayPage != lastTodayPage && pager.currentPage == lastTodayPage) pager.scrollToPage(todayPage)
                lastTodayPage = todayPage
            }
            // (0.18.2) The days either side of the one shown are worked out ahead, off the main thread, so that a swipe
            // never waits for their times (until 0.18.1 a day beyond the next was worked out as it came into view).
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        for (d in intArrayOf(1, -1, 2, -2)) (page + d).takeIf { it in 0 until DateWindow.pageCount }?.let { runCatching { dayFor(DateWindow.dateOf(it)) } }
                    }
                }
            }
            // A light tick each time a new day settles, as with a physical date wheel.
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.distinctUntilChanged().drop(1).collect { haptics.feel(Feel.TICK) }
            }
            fun go(target: LocalDate) {
                val page = DateWindow.pageOf(target)
                scope.launch { if (abs(page - pager.currentPage) <= 3) pager.animateScrollToPage(page) else pager.scrollToPage(page) }
            }
            fun step(delta: Int) {
                val from = if (pager.isScrollInProgress) pager.targetPage else pager.currentPage
                scope.launch { pager.animateScrollToPage((from + delta).coerceIn(0, DateWindow.pageCount - 1)) }
            }

            DateBar(
                date = shown, isToday = shown == today, hijri = HijriDate.of(shown, u.settings.hijriAdjust), f = f,
                canPrev = shown > DateWindow.FIRST, canNext = shown < DateWindow.LAST,
                onPrev = { step(-1) }, onNext = { step(+1) }, onToday = { go(today) }, onCalendar = { calendarOpen = true },
                onOpenDay = { daySheet = it },
                modifier = Modifier.arrives(0, Opening.PANEL_AT),
            )
            // (0.33) Yesterday's and tomorrow's lists, which stand ready either side of the one on show, are composed in
            // the frame after the first, not in it: they are out of sight, and were two thirds of the rows the first
            // frame of the home screen had to make. From the second frame on, exactly as before.
            val neighbours by androidx.compose.runtime.produceState(0) { androidx.compose.runtime.withFrameNanos { }; value = 1 }
            HorizontalPager(state = pager, beyondViewportPageCount = neighbours, pageSpacing = 24.dp, verticalAlignment = Alignment.Top) { page ->
                val date = DateWindow.dateOf(page)
                val day = remember(date, u.settings, u.place, u.profile, u.tablesVersion) { dayFor(date) }
                if (day != null) Timeline(day.day, date, isToday = date == today, u, f, home, onOpenPrayer, onToggleAlert, clock, onAskNotifications, onUsePhone)
            }
            // Where the times come from and the method now live in Settings (0.9.2); the home screen is the day itself.
            Spacer(Modifier.height(contentPadding.calculateBottomPadding() + 10.dp))

            if (calendarOpen) {
                val c = NoorTheme.colors
                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                com.noor.app.ui.components.NoorSheet({ calendarOpen = false }, sheet) {
                    CalendarPicker(
                        selected = shown, today = today, hijriAdjust = u.settings.hijriAdjust, f = f,
                        onPick = { picked ->
                            go(picked)
                            scope.launch { sheet.hide() }.invokeOnCompletion { calendarOpen = false }
                        },
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                        onTimetable = onOpenTimetable?.let { open -> { month -> calendarOpen = false; open(month) } },
                        onOpenDay = { daySheet = it },
                        onComing = { scope.launch { sheet.hide() }.invokeOnCompletion { calendarOpen = false; comingOpen = true } },
                    )
                }
            }
            if (comingOpen) {
                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                com.noor.app.ui.components.NoorSheet({ comingOpen = false }, sheet) {
                    ComingContent(today, u.settings.hijriAdjust, f, onOpen = { daySheet = it },
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp))
                }
            }
            daySheet?.let { shownDay ->
                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                com.noor.app.ui.components.NoorSheet({ daySheet = null }, sheet) {
                    EventSheetContent(shownDay, f, Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp))
                }
            }
        }
        }
        }
    }
    // (The owner, 10 Dec 2026, Samsung's recording) Scrolled, the weather's top stays: a shade over the status bar so
    // the cards pass under it, the way back (sharp, never faded) and the place's name where it stood.
    // (Measured on the owner's Samsung recording: its name's dark capsule is whole within the first few dp of the scroll.)
    // (10 December 2026, the owner's Samsung recording, frame by frame at 20 a second: "Look at the text saying [the
    // place's name], I want Minhad to act in the exact same way".) Samsung's name is not drawn into its capsule by the finger: once
    // the page has gone some 20 dp, the capsule comes in by itself, its dark in a tenth of a second and the words settling
    // to their smaller size in two; scrolled back, it goes the same way.
    val wxPinnedOn by remember { androidx.compose.runtime.derivedStateOf { scroll.value > wxPinFrom } }
    val wxPin = animateFloatAsState(if (wxPinnedOn && wxOpenTarget) 1f else 0f, tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "pin")
    // (10 December 2026, the owner's recording: "it puts like a dark effect behind the location name and that back button.
    // Like, why are you doing that?") No band: as in Samsung's, the controls stay exactly where and as large as they were,
    // and only their own capsules turn dark once the page is scrolled; the cards pass under them.
    // (10 December 2026) The sky line's start, fixed over the page in both: one switch for both ways (SkyBar.kt), the
    // degrees turning into the way back to the prayers within the one capsule, on the sky line's centre (the place's
    // capsule's and the du'a sign's: it was 7 dp above them). On the weather, the place's name right after it.
    val swAway by remember { androidx.compose.runtime.derivedStateOf { !wxOpenTarget && wxOpenState.value < 0.02f && scroll.value > swAwayPx } }
    // (25 December 2026) With Real weather on and no forecast on hand (a new place on a slow line, Open-Meteo refusing) nothing stood
    // here: it looked as if there were no weather. The capsule stands with the weather's sign alone and opens the page, which says
    // why; the degrees take their place beside it. Not in the first moments, while the forecast kept is being read.
    var wxLate by remember { mutableStateOf(false) }
    LaunchedEffect(wxOn && reading == null) { wxLate = false; if (wxOn && reading == null) { kotlinx.coroutines.delay(800); wxLate = true } }
    if ((reading != null || wxVisible || wxOn && wxLate) && !swAway) Box(Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
        // (Bug hunt, 9 Dec 2026) After Isha, tomorrow's Fajr: the chip said "Today" until midnight.
        val nextP = remember(u.now, wxDays) {
            listOf(today to wxDays.getOrNull(0), today.plusDays(1) to wxDays.getOrNull(1)).firstNotNullOfOrNull { (date, d) ->
                d?.let { day -> com.noor.prayer.Prayer.entries.filter { it.isPrayer }.firstNotNullOfOrNull { p -> day.instant(p)?.takeIf { it.isAfter(u.now) }?.let { Triple(p, it, date) } } }
            }
        }
        // (26 December 2026) A forecast kept for more than half a day (a phone long without a connection) says nothing of the weather
        // now: no degrees, the sign alone, as on the widget. The page it opens says how old it is.
        val told = reading?.takeIf { u.now.epochSecond - (forecast?.fetchedAt ?: 0L) <= com.noor.app.widget.WeatherWidgets.OLD_SECONDS }
        WeatherSwitch(
            // (10 December 2026, the owner: "when I scroll through the day, why does the temperature not adjust in the top
            // right? ... to show me the real temperature throughout that specific time".) The degrees and the sign follow
            // the moment the sky is dragged to (the hour's forecast, or the model's value for an hour gone by), and come
            // back to now with it.
            degrees = told?.let { r -> units.temp(wxAt?.let { r.temperatureAt(it) } ?: r.temperature) } ?: "",
            sign = { s -> if (told != null) { val at = wxAt; if (at != null) com.noor.app.ui.weather.WeatherSign(told.kindAt(at), told.isNight(at), s) else com.noor.app.ui.weather.WeatherSign(told.kindNow, told.isNight(told.now), s) }
                else Icon(Icons.Rounded.Cloud, null, tint = Sky.OnSky, modifier = Modifier.size(s)) },
            waiting = stringResource(R.string.tab_weather) + f.listComma + stringResource(if (reading != null && !wxBusy) R.string.wx_stale else com.noor.app.weather.ForecastWaitWords.of(forecast != null, wxBusy)),
            // (10 December 2026) The next prayer's name alone on the way back (its time is on the prayers it leads to): the
            // place's capsule keeps the middle of the line beside it.
            prayer = nextP?.let { (p, _, date) -> f.prayerName(p, date) } ?: stringResource(R.string.tab_today),
            opened = wxOpenTarget, open = { wxOpenState.value },
            onOpen = { wxOpenTarget = true }, onClose = { wxOpenTarget = false },
            onPrayerWidth = { if (prayerChipPx.intValue != it) prayerChipPx.intValue = it },
            onDegreesWidth = { if (degreesChipPx.intValue != it) degreesChipPx.intValue = it },
            dark = { wxOpenState.value * (wxPin.value * 2f).coerceAtMost(1f) },
            modifier = Modifier.align(Alignment.TopStart).padding(top = lineTop)
                .graphicsLayer {
                    // Fading with the scroll on the prayers (as the sky's words do); staying, over the cards, on the weather.
                    val o = wxOpenState.value
                    val fade = (1f - scroll.value / (home.heroHeight.toPx() * 0.5f)).coerceIn(0f, 1f)
                    alpha = fade + (1f - fade) * o
                })
    }
    // (10 December 2026, the owner's recording: "the location name is always in the middle top section ... have some
    // consistency") The weather's place is the prayers' capsule itself, where it stands on the prayers (PlaceSpot: the
    // same frame, 20 dp in from either side, and the same rule): it takes over from it as the weather opens, without
    // moving, and stays there over the cards, turning dark once they are scrolled under it.
    if (wxOn && wxVisible) androidx.compose.ui.layout.Layout(content = {
        com.noor.app.ui.weather.PinnedPlace(wxPlaces, u.place.name(com.noor.app.ui.components.uiLang()), com.noor.prayer.geo.Flags.emoji(u.place.countryCode), units, onOpenLocation,
            Modifier.graphicsLayer { alpha = (wxOpenState.value * 3f).coerceIn(0f, 1f) },   // (whole by a third of the way: see PlaceRow's)
            pinned = { wxPin.value }, now = u.now)
    }, Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 20.dp).padding(top = lineTop)) { items, c ->
        val w = c.maxWidth
        val p = items[0].measure(androidx.compose.ui.unit.Constraints(maxWidth = PlaceSpot.width(w, startChip(), this, endFree = true)))
        // (Its capsule is the column's first 48 dp: centred on the column's width, which is the capsule's unless the page
        // dots under it are wider.)
        val x0 = PlaceSpot.x(w, p.width, startChip(), this, endFree = true)
        layout(w, p.height) { p.placeRelative(x0, 0) }
    }
    // (0.36) The weather map, over everything, from the weather page's map card.
    // (Bug hunt, 9 Dec 2026) The map closes if its data goes (a new place, until its forecast comes): it vanished but
    // stayed "open", the tab bar hidden and Back swallowed, then came back by itself.
    LaunchedEffect(wxMapOpen, reading == null) { if (wxMapOpen && reading == null) wxMapOpen = false }
    if (wxMapOpen && reading != null) com.noor.app.ui.weather.map.WeatherMapScreen(u.place.point, u.place.zone, units, reading.prayers, own = reading) { wxMapOpen = false }
    }
}

/**
 * The sky over the user's place right now, with the next prayer written on it. Drag sideways across it to move the Sun
 * along its path through the day: it catches on each prayer with a tick and shows its time, and springs back to now
 * when let go.
 */
@Composable
private fun SkyHeader(
    u: TodayUi, f: Formatter, todayDay: PrayerDay?, top: Dp, heroHeight: Dp, scroll: ScrollState, startChip: () -> Int = { 0 },
    onOpenLocation: () -> Unit, onRefresh: () -> Unit, previewScrub: Double?, previewSkyTime: Float?,
    real: RealSkySetup? = null,
    /** (0.19) The low graphics: the simplest sky. */
    simple: Boolean = false,
    /** (0.32) The page's colour at the header's foot, where the medium and low skies fade into it. */
    page: Color? = null,
    showScrubHint: Boolean = false, onScrubbed: () -> Unit = {}, viewingToday: Boolean = true,
    clock: () -> java.time.Instant = { u.now },
    fresh: (java.time.Instant) -> Boolean = { true },
    /** (0.36) How far the weather is open over the sky (0–1), read in layers only. */
    wxOpen: () -> Float = { 0f },
    /** (0.36) The weather's words over the sky for the moment shown (null: the weather is closed). */
    wxHero: (@Composable (at: java.time.Instant, away: Boolean, onNow: () -> Unit) -> Unit)? = null,
    /** (0.36) While the weather is open, a drag keeps its moment when let go, and a pill brings now back (YoWindow). */
    wxHolds: Boolean = false,
    /** (0.36) The moment the sky was dragged to (null: now), for the weather's cards. */
    onShownAt: (java.time.Instant?) -> Unit = {},
    /** (Plan 036 places) Over the sky, under the weather's words: another place's colours, on its page (PlacesVeil). */
    wxVeil: (@Composable () -> Unit)? = null,
    /** (The owner, 10 Dec 2026: the scenery placed as Samsung's) How far the sky and its land rise while the weather is open. */
    wxSkyLift: Dp = 0.dp,
    /** (25 December 2026) From the top of the weather's words to the top of its first card ([LocalWxMeltTop]). */
    wxMeltTop: Dp? = null,
    /** (25 December 2026) The scenery's ground in the weather's colours, which the land melts into on the medium and low skies. */
    wxGround: () -> Color = { Color.Transparent },
    /** (16 December 2026) How far out of focus the scene behind the weather's scrolled cards is (0..1), read in layers only. */
    wxBlur: () -> Float = { 0f },
    /** (25 December 2026) How the weather's words fade out under the pills, where the sky is part of the page (medium, low). */
    wxFade: Modifier = Modifier,
    /** (25 December 2026) The weather map lies over the whole screen: the sky under it rests ([LivingSky]). */
    wxCovered: () -> Boolean = { false },
) {
    val st = u.state ?: return
    val place = u.place ?: return
    val today = u.today ?: return
    val c = NoorTheme.colors
    val path = remember(today, place.point, place.zone) { SunPaths.of(today, place.point, place.zone) }
    val events = remember(todayDay) { todayDay?.let { d -> Prayer.entries.mapNotNull { p -> d.instant(p)?.let { p to it } } }.orEmpty() }
    // The scene changes once a minute, not with every tick of the countdown.
    val minute = u.now.truncatedTo(ChronoUnit.MINUTES)
    val next = st.next.prayer.takeIf { st.next.date == today }
    val hijriDay = HijriDate.of(today, u.settings.hijriAdjust).day
    val landSeed = remember(place.nameEn, place.point) { place.nameEn.hashCode().toLong() * 7919L + (place.point.latitude * 100).toLong() }
    val scene = remember(path, events, minute, next, hijriDay, landSeed, u.settings.scenery) {
        SkyScene(
            path, events, minute, next, hijriDay = hijriDay, southernHemisphere = place.point.latitude < 0,
            terrain = terrainFor(u.settings.scenery), seed = landSeed * 1_000_003L + today.toEpochDay(), landSeed = landSeed,
            latitude = place.point.latitude, longitude = place.point.longitude,
        )
    }
    val current by rememberUpdatedState(scene)
    val height = heroHeight
    val hero = remember(top, height, HeroTuning.textUp, HeroTuning.horizonDown) { HeroGeometry(top, height) }
    val density = LocalDensity.current
    // The text's real bottom (it depends on the font size and the language), measured once laid out.
    var textBottom by remember(hero) { mutableStateOf(hero.textBottom) }
    // (0.27 review) Where the Moon stands behind the header's text (its place is exact and stays), the text gets a deeper
    // shade round its letters (SkyText.Shadow): told where the text ends.
    // (25 December 2026) In a short sky the line "Today, now" stands under the countdown only while another day is listed
    // ([HeroGeometry.caption]): how tall it is, which the arch is not told, or it sank by 17 dp whenever the day changed.
    val nowLinePx = remember { intArrayOf(0) }
    val textBottomPx = with(density) { textBottom.toPx() }
    androidx.compose.runtime.SideEffect { SkyText.textBottomPx.floatValue = textBottomPx; SkyText.dp.floatValue = density.density }
    // (0.20) The same horizon and the same arch over every scenery (0.18 lowered the horizon over a high skyline).
    val layout = remember(hero, height, textBottom) {
        val horizon = hero.horizonFor(textBottom)
        val arcTop = hero.arcTop(textBottom, horizon)
        SceneLayout(cloudTop = (arcTop - 8.dp) / height, arcTop = arcTop / height, horizon = horizon / height, ground = hero.ground / height)
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentLayout by rememberUpdatedState(layout)
    val ambient = LocalAmbientMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // The moment shown in the sky: now, or wherever the user's finger has taken the Sun.
    // (0.32) Now to the second while animations are on: the scene itself changes once a minute, but the Sun moves on with
    // the clock (`clock`, each second). Told once a minute, the disc stepped a few pixels at each new minute where it
    // moves fastest on the screen, going down into the horizon at sunset and coming up out of it at sunrise (the owner,
    // 29 November 2026, "it keeps jittering a little bit"); now a step is a tenth of a pixel. Without animations, the
    // minute, as before.
    fun nowShown(): Float = (if (ambient) current.path.fraction(clock()).coerceIn(0.0, 1.0) else current.nowFraction).toFloat()
    // (0.33: the clock read without making the whole header its reader for a second, as in Timeline; the value is the same.)
    val shown = remember { Animatable((previewScrub ?: (if (ambient) androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { path.fraction(clock()) }.coerceIn(0.0, 1.0) else scene.nowFraction)).toFloat()) }
    var scrubbing by remember { mutableStateOf(previewScrub != null) }
    LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { dayPaleness(current.elevationAt(shown.value.toDouble())) }.collect { SkyText.pale.floatValue = it } }
    // (0.36) The sky kept where a drag left it (the weather open), until "Now" or the weather closes.
    var held by remember { mutableStateOf(false) }
    var caught by remember { mutableStateOf<Pair<Prayer, java.time.Instant>?>(null) }
    // Opening (0.9.6): the day's sky comes in. The scene fades up from the page while the Sun runs, slow at first and
    // settling gently, from the start of the current prayer's time to this moment, so the sky passes through the hours
    // just gone (sunrise into morning, dusk into night); the clouds run fast and slow to their real drift; the land
    // rises a little; the path and its prayers draw themselves. A drag on the sky takes over at once. The prayer, its
    // time and the countdown are the real ones from the first frame.
    var intro by remember { mutableStateOf(false) }
    // 0.14: the sweep is one part of the app's opening (ui/opening): it starts as the dusk of the launch screen begins
    // to open, so the sky is seen running through the opening; a touch anywhere finishes it. It also runs, on its own,
    // when Noor comes back after a long while. (Before its first frame the scene is already at its start.)
    val app = LocalOpening.current
    val opening = remember { Animatable(if (app.arriving && app.veil && previewScrub == null) 0f else 1f) }
    LaunchedEffect(app.run) {
        if (previewScrub == null && app.claimSky()) {
            // From the launch screen the scene itself comes in (out of the dusk: it fades up, the path draws itself). On
            // a return the scene stays as it is, and only the Sun runs to now.
            val fromDusk = app.veil
            intro = true
            try {
                if (fromDusk) opening.snapTo(0f)
                // (A return after a while: until the fresh state arrives the screen still has the one from when the app
                // went away. Until 0.22 the Sun ran to that old moment and stayed there until the next minute, then
                // jumped: back in the morning after a night away, the sky showed last night for up to a minute.)
                OpeningSky.awaitFresh { fresh(current.now) }
                val now = nowShown()
                val start = OpeningSky.startFraction(current)
                val ms = Opening.skyMs(start, now)
                shown.snapTo(start)
                snapshotFlow { app.elapsedMs >= (if (fromDusk) Opening.SKY_AT else 0) || app.skipped }.first { it }
                kotlinx.coroutines.coroutineScope {
                    val sweep = launch {
                        if (fromDusk) launch { opening.animateTo(1f, tween(ms, easing = androidx.compose.animation.core.LinearEasing)) }
                        shown.animateTo(now, tween(ms, easing = OpeningSky.Ease))
                    }
                    val touch = launch { snapshotFlow { app.skipped }.first { it }; sweep.cancel() }
                    sweep.join()
                    touch.cancel()
                    // A touch asked for the end: the rest of the way in a quarter of a second, still without a jump.
                    if (app.skipped && !scrubbing) {
                        launch { opening.animateTo(1f, tween(240)) }
                        shown.animateTo(nowShown(), tween(260, easing = OpeningSky.Ease))
                    } else if (!scrubbing && !shown.isRunning && shown.value != nowShown()) {
                        // (The minute turned while the Sun ran: the rest of the way, which the minute's own step skipped.)
                        shown.animateTo(nowShown(), tween(260, easing = OpeningSky.Ease))
                    }
                }
            } finally {
                intro = false
            }
        } else if (opening.value < 1f && !opening.isRunning) opening.snapTo(1f)
    }
    LaunchedEffect(ambient) {
        androidx.compose.runtime.snapshotFlow { nowShown() }.collect { v -> if (!scrubbing && !intro && !shown.isRunning && !held) shown.snapTo(v) }
    }
    LaunchedEffect(previewScrub) {
        if (previewScrub != null) { scrubbing = true; shown.snapTo(previewScrub.toFloat()) }
        else if (scrubbing) { scrubbing = false; shown.snapTo(nowShown()) }
    }
    // Dragging the Sun (0.9.6): it follows the finger on a quick, critically damped spring (no jumps, even when the
    // finger lands far from it), and each prayer is a soft detent: near a mark the Sun slows and rests exactly on the
    // prayer's moment, then moves off gently as the finger goes on. Nothing snaps, so the sky never jumps.
    val catchPx = with(density) { 22.dp.toPx() }
    val follow = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 3800f)
    fun scrubTo(x: Float, width: Float) {
        val s = current
        // (0.23) The geometry the sky is drawn with (its scale depends on the header's heights), never mirrored; the
        // finger follows the Sun the way it really moves (right to left in the southern hemisphere).
        val hp = with(density) { height.toPx() }
        val l = currentLayout
        val g = SkyGeometry.of(s, width, hp * l.horizon, hp * l.arcTop, hp * l.ground)
        val d = SkyDetent.of(s.events.map { it to g.dragX(s.path.fraction(it.second)) }, x, catchPx)
        if (d.caught?.first != caught?.first) {
            caught = d.caught
            if (d.caught != null) haptics.feel(Feel.TICK)
        }
        val target = d.caught?.let { s.path.fraction(it.second) } ?: g.fractionAt(d.x)
        scope.launch { shown.animateTo(target.toFloat(), follow) }
    }
    val holds by rememberUpdatedState(wxHolds)
    // (11 December 2026, the owner: no bounce between the prayers and the weather) The Sun goes back to now, when the
    // weather closes or a drag ends, on a critically damped spring: it was 0.9, and went a little past now and back.
    fun backToNow() {
        held = false
        scope.launch {
            val now = nowShown()
            if (ambient) shown.animateTo(now, spring(dampingRatio = 1f, stiffness = 90f)) else shown.snapTo(now)
        }
    }
    fun release() {
        scrubbing = false
        caught = null
        if (holds) { held = true; return }
        held = false
        scope.launch {
            val now = nowShown()
            if (ambient) shown.animateTo(now, spring(dampingRatio = 1f, stiffness = 90f)) else shown.snapTo(now)
        }
    }

    LaunchedEffect(wxHolds) { if (!wxHolds && held) backToNow() }
    val shownAtNow by rememberUpdatedState(onShownAt)
    if (wxHero != null) LaunchedEffect(Unit) {
        snapshotFlow { Triple(shown.value, held, scrubbing) }.collect { (v, h, s) -> shownAtNow(if (h || s) current.instantAt(v.toDouble()) else null) }
    }

    // (0.35 bug hunt) The drag reads the newest of these: the gesture is set up once (keyed on the direction), and with
    // the ones of its first composition, after a rotation, split screen or an unfolding the detents and the Sun's
    // height were those of the old size, and a hint shown then was "learned" again at every drag.
    val scrubNow = androidx.compose.runtime.rememberUpdatedState({ x: Float, w: Float -> scrubTo(x, w) })
    val releaseNow = androidx.compose.runtime.rememberUpdatedState({ release() })
    val hintNow = androidx.compose.runtime.rememberUpdatedState({ if (showScrubHint) onScrubbed() })

    // The opening's light goes to the Sun of this sky, and the dusk opens from there (from the middle of the sky at night).
    var headerWidth by remember { mutableIntStateOf(0) }
    val headerPx = with(density) { height.toPx() }
    if (app.arriving && app.veil && headerWidth > 0) {
        val focus = remember(scene, layout, headerPx, headerWidth, rtl) {
            val w = headerWidth.toFloat()
            val g = SkyGeometry(scene, w, headerPx * layout.horizon, headerPx * layout.arcTop, headerPx * layout.ground)
            if (scene.sunElevation > 1.0) Offset(g.x(scene.nowFraction), g.y(scene.sunElevation, scene.nowFraction))
            else Offset(w / 2f, headerPx * (layout.arcTop + layout.horizon) / 2f)
        }
        androidx.compose.runtime.SideEffect { app.focus = focus }
    }

    val elevation = scene.sunElevation.roundToInt()
    val desc = stringResource(if (elevation >= 0) R.string.sky_desc_up else R.string.sky_desc_down, f.number(abs(elevation))) + " " + stringResource(R.string.sky_scrub_hint)
    val totalPx = with(density) { height.toPx() }
    // (25 December 2026) The moment shown is a share of its day, and is told the new day's a frame after the new day's path
    // has come: at 00:00 the end of the day was drawn on the new path, and the Moon hopped to the next night's place and
    // back. What `shown` still has from before is not drawn on another day's path.
    val before = remember(today) { androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { shown.value } }

    // (25 December 2026) Where the Sun and the Moon stand, for the weather's words over them: with the sky's own movements
    // as the weather opens (the real sky's: TodayContent's RealSkyLayer; the medium and low skies': their layer below).
    val discs = remember { SkyDiscs() }
    val discLift = with(density) { wxSkyLift.toPx() }
    discs.placed = { d ->
        val o = wxOpen(); val y = scroll.value * o
        if (real != null) SkyDiscs.enlarged(d, 1f + o * discLift / (real.h * 0.6f).coerceAtLeast(1f), real.w, real.h, y)
        else SkyDiscs.raised(d, discLift * o, y)
    }
    Box(
        Modifier.fillMaxWidth().height(height).onSizeChanged { headerWidth = it.width }.onPlaced { discs.header = it }
            // (0.25) The Sun is dragged from one edge of the screen to the other, and its rising and setting stand near
            // the edges: there Android's back gesture took the drag and left the app (seen on an Android 15 emulator,
            // where a drag begun 12 dp from the edge closed Minhad). As a seek bar does, the sky keeps its drags: the
            // band over the horizon, as tall as Android allows an app to keep (200 dp), is taken out of the back gesture.
            .systemGestureExclusion { c ->
                val bottom = minOf(currentLayout.horizon * c.size.height + with(density) { 28.dp.toPx() }, c.size.height.toFloat())
                androidx.compose.ui.geometry.Rect(0f, (bottom - with(density) { 200.dp.toPx() }).coerceAtLeast(0f), c.size.width.toFloat(), bottom)
            }
            .pointerInput(rtl) {
            detectHorizontalDragGestures(
                onDragStart = { o ->
                    hintNow.value()
                    scrubbing = true
                    if (opening.value < 1f) scope.launch { opening.animateTo(1f, tween(220)) }
                    scrubNow.value(o.x, size.width.toFloat())
                },
                onDragEnd = { releaseNow.value() },
                onDragCancel = { releaseNow.value() },
            ) { change, _ -> change.consume(); scrubNow.value(change.position.x, size.width.toFloat()) }
        }.pointerInput(real != null) {
            // The real sky answers a touch: a breath of wind runs through the scene.
            if (real != null) detectTapGestures(onTap = { RealSky.gust() })
        },
    ) {
        // (0.18) The moment is read inside its own scope: a drag or the opening's sweep recomposes the sky, not the
        // whole header with its text at every frame.
        AtMoment(shown) { at ->
            val display = if (at.toFloat() == before && !scrubbing && !intro && !held && !shown.isRunning)
                androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { nowShown() }.toDouble() else at
            androidx.compose.runtime.SideEffect { OpeningSky.shownForTests = display }
            LivingSky(
                scene, layout, display = display, scrubbing = scrubbing || intro, page = page ?: c.background, description = desc,
                // (16 December 2026, the whole-app helper's dawn sheet) The medium and low skies stand still behind the
                // weather's cards as the real sky does, and go out of focus as they are scrolled: they went on up with the
                // page at half its pace, so the land rose into a sliver under the place's capsule over the page's colour,
                // their mist bands drawn out under it as silver smears (seen on an emulator under load, where Automatic
                // had stepped down to the medium sky). (The real sky's scene is its own layer, behind; nothing here moves it.)
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val o = if (real == null) wxOpen() else 0f
                    val up = -wxSkyLift.toPx() * wxOpen() + scroll.value * o
<<<<<<< rel/1226b
                    // (25 December 2026) By whole pixels: between two rows of the screen the land's last row showed as a thin
                    // dark line across the light page, with the weather open at night (Low, and Medium's painted lands).
=======
                    // (25 December 2026) By whole pixels: between two rows the low sky's land showed past its own melt, a
                    // hairline across the screen while the weather opened (Android 16, 100 of 255 levels at night).
>>>>>>> 6d591650
                    translationY = if (real == null) kotlin.math.round(up) else up
                    val r = 24.dp.toPx() * wxBlur() * o
                    renderEffect = if (r > 0.5f && android.os.Build.VERSION.SDK_INT >= 31) androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp) else null
                }, parallax = { scroll.value.toFloat() * (1f - (if (real == null) wxOpen() else 0f)) }, stillTime = previewSkyTime,
                opening = { opening.value }, real = real, simple = simple, pathFade = { 1f - wxOpen() }, covered = wxCovered, pageMelt = { 1f - WxMotion.weatherIn(wxOpen()) }, discs = discs,
            )
        }

        Column(
            Modifier.fillMaxWidth().padding(top = top + 6.dp - HeroTuning.up(top)).padding(horizontal = 20.dp)
                .onGloballyPositioned { c -> with(density) { textBottom = (c.boundsInParent().bottom - if (hero.caption || viewingToday) 0 else nowLinePx[0]).toDp() } }
                .graphicsLayer {
                alpha = (1f - scroll.value / (totalPx * 0.5f)).coerceIn(0f, 1f)
                translationY = scroll.value * 0.3f
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // (10 December 2026) With the weather open the weather's own capsule (PinnedPlace) takes over from this one in
            // the same place, without a move: this one steps back, and takes no touch while it is gone.
            val rtl = if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
            Box(Modifier.arrives(0, Opening.HEADER_AT, lift = 10.dp).graphicsLayer {
                // (10 December 2026, the owner: "the transition between the weather section and the prayer section ... some
                // choppiness, especially with the things disappearing".) The two capsules crossed in a fade, each half
                // seen half way, and the name dimmed as it changed hands. They are the same words (PlaceWords) in the same
                // place now: this one stays whole until the weather's is whole over it, and only then goes.
                val o = wxOpen(); alpha = (2f - o * 3f).coerceIn(0f, 1f) }
                .pointerInput(wxHolds) { if (wxHolds) awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } } }
                .then(if (wxHolds) Modifier.clearAndSetSemantics { } else Modifier)) { PlaceRow(u, f, onOpenLocation, onRefresh, slim = hero.slimPlace, startChip = startChip) }
            Spacer(Modifier.height(2.dp))
            // The next prayer; while the Sun is being drawn along its path, the moment it stands at takes its place.
            val awayState = animateFloatAsState(if (scrubbing) 1f else 0f, tween(NoorMotion.Standard), label = "scrub")
            val away by awayState
            // (0.18.2) Whether the readout is there, not how far it has come: the latter is read only in layers.
            val readout by remember { androidx.compose.runtime.derivedStateOf { awayState.value > 0f } }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                // (0.15: while another day is listed below, the sky's "now" steps back and says it is today's.)
                val elsewhere by animateFloatAsState(if (viewingToday) 0f else 1f, tween(NoorMotion.Standard), label = "elsewhere")
                Column(Modifier.fillMaxWidth().graphicsLayer { val o = wxOpen(); alpha = (1f - away * 2f).coerceIn(0f, 1f) * (1f - 0.45f * elsewhere) * (1f - o * 2.4f).coerceIn(0f, 1f); translationY = -12.dp.toPx() * away - 20.dp.toPx() * o
                    // (10 December 2026) The prayer's name and countdown lift away and draw back a little as the weather comes.
                    scaleX = 1f - 0.06f * o; scaleY = scaleX }, horizontalAlignment = Alignment.CenterHorizontally) {
                    // 0.9.7: − time left before a prayer; once it has come, + time since it for a while (Countdowns),
                    // then the next prayer's countdown. The notification shows the same.
                    val cd = com.noor.prayer.Countdowns.of(st, u.now, u.settings.elapsedAfterPrayer)
                    val shownAt = cd.event.at
                    val label = stringResource(when { !cd.elapsed -> R.string.next_prayer; cd.event.prayer == com.noor.prayer.Prayer.SHURUQ -> R.string.since_sunrise; else -> R.string.since_prayer })
                    val words = when {
                        !viewingToday -> stringResource(R.string.cd_today_now)
                        !cd.elapsed -> stringResource(R.string.cd_until, f.prayerNameUntil(cd.event.prayer, cd.event.date))
                        cd.event.prayer == com.noor.prayer.Prayer.SHURUQ -> stringResource(R.string.cd_since_sunrise)
                        else -> stringResource(R.string.cd_since, f.prayerName(cd.event.prayer, cd.event.date))
                    }
                    // (25 December 2026) Each part is given all it says ([NextShown]): what goes keeps its own time.
                    val next = NextShown(place, cd.event, f.prayerName(cd.event.prayer, cd.event.date), f.timeAt(shownAt, place.zone), label, words)
                    val title: @Composable (Boolean) -> Unit = { inline ->
                        NextChanges(next, "nextName", slide = true) { n ->
                            if (inline) PrayerTitle(n.name, f.arabic, hero.titleSize, time = n.time, spoken = n.spoken)
                            // (As wide as its half of the line: the name that goes and the one that comes both stand at its start.)
                            else Column(Modifier.fillMaxWidth()) {
                                PrayerTitle(n.name, f.arabic, hero.titleSize, spoken = n.spoken)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    SkyWords(n.time, style = MaterialTheme.typography.titleMedium.merge(Tabular).copy(shadow = SkyText.Shadow), color = Sky.OnSkySecondary)
                                }
                            }
                        }
                    }
                    val countdown: @Composable () -> Unit = {
                        NextChanges(next, "nextCountdown") { n -> LiveCountdown(st, clock, u.settings.elapsedAfterPrayer, f, hero.countdownMax, of = n.event) }
                    }
                    if (hero.sideBySide) Row(Modifier.fillMaxWidth().arrives(2, Opening.HEADER_AT, lift = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(0.85f)) { title(false) }
                        Box(Modifier.weight(1.15f)) { countdown() }
                    } else {
                        Box(Modifier.arrives(2, Opening.HEADER_AT, lift = 12.dp)) { title(true) }
                        Box(Modifier.arrives(4, Opening.HEADER_AT, lift = 22.dp)) { countdown() }
                        // 0.15: what the number counts, in words ("until Maghrib", "since Asr began"): a sign alone
                        // had to be learned, and "+15:21" read as a time of day.
                        // (There it stands closer under the digits, clear of the arch's top.)
                        if (hero.caption || !viewingToday) Box(Modifier.onSizeChanged { nowLinePx[0] = it.height }.offset(y = if (hero.caption) (-4).dp else (-11).dp).arrives(5, Opening.HEADER_AT, lift = 22.dp)) {
                            NextChanges(next, "nextWords") { n ->
                                SkyWords(n.words, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, letterSpacing = 0.sp, shadow = SkyText.Shadow),
                                    color = Sky.OnSkySecondary, maxLines = 1, modifier = Modifier.clearAndSetSemantics { semanticsTag = "counts:" + n.words })
                            }
                        }
                    }
                }
                if (readout) AtMoment(shown) { f0 ->
                    val at = caught?.second ?: scene.instantAt(f0).plusSeconds(30).truncatedTo(ChronoUnit.MINUTES)
                    ScrubReadout(
                        at = at, prayer = caught?.first, elevation = scene.elevationAt(f0), now = clock(), zone = place.zone, date = today, f = f, countdownMax = hero.countdownMax, titleSize = hero.titleSize, tight = !hero.caption,
                        modifier = Modifier.matchParentSize().graphicsLayer {
                            // (10 December 2026, the owner's "choppiness ... things disappearing") The countdown goes in the
                            // first half and the dragged moment comes in the second: two sets of digits were drawn over each
                            // other, each half seen.
                            alpha = (away * 2f - 1f).coerceIn(0f, 1f) * (1f - wxOpen()); translationY = 12.dp.toPx() * (1f - away) },
                    )
                }
            }
        }
        wxVeil?.invoke()
        // (25 December 2026) The land's melt into the weather's ground, still with the sky while the cards scroll, and that
        // ground on to where the cards' own sheet is whole (32 dp under their column's top, within [WxMelt.UNDER] of the header's foot).
        if (wxHero != null && real == null) Box(Modifier.matchParentSize().drawBehind {
            // (It comes as the cards do, whole when they are: at the way's own pace the light page lay between the land and the
            // whole cards as a pale band across the screen, 148 of 255 where it had been 60.)
            val o = wxOpen().coerceIn(0f, 1f); val come = WxMotion.weatherIn(o); val ground = wxGround()
            if (come <= 0f || ground.alpha <= 0f) return@drawBehind
            val still = scroll.value * o
            val landFoot = size.height + kotlin.math.round(still - wxSkyLift.toPx() * o); val from = landFoot - WxMelt.MELT.toPx()
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.5f to ground.copy(alpha = 0.45f), 0.92f to ground.copy(alpha = 0.95f), 0.98f to ground, 1f to ground, startY = from, endY = landFoot),
                topLeft = androidx.compose.ui.geometry.Offset(0f, from), size = androidx.compose.ui.geometry.Size(size.width, size.height + (if (come < 1f) WxMelt.PAGE else WxMelt.UNDER).toPx() + still - from), alpha = come)
        })
        // (0.36) The weather's words over the sky, under the place, where the next prayer stands (which steps back).
        // Outside the measured text, so the Sun's path does not move as they come in.
        val heroOrigin = if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f
        if (wxHero != null) AtMoment(shown) { f0 ->
            val away = held || scrubbing
            val at = if (away) current.instantAt(f0) else u.now
            // (10 December 2026) The hero's words start where the cards' words do (16 dp to the card, 16 dp inside it), as
            // Samsung's line up with its cards' (it was 24 dp).
            Box(Modifier.fillMaxWidth().then(wxFade).padding(top = wxWordsTop(top, height)).padding(horizontal = 22.dp).wrapContentHeight(Alignment.Top, unbounded = true)
                .graphicsLayer {
                    // (10 December 2026) The temperature grows out of the switch at the top start, where it was small,
                    // to its full size: from 62% and from above, on the opening's spring, as it comes into sight.
                    val o = wxOpen()
                    // (Measured on the owner's Samsung recording: its hero goes up with the cards, at their speed, and fades as
                    // it goes, to about a third when the page has moved 118 dp: gone by some 170 dp.)
                    alpha = (o * 1.25f).coerceIn(0f, 1f) * (1f - scroll.value / 170.dp.toPx()).coerceIn(0f, 1f)
                    // (10 December 2026, the owner: "a dark box ... initially it's not visible, but once you start scrolling
                    // down just a little bit, that black box starts becoming visible".) A layer that is part see-through is
                    // drawn apart, cut to its own box: the hero's soft shade, wider than the box, showed the box's edges.
                    // Its alpha is laid on each thing it draws instead, so the shade is never cut.
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val k = 0.62f + 0.38f * o
                    scaleX = k; scaleY = k
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(heroOrigin, 0f)
                    translationY = -(1f - o) * 44.dp.toPx() + scroll.value * 0.3f * (1f - o)
                }) { androidx.compose.runtime.CompositionLocalProvider(LocalSkyDiscs provides discs, LocalWxMeltTop provides wxMeltTop) { wxHero(at, away) { backToNow() } } }
        }
        // 0.15: the sky's gesture said once, where it is done, until it has been used (help in context, not a tour):
        // a capsule of glass low on the sky. It goes at the first drag and does not come back.
        // (Whether the opening is over, not where it is: read at every frame of it, it recomposed the header each frame.)
        val opened by remember { androidx.compose.runtime.derivedStateOf { opening.value >= 1f } }
        // (0.25, second review: not in a sky too short for it, where it sat on the date bar.)
        val hintShown = showScrubHint && !scrubbing && opened && !hero.sideBySide
        val hintState = animateFloatAsState(if (hintShown) 1f else 0f, tween(if (hintShown) 900 else 250), label = "scrubHint")
        val hintAlpha by hintState
        val hintThere by remember { androidx.compose.runtime.derivedStateOf { hintState.value > 0.01f } }
        // (0.27 review) Between the path's night ends where they come down beside it (the Fajr and Isha marks, the Sun's
        // ring on them): until then it lay across them. On two lines if that is narrower than one; not at all where
        // even two do not fit (a narrow night, far north in winter: it is a hint, and the sky is there to be dragged).
        // (22 December 2026, the lead: with the horizon lowered the capsule cut across the line and touched the Shuruq and
        // Maghrib marks.) Clear of the whole line and of every mark where they pass through its band (ScrubHint.room).
        val hintAt = remember(scene, layout, headerPx, headerWidth) {
            if (headerWidth == 0) null else ScrubHint.place(scene, layout, headerPx, headerWidth.toFloat(), density.density, with(density) { hero.hintBottom.toPx() })
        }
        // (0.21) Up to 15% larger with the phone's text size, no further: at 1.5 the hint lost its last word ("Sun").
        val grow = com.noor.app.ui.components.limitedGrowth()
        // (Polish hunt, 16 December 2026) Where its two lines are not enough (Urdu's longer hint at 1.3 lost its last
        // words, "انگلی پھیریں"), set a little smaller before anything is cut. Where it fits, its size as before.
        val hintStyle = ScrubHint.style(MaterialTheme.typography.labelLarge, grow).copy(color = Sky.OnSky)
        val hintText = stringResource(R.string.sky_scrub_hint_short)
        val hintMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
        // (22 December 2026) Its room is now only what lies between the line's two sides, 120 dp at the least: the words
        // at their smallest must still fit on two lines (measured here, in this language and text size); with the hand
        // beside them where that fits too. Where nothing fits, no hint rather than a cut one.
        val hintIcon: Boolean? = remember(hintAt, hintText, hintStyle, density) {
            hintAt?.let { ScrubHint.withHand(hintMeasurer, hintText, hintStyle, with(density) { it.width().toDp().value }, density) }
        }
        if (hintThere && hintAt != null && hintIcon != null) Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (headerPx - hintAt.bottom).toDp() })
                .width(with(density) { hintAt.width().toDp() }).heightIn(max = ScrubHint.BAND_DP.dp)
                .absoluteOffset(x = with(density) { ((hintAt.left + hintAt.right) / 2f - headerWidth / 2f).toDp() }),
            contentAlignment = Alignment.Center,
        ) { Row(
            Modifier.graphicsLayer { alpha = hintAlpha }
                .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.28f)).border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 5.dp).clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // (22 December 2026) In a narrow room (between the line's ends low in a winter sky) the words alone, so they
            // keep their size.
            if (hintIcon) {
                Icon(Icons.Rounded.SwipeRight, null, tint = Sky.OnSky, modifier = Modifier.size(16.dp).graphicsLayer { if (rtl) scaleX = -1f })
                Spacer(Modifier.width(8.dp))
            }
            androidx.compose.foundation.text.BasicText(hintText, style = hintStyle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = hintStyle.fontSize * 0.75f, maxFontSize = hintStyle.fontSize, stepSize = 0.5.sp))
        } }
    }
}

/** (25 December 2026) All the head says of the prayer it counts to (or from): what belongs together changes together. */
private data class NextShown(val place: ResolvedPlace, val event: com.noor.prayer.TimedEvent, val name: String, val time: String, val spoken: String, val words: String)

/**
 * (25 December 2026) One part of the head (the name with its time, the countdown, the words under it) as it goes on to
 * another prayer: the old goes whole, with its own time and number, and then the new comes. All parts are given the same
 * [next] in the same frame and keep the same time, so no prayer's name ever stands beside another's time (filmed after a
 * change of place: "Asr · 5:40 PM" over "−1427:49"; and so half an hour after every prayer). Each second is given
 * [TICK_LEAD_MS] ahead: the old goes in just that time, its last number right to the end, and the new comes on the second.
 * Within one prayer nothing here moves: the digits roll by themselves, and words change as they did.
 *
 * All of it is new at once with another place, as the place's name above it is (its name never stands over the times of
 * the place just left), and where Android's animations are off.
 */
@Composable
private fun NextChanges(next: NextShown, label: String, slide: Boolean = false, content: @Composable (NextShown) -> Unit) =
    androidx.compose.runtime.key(next.place, next.event.takeIf { !com.noor.app.ui.components.LocalAmbientMotion.current }) {
        AnimatedContent(next, contentKey = { it.event }, contentAlignment = Alignment.TopCenter, transitionSpec = {
            val out = TICK_LEAD_MS.toInt()
            val come = fadeIn(tween(NoorMotion.Standard, delayMillis = out))
            (if (slide) come + slideInVertically(tween(NoorMotion.Standard, delayMillis = out, easing = NoorMotion.Ease)) { it / 3 } else come) togetherWith fadeOut(tween(out)) using null
        }, label = label) { content(it) }
    }

/**
 * The next prayer's name in the user's language (Kufi in Arabic), with its time beside it on the same line, so the
 * countdown and the sky get the height. [spoken] (e.g. "Next prayer") is read out first by TalkBack.
 */
@Composable
private fun PrayerTitle(name: String, arabic: Boolean, size: Float, time: String? = null, spoken: String? = null) {
    val comma = spokenComma()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {
        heading()
        if (spoken != null) contentDescription = listOfNotNull(spoken, name, time).joinToString(comma)
    }) {
        SkyWords(name, style = (if (arabic) MaterialTheme.typography.headlineMedium.copy(fontFamily = Kufi, fontSize = (size + 2).sp, lineBreak = com.noor.app.ui.theme.KufiBreak)
            else MaterialTheme.typography.headlineMedium.copy(fontSize = size.sp, fontWeight = FontWeight.SemiBold).tight(name, (-0.4).sp)).copy(shadow = SkyText.Shadow), color = Sky.OnSky)
        if (time != null) {
            SkyWords("  ·  ", style = MaterialTheme.typography.titleMedium.copy(shadow = SkyText.Shadow), color = Sky.OnSkyMuted)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SkyWords(time, style = MaterialTheme.typography.titleLarge.merge(Tabular).copy(fontSize = (size * 0.68f).sp, fontWeight = FontWeight.Normal, shadow = SkyText.Shadow),
                    color = Sky.OnSkySecondary, maxLines = 1)
            }
        }
    }
}

/**
 * Where the user has drawn the Sun to: the prayer it has caught on (or how high the Sun stands), the clock time there,
 * large, and how long ago or how far ahead that is.
 */
@Composable
private fun ScrubReadout(
    at: java.time.Instant, prayer: Prayer?, elevation: Double, now: java.time.Instant, zone: java.time.ZoneId, date: LocalDate, f: Formatter,
    countdownMax: Float, titleSize: Float, modifier: Modifier = Modifier,
    /** (0.25) The place it stands in has no line of words under the countdown (a short sky): the time a size smaller, so its three lines still fit. */
    tight: Boolean = false,
) {
    // (0.22) The readout takes the place of the next prayer, its countdown and its words, and has their three lines and
    // no more: the prayer the Sun is on, or else how high the Sun stands, in the title's line; the time in the
    // countdown's; how far it is from now in the words' line. Until 0.22 it kept an empty line for a prayer's name
    // under the Sun's height and was taller than the place it stands in: its last line ran out of the header and was
    // cut through, half hidden (the owner's screenshot, 18 November 2026).
    Column(modifier.testTag("scrub_readout"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.height((titleSize * 1.4f).dp), contentAlignment = Alignment.Center) {
            if (prayer != null) PrayerTitle(f.prayerName(prayer, date), f.arabic, titleSize)
            else {
                val whole = abs(elevation.roundToInt())
                val deg = f.number(whole)
                // (0.32 review) Within half a degree of the horizon it says so, never "0° below the horizon".
                SkyWords(
                    (if (whole == 0) stringResource(R.string.sky_sun_on_horizon)
                    else if (elevation >= 0) stringResource(R.string.sky_sun_above, deg) else stringResource(R.string.sky_sun_below, deg)).uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold, shadow = SkyText.Shadow), color = Sky.OnSkyMuted,
                    maxLines = 1,
                )
            }
        }
        val size = (countdownMax * if (tight) 0.64f else 0.86f).sp
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // (0.30) Of one width whatever the time, so it does not slide sideways as the Sun is dragged (SteadyTime).
            SteadyTime(at, zone, f, MaterialTheme.typography.displayLarge.merge(Tabular).copy(fontSize = size, lineHeight = size * 1.1f,
                fontWeight = FontWeight.Light, shadow = SkyText.Shadow, color = Sky.OnSky), tight = (-2).sp)
        }
        val d = scrubOffset(now, at)
        SkyWords(
            when {
                abs(d.toMinutes()) < 1 -> stringResource(R.string.now)
                d.isNegative -> stringResource(R.string.time_ago, durationText(d.negated(), f))
                else -> stringResource(R.string.today_in, durationText(d, f))
            },
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 16.sp, letterSpacing = 0.sp, shadow = SkyText.Shadow),
            color = if (prayer != null) Sky.GoldOnSky else Sky.OnSkySecondary, maxLines = 1,
        )
    }
}

/**
 * (0.33) How far the time the Sun is dragged to ([at], a whole minute: the minute shown, or a prayer's) is from now, as
 * the clocks show them: minute to minute. Until 0.32 it was from the clock to the second, rounded up (the "in 2 h 5 min"
 * of the next prayer's row, right for a time to come): a time already gone read a minute too far ("2 min ago" for 9:59
 * at 10:00:20), and the next minute's read "Now" for most of the minute (10:01 at 10:00:20).
 */
internal fun scrubOffset(now: java.time.Instant, at: java.time.Instant): Duration =
    Duration.between(now.truncatedTo(ChronoUnit.MINUTES), at.truncatedTo(ChronoUnit.MINUTES))

/**
 * The soft detent round each prayer mark while the Sun is dragged: within [radius] of a mark (less where marks are
 * close, so neighbouring detents meet without a gap) the finger's position is eased towards the mark; in the inner
 * part the Sun rests exactly on it (and the prayer is "caught"). The mapping is continuous and never runs backwards.
 */
internal class SkyDetent(val x: Float, val caught: Pair<Prayer, java.time.Instant>?) {
    companion object {
        private const val REST = 0.4f
        fun of(marks: List<Pair<Pair<Prayer, java.time.Instant>, Float>>, x: Float, radius: Float): SkyDetent {
            val sorted = marks.sortedBy { it.second }
            val i = sorted.indices.minByOrNull { abs(sorted[it].second - x) } ?: return SkyDetent(x, null)
            val m = sorted[i].second
            val gapLeft = if (i > 0) abs(m - sorted[i - 1].second) else Float.MAX_VALUE
            val gapRight = if (i < sorted.size - 1) abs(sorted[i + 1].second - m) else Float.MAX_VALUE
            val r = minOf(radius, gapLeft / 2f, gapRight / 2f)
            val d = x - m
            if (r <= 0f || abs(d) >= r) return SkyDetent(x, null)
            val t = abs(d) / r
            if (t <= REST) return SkyDetent(m, sorted[i].first)
            val u = (t - REST) / (1f - REST)
            return SkyDetent(m + kotlin.math.sign(d) * r * u * u, null)
        }
    }
}

/** The sky's sweep in the opening (0.9.6; since 0.14 a part of the app's opening, which decides when it runs). */
internal object OpeningSky {
    /** Moves off gently and settles slowly. */
    val Ease = androidx.compose.animation.core.CubicBezierEasing(0.45f, 0f, 0.15f, 1f)

    /** Where the run starts: the beginning of the current prayer's time, but at least 50 minutes and at most 6 hours back. */
    fun startFraction(scene: SkyScene): Float {
        val now = scene.nowFraction
        val prev = scene.events.map { scene.path.fraction(it.second) }.filter { it < now }.maxOrNull() ?: (now - 3.0 / 24)
        return prev.coerceIn(now - 6.0 / 24, now - 50.0 / 1440).coerceAtLeast(0.0).toFloat()
    }

    /** How long the sweep waits for the state of this moment after a return, at most. */
    const val FRESH_WAIT_MS = 2_000L

    /** Waits (at most [FRESH_WAIT_MS]) until the screen has the state of this moment (read from snapshot state). */
    suspend fun awaitFresh(fresh: () -> Boolean) {
        if (fresh()) return
        kotlinx.coroutines.withTimeoutOrNull(FRESH_WAIT_MS) { snapshotFlow { fresh() }.first { it } }
    }

    /** The moment of the day the home sky last showed (for tests). */
    @Volatile internal var shownForTests: Double = Double.NaN

    /** Extra seconds of cloud drift during the opening: fast at first, none added by the end (so nothing jumps). */
    fun cloudLapse(p: Float): Float { val q = 1f - p.coerceIn(0f, 1f); return 45f * (1f - q * q * q) - 45f }
}

/** A soft shadow under text on the sky, so white stays crisp on the palest noon sky. */
private object SkyText {
    /** Over the real sky (0.10) clouds may stand behind the text: its shadow is deeper there. */
    var real = false
    private val soft = androidx.compose.ui.graphics.Shadow(Color(0x40081530), Offset(0f, 1.5f), 10f)
    private val deep = androidx.compose.ui.graphics.Shadow(Color(0x8C050A18), Offset(0f, 1.5f), 16f)
    /** (0.27 review) The Moon behind the text: a soft dark halo round each letter, so the Moon does not cut through them. */
    private val halo = androidx.compose.ui.graphics.Shadow(Color(0xC0050A18), Offset.Zero, 24f)
    val textBottomPx = androidx.compose.runtime.mutableFloatStateOf(0f)
    val dp = androidx.compose.runtime.mutableFloatStateOf(1f)
    /** The Moon's disc reaches up behind the text (derived: its readers are told when it turns, not at every frame of a drag). */
    private val moonBehind = androidx.compose.runtime.derivedStateOf {
        MoonLook.shown.value?.let { m -> m.y - m.radius < textBottomPx.floatValue } == true
    }
    val Shadow get() = if (moonBehind.value) halo else if (real) deep else soft

    /** (25 December 2026) How pale a day's sky stands behind the letters, 0 (the Sun is down: nothing is added) to 1. */
    val pale = androidx.compose.runtime.mutableFloatStateOf(0f)
}

/** How pale the sky behind the header is, 0..1, for the Sun's height in degrees; in twentieths, so a drag does not draw the letters at each frame. */
internal fun dayPaleness(elevation: Double): Float {
    val t = ((elevation + 2.0) / 12.0).coerceIn(0.0, 1.0)
    return (t * t * (3 - 2 * t) * 20).roundToInt() / 20f
}

/**
 * Text on the sky. (25 December 2026) By day white letters on white cloud had 1.3 to 2.4 to 1 at their edges. The sky keeps
 * its light (the owner, 0.12: its darkened clouds were bland); the letters get a second, tight shade under the soft one, as
 * strong as the sky is pale and none once the Sun is down. [share]: how much of it, less for half-transparent letters,
 * through which it shows.
 */
@Composable
private fun SkyWords(
    text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE, softWrap: Boolean = true, textAlign: TextAlign? = null, share: Float = 1f,
) {
    val laid = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
    Text(text, style = style, color = color, maxLines = maxLines, softWrap = softWrap, textAlign = textAlign, onTextLayout = { laid[0] = it },
        modifier = modifier.drawBehind {
            val a = 0.70f * share * SkyText.pale.floatValue
            val l = laid[0]
            // (The letters themselves all but unseen: a shade that is not solid keeps its own strength.)
            if (a > 0.01f && l != null) drawText(l, color = Color.White.copy(alpha = 0.004f),
                shadow = androidx.compose.ui.graphics.Shadow(Color(0xFF050A18).copy(alpha = a), Offset(0f, 1f), 3.dp.toPx()))
        })
}

/**
 * (0.19) The scenery the medium and low graphics draw: the real sky's own ([com.noor.app.sky.Biome]), so every level of
 * graphics shows the same scenery (until 0.18 the 0.9 sky chose by rules of its own). 0.30: the user's choice alone.
 */
internal fun terrainFor(s: com.noor.app.data.Scenery): Terrain = Terrain.of(com.noor.app.sky.Biome.of(s))

/** "−1:10:34" before a prayer, "+04:12" after it (0.9.7): a true minus sign, the same in both languages, as in the notification. */
internal fun countdownText(c: com.noor.prayer.Countdown, f: Formatter): String = (if (c.elapsed) "+" else "\u2212") + f.timer(c.duration)

/**
 * (0.18.2) The countdown, worked out from the clock in a scope of its own: only it is composed again each second.
 * [of]: the prayer it counts to or from. Once the head has gone on to another ([NextChanges]), this one goes on with its
 * own count while it goes, and stays at the last number where its time is up.
 */
@Composable
private fun LiveCountdown(st: com.noor.prayer.ScheduleState, clock: () -> java.time.Instant, elapsedAfter: Boolean, f: Formatter, maxSp: Float, of: com.noor.prayer.TimedEvent) {
    val t = clock()
    val now = com.noor.prayer.Countdowns.of(st, t, elapsedAfter)
    val last = remember { arrayOfNulls<com.noor.prayer.Countdown>(1) }
    val own = last[0]
    val shown = when {
        now.event == of || own == null -> now
        !t.isBefore(own.changesAt) || own.elapsed && t.isBefore(of.at) -> own
        else -> own.copy(duration = if (own.elapsed) java.time.Duration.between(of.at, t) else com.noor.prayer.Countdowns.timeLeft(t, of.at))
    }
    androidx.compose.runtime.SideEffect { last[0] = shown }
    Countdown(countdownText(shown, f), maxSp)
}

/** "2:10" large, ":39" quieter; the changing digits roll into place. Fitted to the width, so it never wraps. */
@Composable
internal fun Countdown(text: String, maxSp: Float) {
    // (25 December 2026) A second that comes while the last one is still rolling (the phone stood still and drew nothing in
    // between) stands at once, whole: the digit still on its way out was taken away, and it read "−1:52:0" for a picture.
    val roll = remember { Roll(text) }
    roll.to(text)
    androidx.compose.runtime.LaunchedEffect(text) {
        androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(NoorMotion.Standard)) { _, _ -> }
        roll.over = true
    }
    val cut = text.lastIndexOf(':').takeIf { it > 0 } ?: text.length
    val main = text.substring(0, cut)
    val secs = text.substring(cut)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // About 0.56 em per digit in Plex Light with tabular figures (colons narrower); keep a margin.
        val digits = text.count { it.isDigit() } + text.count { !it.isDigit() } * 0.45f
        val fit = (maxWidth.value / (digits * 0.58f)).coerceAtMost(maxSp)
        val scale = LocalDensity.current.fontScale
        val size = (fit / scale.coerceAtLeast(1f)).coerceAtLeast(40f).sp
        val style = MaterialTheme.typography.displayLarge.merge(Tabular).copy(fontSize = size, fontWeight = FontWeight.Light,
            lineHeight = size * 1.1f, shadow = SkyText.Shadow)
        val tight = (-2.5).sp
        // Numbers read left to right in Arabic too; only the block's position follows the layout direction.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // (One thing for TalkBack, read as a time: its digits are drawn one by one only so that they can roll.)
            androidx.compose.runtime.key(roll.anew) { Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.clearAndSetSemantics { contentDescription = text; semanticsTag = "countdown" }) {
                // (0.30) Every digit in a slot of one width (the widest digit's), so the block never changes width as
                // the digits change: the Arabic-Indic digits are not tabular in Plex (from 254 to 617 units wide), and
                // the countdown slid sideways at every tick (the owner, 29 November 2026: "the timer shifts to the left").
                // (Polish hunt, 16 December 2026) But in slots made for ٣ (617 units) the narrow ١ and ٠ (254) stood apart,
                // "− ١ ٦ : ٤ ٩" (Plex has no tabular Arabic-Indic digits: "tnum" does nothing there). Now the room is kept
                // for the block, not for each digit: the hours and minutes stand close together, as written, at the end of
                // a box as wide as the slots were (toward the seconds), and the seconds close after their colon at the
                // start of theirs. The block's edges never move (HomeSteadyDesignTest); when a digit rolls to one of
                // another width, the digits before it ease over (AnimatedContent's SizeTransform), within the box.
                // Western digits are all 600 units: nothing changes for them.
                val slot = digitSlot(style, text, tight)
                Box(Modifier.width(slotsWidth(style, main, slot, tight)), contentAlignment = Alignment.BottomEnd) {
                    RollingText(main, style.copy(color = Sky.OnSky), null, tight)
                }
                RollingText(secs, style.copy(color = Sky.OnSky.copy(alpha = 0.5f)), slot, tight)
            } }
        }
    }
}

/** The countdown's [text] and whether its digits' last roll is [over]; [anew]: how often a text came before it was. */
private class Roll(private var text: String) {
    var over = true
    var anew = 0
        private set
    fun to(t: String) { if (t == text) return; if (!over) anew++; text = t; over = false }
}

/**
 * (0.30) The width of the widest digit in [style] (its own numerals: Western or Arabic-Indic), for slots of one width.
 * Plex's Western digits are all 600 units; its Arabic-Indic ones run from 254 (١) to 617 (٣).
 */
@Composable
private fun digitSlot(style: androidx.compose.ui.text.TextStyle, text: String, tight: androidx.compose.ui.unit.TextUnit): androidx.compose.ui.unit.Dp {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val plain = style.copy(shadow = null, color = Color.White)
    val arabicIndic = text.any { it in '\u0660'..'\u0669' }
    return remember(plain, density, arabicIndic, tight) {
        val digits = if (arabicIndic) "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669" else "0123456789"
        with(density) { digits.maxOf { measurer.measure(it.toString(), plain.tight(it.toString(), tight), maxLines = 1).size.width }.toDp() }
    }
}

/** How wide [text] is with each digit as wide as [slot] (the widest digit) and the rest as they are: the same for any digits. */
@Composable
private fun slotsWidth(style: androidx.compose.ui.text.TextStyle, text: String, slot: androidx.compose.ui.unit.Dp, tight: androidx.compose.ui.unit.TextUnit): androidx.compose.ui.unit.Dp {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val plain = style.copy(shadow = null, color = Color.White)
    val others = text.filterNot(::isDigitChar)
    val digits = text.count(::isDigitChar)
    val rest = remember(plain, density, others, tight) {
        with(density) { others.sumOf { measurer.measure(it.toString(), plain.tight(it.toString(), tight), maxLines = 1).size.width }.toDp() }
    }
    return rest + slot * digits
}

/** Whether [ch] is a digit the app writes (Western or Arabic-Indic). */
private fun isDigitChar(ch: Char) = ch in '0'..'9' || ch in '\u0660'..'\u0669' || ch in '\u06F0'..'\u06F9'

@Composable
private fun RollingText(text: String, style: androidx.compose.ui.text.TextStyle, slot: androidx.compose.ui.unit.Dp?, tight: androidx.compose.ui.unit.TextUnit) {
    // (Polish hunt, 16 December 2026) The seconds (given a [slot]): their digits stand close together straight after the
    // colon, as they are written, in a box as wide as that many of the widest digit, so the block's width still never
    // changes with the digits. In slots of their own the narrow Arabic-Indic digits stood apart, ":  ٤١", "٢   ٠"
    // (Plex's ١ and ٠ are 255 units, its ٣ 617, and Plex has no tabular Arabic-Indic digits: "tnum" does nothing there).
    // At a tick only the last digit rolls, where it is; it moves over only when the digit before it rolls too (once in
    // ten seconds), eased. Western digits are all 600 units: nothing changes for them.
    val run = if (slot == null) 0 else text.takeLastWhile(::isDigitChar).length
    Row(verticalAlignment = Alignment.Bottom) {
        text.substring(0, text.length - run).forEachIndexed { i, ch -> RollingChar(ch, style, i, tight) }
        if (run > 0 && slot != null) Box(Modifier.width(slot * run), contentAlignment = Alignment.BottomStart) {
            Row(verticalAlignment = Alignment.Bottom) {
                text.takeLast(run).forEachIndexed { i, ch -> RollingChar(ch, style, text.length - run + i, tight) }
            }
        }
    }
}

/** One character that rolls to its next value; its width eases to the new one (AnimatedContent's SizeTransform). */
@Composable
private fun RollingChar(ch: Char, style: androidx.compose.ui.text.TextStyle, i: Int, tight: androidx.compose.ui.unit.TextUnit) {
    AnimatedContent(ch, contentAlignment = Alignment.BottomCenter, transitionSpec = {
        (slideInVertically(tween(NoorMotion.Standard, easing = NoorMotion.Ease)) { -it / 3 } + fadeIn(tween(NoorMotion.Standard))) togetherWith
            (slideOutVertically(tween(NoorMotion.Standard, easing = NoorMotion.Ease)) { it / 3 } + fadeOut(tween(NoorMotion.Quick))) using SizeTransform(clip = false)
    }, label = "digit$i") { d -> SkyWords(d.toString(), style = style.tight(d.toString(), tight), maxLines = 1, softWrap = false, share = if (style.color.alpha < 0.6f) 0.5f else 1f) }
}

/**
 * (0.30) A clock time ("9:41 AM", "21:41", "٩:٤١ م") whose width never changes: the hour right-aligned in its two digit
 * slots, each digit in a slot of its own, the AM/PM in a slot as wide as the wider of the two. While the Sun is dragged
 * through the day the readout's time changed width at 10:00, at noon and at 1:00 (a digit more or less, "AM" and "PM" of
 * different widths, and in Arabic "ص" twice as wide as "م"), and, centred, the whole time slid sideways (the owner, 29
 * November 2026: "when I ... scroll through the day, for some reason the timer shifts to the left"). Only the digits
 * change; the colon and the minutes stand still.
 *
 * (0.32) And it stands in the middle. 0.30 kept it still by keeping room for the widest form at both ends, and centred
 * that room: what is drawn stood off the middle by half of what was not used. In Arabic "م" (the afternoon and evening)
 * is less than half as wide as "ص", and drawn as large as the digits it left a third of a digit's width unused on the
 * right: from noon on the time stood well left of the middle, the most at 10, 11 and 12 PM (the owner, 29 November 2026:
 * "when I have the phone's or the app's language in Arabic, when I scroll through the day, the timer is shifted to the
 * left"). Now: the AM/PM is drawn small, on the digits' line (as the day's rows below write it, "5:15 AM"), so the two
 * differ by little; the hour's first slot is only as wide as the digits that can stand there (a 1 in the 12-hour clock:
 * the Arabic-Indic ١ is less than half as wide as ٣); and the whole is set off by the one amount that leaves the drawn
 * time closest to the middle whatever the time (half-way between its two extremes). Still nothing moves while the Sun is
 * dragged. `HomeSteadyDesignTest` measures both, on the drawn pixels, in every combination of language and digits.
 */
@Composable
private fun SteadyTime(at: java.time.Instant, zone: java.time.ZoneId, f: Formatter, style: androidx.compose.ui.text.TextStyle, tight: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    val z = at.atZone(zone)
    val (t, suffix) = f.time(z.hour * 60 + z.minute)
    val slot = digitSlot(style, t, tight)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val plain = style.copy(shadow = null, color = Color.White).tight(t, tight)
    val small = style.copy(fontSize = style.fontSize * STEADY_SUFFIX, lineHeight = style.lineHeight * STEADY_SUFFIX, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val arabicIndic = t.any { it in '٠'..'٩' }
    val twelve = suffix != null
    // (The hour's first slot, the AM/PM's slot and the gap before it, and how far the whole is set off: px.)
    val fit = remember(plain, small, density, f.arabic, arabicIndic, twelve, slot) {
        fun w(text: String, st: androidx.compose.ui.text.TextStyle) = measurer.measure(text, st.copy(shadow = null, color = Color.White), maxLines = 1).size.width.toFloat()
        val zero = if (arabicIndic) '٠' else '0'
        // (As wide as the digit's own ink and a little room either side, not its tabular advance: Plex's 1 is as wide as
        // its 8 in figures, and the hour's empty first slot, before 1 to 9 o'clock, stood half a digit of nothing to the
        // left of the time.)
        fun ink(text: String) = measurer.measure(text, plain, maxLines = 1).multiParagraph.getPathForRange(0, text.length).getBounds().width
        val tens = (if (twelve) listOf(1) else listOf(0, 1, 2)).maxOf { d -> val c = (zero + d).toString(); minOf(w(c, plain), ink(c) + 0.25f * w(c, plain)) }
        val am = f.time(0).second; val pm = f.time(12 * 60).second
        val wa = am?.let { w(it, small) } ?: 0f; val wp = pm?.let { w(it, small) } ?: 0f
        val suffixW = maxOf(wa, wp)
        val gap = if (twelve) w(" ", plain.tight(" ", tight)) * 0.6f else 0f
        // How far off the middle what is drawn stands, for each form: (room unused on the left - on the right) / 2, measured
        // to the letters' own ink, not their boxes (a glyph's side bearings are room unused too; balanced on the boxes, the
        // time still stood 3% off the middle in Arabic with Western digits, HomeSteadyDesignTest). On the left: the hour's
        // first digit (1, in its slot), or the empty slot and the ink of the one digit after it (1 to 9); on the right:
        // what the AM/PM, in the middle of its slot, leaves of it. (Set at the slot's start, as first written, all of the
        // narrower "م"'s unused room was on the right: the time stood 3.6% of the screen's width off the middle at 6:30.)
        fun edges(text: String, st: androidx.compose.ui.text.TextStyle, box: Float): Pair<Float, Float> {
            val m = measurer.measure(text, st.copy(shadow = null, color = Color.White), maxLines = 1)
            val b = m.multiParagraph.getPathForRange(0, text.length).getBounds()
            val start = (box - m.size.width) / 2f
            return (start + b.left) to (start + b.right)
        }
        val off = if (!twelve) listOf(0f) else {
            val slotPx = with(density) { slot.toPx() }
            val lefts = listOf(edges((zero + 1).toString(), plain, tens).first) + (1..9).map { d -> tens + edges((zero + d).toString(), plain, slotPx).first }
            val rights = listOfNotNull(am, pm).map { sfx -> suffixW - edges(sfx, small, suffixW).second }
            lefts.flatMap { l -> rights.map { r -> (l - r) / 2f } }
        }
        floatArrayOf(tens, suffixW, gap, -(off.max() + off.min()) / 2f)
    }
    val cut = t.indexOf(':').takeIf { it >= 0 } ?: t.length
    val hour = t.substring(0, cut)
    val rest = t.substring(cut)
    with(density) {
        Row(modifier.offset(x = fit[3].toDp()).clearAndSetSemantics { contentDescription = if (suffix == null) t else "$t $suffix"; semanticsTag = "scrub_time" }) {
            // (Every part on the digits' line, the small AM/PM too.)
            @Composable fun ch(c: Char, width: androidx.compose.ui.unit.Dp? = if (isDigitChar(c)) slot else null) =
                SkyWords(c.toString(), style = style.tight(c.toString(), tight), maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                    modifier = Modifier.alignByBaseline().then(if (width != null) Modifier.width(width) else Modifier))
            // (The hour's first slot is narrower than the digit's advance: a Text given less than its width is laid out from
            // its start and clipped at the slot's end. Centred over the slot, unbounded, its ink stands where `fit` reckons.)
            if (hour.length >= 2) Box(Modifier.alignByBaseline().width(fit[0].toDp())) {
                SkyWords(hour[0].toString(), style = style.tight(hour[0].toString(), tight), maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.Center).wrapContentWidth(unbounded = true))
            }
            else Spacer(Modifier.width(fit[0].toDp()))
            hour.lastOrNull()?.let { ch(it) }
            rest.forEach { ch(it) }
            if (suffix != null) {
                Spacer(Modifier.width(fit[2].toDp()))
                SkyWords(suffix, style = small, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.alignByBaseline().width(fit[1].toDp()))
            }
        }
    }
}

/** (0.32) The AM/PM of the dragged-to time, as a share of its digits' size. */
private const val STEADY_SUFFIX = 0.38f

/**
 * Where the times are for: a small glass capsule on the sky (flag, place, a chevron), and (0.34) beside it, on its
 * leading side, the locate button ([LocateButton]: "where am I now"; [onRefresh]).
 */
@Composable
private fun PlaceRow(u: TodayUi, f: Formatter, onOpenLocation: () -> Unit, onRefresh: () -> Unit, slim: Boolean = false, startChip: () -> Int = { 0 }) {
    val place = u.place ?: return
    val label = stringResource(if (place.fromGps) R.string.loc_label_auto else R.string.loc_label_manual)
    val comma = spokenComma()
    // (10 December 2026, the owner's recording: "incorporate the refresh location feature inside when you press the location
    // name, because I feel like the top of the app is too cluttered. Plus, I want some consistency. Like, the location
    // name is always in the middle top section.") The locate button beside the capsule is gone: a touch on the capsule
    // offers "Update to my current location" and "Change location". The capsule stays in the middle, where the weather's
    // place stands too (PlaceCapsule).
    var menu by remember { mutableStateOf(false) }
    val busyWords = stringResource(R.string.locate_busy)
    androidx.compose.ui.layout.Layout(content = {
        // (10 December 2026) Seen as tall as every control on the sky line (SkyBar.FACE, was 44 dp), in their glass and
        // edge; touched in the line's 48 dp box.
        Box {
        // (10 December 2026, the owner: "not much consistency with the way that Madinat al Matar looks" on the two
        // pages.) The very words the weather shows (PlaceWords): no capsule of glass, no flag, no chevron; its pin turns
        // into a spinner while the phone's position is looked for.
        val placeName = place.name(com.noor.app.ui.components.uiLang())
        Box(
            Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                role = androidx.compose.ui.semantics.Role.Button, onClickLabel = stringResource(R.string.change_location), onClick = com.noor.app.ui.components.withTick { menu = true })
                .testTag("place_pill").height(if (slim) 40.dp else 48.dp)
                .semantics(mergeDescendants = true) { contentDescription = placeName + comma + label; if (u.refreshing) stateDescription = busyWords },
            contentAlignment = Alignment.Center,
        ) {
            com.noor.app.ui.weather.PlaceWords(placeName, busy = u.refreshing)
        }
        PlaceMenu(menu, { menu = false }, u.refreshing, onRefresh, onOpenLocation)
        }
    }, modifier = Modifier.fillMaxWidth().height(if (slim) 40.dp else 48.dp)) { items, c ->
        val w = c.maxWidth; val h = c.maxHeight
        val pill = items[0].measure(androidx.compose.ui.unit.Constraints(maxWidth = PlaceSpot.width(w, startChip(), this), maxHeight = h))
        val x0 = PlaceSpot.x(w, pill.width, startChip(), this)
        layout(w, h) { pill.placeRelative(x0, ((h - pill.height) / 2f).roundToInt()) }
    }
}

/**
 * (10 December 2026) Where the place's capsule stands on the sky line, the same on the prayers and on the weather: in the
 * middle, 52 dp clear of either side; where a capsule at the line's start ([chip] px wide: the degrees, or the way back
 * from the weather) would be reached, after it with 8 dp between, and shortened with dots only where even that is no room.
 */
internal object PlaceSpot {
    // (10 December 2026, the owner, in English: "my location's name seems to get cut off early, even though there's
    // obviously some space available" on the weather.) [endFree]: nothing stands at the line's end (the weather's line):
    // the name may go on to its end, still centred while it can be.
    fun width(w: Int, chip: Int, d: androidx.compose.ui.unit.Density, endFree: Boolean = false): Int = with(d) {
        val side = 52.dp.roundToPx(); val lead = if (chip > 0) chip + 4.dp.roundToPx() else side
        (w - lead - (if (endFree) 0 else side)).coerceAtLeast(0)
    }
    /** Its start, from the line's start side (placed relative: mirrored in Arabic). */
    fun x(w: Int, pill: Int, chip: Int, d: androidx.compose.ui.unit.Density, endFree: Boolean = false): Int = with(d) {
        val side = 52.dp.roundToPx(); val lead = if (chip > 0) chip + 4.dp.roundToPx() else side
        val end = if (endFree) 0 else side
        val centred = ((w - pill - 2 * side) / 2f).roundToInt() + side
        maxOf(centred, lead).coerceAtMost(maxOf(lead, w - end - pill))
    }
}

/** The capsule's menu: the phone's own position again, or another place. */
@Composable
internal fun PlaceMenu(open: Boolean, onDismiss: () -> Unit, running: Boolean, onRefresh: () -> Unit, onOpenLocation: () -> Unit) {
    val label = stringResource(R.string.locate_desc)
    val busy = stringResource(R.string.locate_busy)
    androidx.compose.material3.DropdownMenu(open, onDismiss, shape = RoundedCornerShape(18.dp), containerColor = Color(0xF20E1628)) {
        androidx.compose.material3.DropdownMenuItem(
            text = { Text(if (running) busy else label, color = Color.White) },
            leadingIcon = { Icon(Icons.Rounded.MyLocation, null, tint = Color.White) },
            onClick = { onDismiss(); onRefresh() },
            modifier = Modifier.testTag("locate").semantics { contentDescription = label; if (running) stateDescription = busy })
        androidx.compose.material3.DropdownMenuItem(
            text = { Text(stringResource(R.string.change_location), color = Color.White) },
            leadingIcon = { Icon(Icons.Rounded.Place, null, tint = Color.White) },
            onClick = { onDismiss(); onOpenLocation() },
            modifier = Modifier.testTag("change_location"))
    }
}

@Composable
private fun DateBar(
    date: LocalDate, isToday: Boolean, hijri: HijriDate, f: Formatter, canPrev: Boolean, canNext: Boolean,
    onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit, onCalendar: () -> Unit, modifier: Modifier = Modifier,
    onOpenDay: (com.noor.prayer.calendar.IslamicEvent) -> Unit = {},
) {
    val c = NoorTheme.colors
    val calendarLabel = stringResource(R.string.open_calendar)
    Box(modifier.fillMaxWidth()) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    // On narrow phones the date takes its short form ("Wed 4 Nov 2026") so it stays on one line.
    // (0.14: with large text too, where the long form broke the year onto a line of its own.)
    // (0.34 review) In the nine languages, also where the long form would not fit on one line beside the arrows (the
    // Spanish "miércoles 4 de noviembre de 2026" left "2026" alone on a second line). English and Arabic as before.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.titleMedium
    val room = with(LocalDensity.current) { (maxWidth - 120.dp).roundToPx() }
    val longFits = f.other == null || remember(date, f, room, titleStyle) {
        measurer.measure(f.weekday(date) + "  " + f.gregorianDate(date), titleStyle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width <= room
    }
    val narrow = maxWidth < 380.dp || LocalDensity.current.fontScale > 1.15f || !longFits
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DayArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_day), canPrev, onPrev, tag = "day_prev")
        // The date itself opens the calendar.
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = calendarLabel, role = androidx.compose.ui.semantics.Role.Button, onClick = onCalendar).padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // One text, so that with large fonts the date wraps instead of being cut.
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = c.textPrimary)) { append(if (narrow) f.weekdayShort(date.dayOfWeek) else f.weekday(date)) }
                    append("  ")
                    withStyle(SpanStyle(color = c.textSecondary, fontWeight = FontWeight.Normal)) {
                        append(if (narrow) f.shortDate(date, year = true) else f.gregorianDate(date))
                    }
                }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(2.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
            }
            // (0.15: and the day's name when it is one of the year's great days; 0.30: as its sign, its name and an ⓘ,
            // which open the day's hadith: "1 Shawwal 1448 AH  (sign) Eid al-Fitr ⓘ". The line keeps its height either way.)
            val occasion = occasionOf(hijri)
            // (0.30 review) On one line always, so that the times below never move from one day to the next: where the
            // day's name does not fit beside the date, the sign and its ⓘ stand alone (TalkBack still says the name).
            val hijriText: @Composable () -> Unit = {
                Text(f.hijri(hijri), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, letterSpacing = 0.sp),
                    // (0.21: two lines if it must, as the date above: with large text one line cut the year, "144...".)
                    color = c.goldText, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            // The chip's whole width is worked out from its name (only the chip shown is composed, so TalkBack finds one).
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val chipStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium)
            androidx.compose.ui.layout.SubcomposeLayout(Modifier.heightIn(min = 20.dp)) { cs ->
                val loose = cs.copy(minWidth = 0, minHeight = 0)
                val date = subcompose("date", hijriText).single().measure(loose)
                val chip = occasion?.let { e ->
                    // EventChip: padding 2 + 6, the sign 16, a gap 5, the name, a gap 4, the ⓘ 14, padding 6.
                    val nameW = measurer.measure(EventLook.name(e, f), chipStyle, maxLines = 1, softWrap = false).size.width
                    val fullW = nameW + (2 + 6 + 16 + 5 + 4 + 14 + 6).dp.roundToPx()
                    val compact = date.width + fullW > cs.maxWidth
                    subcompose(if (compact) "compact" else "full") { EventChip(e, f, { onOpenDay(e) }, Modifier.padding(start = 2.dp), compact = compact) }.single().measure(loose)
                }
                val w = (date.width + (chip?.width ?: 0)).coerceAtMost(cs.maxWidth)
                val sideBySide = chip == null || date.width + chip.width <= cs.maxWidth
                val h = if (sideBySide) maxOf(date.height, chip?.height ?: 0) else date.height + chip!!.height
                layout(if (sideBySide) w else maxOf(date.width, chip!!.width), maxOf(h, cs.minHeight)) {
                    if (sideBySide) {
                        val rowH = maxOf(date.height, chip?.height ?: 0)
                        date.placeRelative(0, (rowH - date.height) / 2)
                        chip?.placeRelative(date.width, (rowH - chip.height) / 2)
                    } else {
                        date.placeRelative((maxOf(date.width, chip!!.width) - date.width) / 2, 0)
                        chip.placeRelative((maxOf(date.width, chip.width) - chip.width) / 2, date.height)
                    }
                }
            }
        }
        DayArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_day), canNext, onNext, tag = "day_next")
    }
    }
    // "Today" appears only when another date is shown. 0.14: it floats on the upper edge of the panel, over the foot of
    // the sky, so the day's times do not move down when it comes (on a short phone that pushed Isha off the screen).
    androidx.compose.animation.AnimatedVisibility(
        !isToday, Modifier.align(Alignment.TopCenter).offset(y = (-46).dp),
        enter = fadeIn(tween(NoorMotion.Quick)) + androidx.compose.animation.scaleIn(spring(dampingRatio = 0.7f, stiffness = 420f), initialScale = 0.8f),
        exit = fadeOut(tween(NoorMotion.Quick)) + androidx.compose.animation.scaleOut(tween(NoorMotion.Quick), targetScale = 0.85f),
    ) {
        val shape = RoundedCornerShape(50)
        Box(Modifier.heightIn(min = 48.dp).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
            role = androidx.compose.ui.semantics.Role.Button, onClick = onToday), contentAlignment = Alignment.Center) {
            Row(Modifier.shadow(6.dp, shape).clip(shape).background(c.surface).border(0.5.dp, c.separator, shape).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Replay, null, tint = c.goldText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.today), style = MaterialTheme.typography.labelLarge, color = c.goldText, maxLines = 1)
            }
        }
    }
    }
}

/** Previous/next day: a quiet round button, full-size touch target. */
@Composable
private fun DayArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit, tag: String = "") {
    val c = NoorTheme.colors
    Box(Modifier.size(48.dp).testTag(tag).clip(CircleShape).clickable(enabled = enabled, onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(if (enabled) c.surface else Color.Transparent).then(if (enabled && c.isDark) Modifier.border(0.5.dp, c.separator, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (enabled) c.textSecondary else c.textMuted.copy(alpha = 0.3f), modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * The day as the sky passes: each prayer is a small window onto its own sky, joined by a line that fills in gold
 * from the current moment towards the next. Past moments are quiet; the current one is lit.
 */
@Composable
private fun Timeline(day: PrayerDay, date: LocalDate, isToday: Boolean, u: TodayUi, f: Formatter, home: HomeLayout, onOpenPrayer: (Prayer) -> Unit = {},
                     onToggleAlert: (Prayer, Boolean) -> Unit = { _, _ -> }, clock: () -> java.time.Instant = { u.now }, onAskNotifications: () -> Unit = {}, onUsePhone: () -> Unit = {}) {
    val c = NoorTheme.colors
    val st = u.state
    val current = if (isToday) st?.current?.takeIf { it.date == date }?.prayer else null
    val next = if (isToday) st?.next?.takeIf { it.date == date }?.prayer else null
    fun progressAt(now: java.time.Instant): Float = if (isToday && st != null && st.current != null) {
        val total = Duration.between(st.current!!.at, st.next.at).seconds.toFloat().coerceAtLeast(1f)
        (Duration.between(st.current!!.at, now).seconds / total).coerceIn(0f, 1f)
    } else 0f
    // (0.18.2) The gold line follows the clock outside composition and is read only where it is drawn: until 0.18.1 it
    // was an animated value read here, so the whole list was composed anew at every frame of its glide each second.
    // (0.33) Its first value is read without making this list a reader of the clock: it was, for one second, so one
    // second after the home screen was composed (at every start, at every return to the tab) all three lists of times
    // were composed again for nothing.
    val fill = remember { androidx.compose.animation.core.Animatable(androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { progressAt(clock()) }) }
    val progressNow by rememberUpdatedState<() -> Float>({ progressAt(clock()) })
    LaunchedEffect(fill) {
        snapshotFlow { progressNow() }.collectLatest { fill.animateTo(it, tween(600)) }
    }
    // In Ramadan the day turns on two moments: the end of Suhoor at Fajr and Iftar at Maghrib.
    val ramadan = HijriDate.of(date, u.settings.hijriAdjust).isRamadan
    val suhoor = stringResource(R.string.today_suhoor)
    val iftar = stringResource(R.string.today_iftar)
    val list = Prayer.entries
    // (0.35) The word a touched bell says in its row.
    val bellWord = com.noor.app.ui.adhan.rememberBellWord()
    // (Polish hunt, 16 December 2026) With large text a row's name and time no longer fit side by side beside the bell
    // (at 2.0 "Dh…", "Mag…", Urdu's "طلوعِ آ…"): there each row puts its time under its name, all rows alike (decided
    // for the day, from the widest name and time). At the usual size (up to 1.15) the rows are as before.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val typo = MaterialTheme.typography
    val widestPair = remember(day, date, f, density, typo) {
        list.maxOf { p ->
            val minor = p == Prayer.SHURUQ
            val n = measurer.measure(f.prayerName(p, date), (if (minor) typo.bodyLarge else typo.titleMedium).copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width
            val t = day.clock[p]?.let { f.time(it) }
            val tw = if (t == null) 0 else measurer.measure(t.first, rowTimeStyle(typo, minor, bold = true, t.first), maxLines = 1).size.width +
                (t.second?.let { measurer.measure(" " + it, typo.labelMedium, maxLines = 1).size.width } ?: 0)
            n + tw
        }
    }
    val bells = u.settings.alerts.enabled
    // (0.25) [first], [last]: whether the row is the first or the last of its column (the line joins a column's rows).
    @Composable
    fun row(i: Int, first: Boolean, last: Boolean, stacked: Boolean) {
        val p = list[i]
        val at = day.instant(p)
        // (0.18: Isha stays the current prayer until midnight, when the next is tomorrow's Fajr.)
        val isCurrent = p == current
        val isNext = p == next
        val passed = isToday && !isCurrent && at != null && at.isBefore(u.now)
        // Gold fills the line from the current moment's node to the next one's, in step with the time.
        val fillBelow: () -> Float = if (isCurrent && list.getOrNull(i + 1) == next) { { (fill.value * 2f).coerceIn(0f, 1f) } } else NoFill
        val fillAbove: () -> Float = if (isNext && list.getOrNull(i - 1) == current) { { (fill.value * 2f - 1f).coerceIn(0f, 1f) } } else NoFill
        // 0.14: the bell says what will happen at this time (the Adhan or a sound, a quiet notification, nothing).
        val alert = u.settings.alerts.alert(p)
        val alerting = u.settings.alerts.enabled && alert.enabled
        // (25 December 2026) An alert Android stops (Minhad's notifications refused, the Adhan's category off) has the
        // silent bell's look and says "Will not sound", as the Adhan tab does; its touch puts it right, as the tab's button.
        val stopped = com.noor.app.ui.adhan.alertStopped(u.readiness, u.settings.alerts, p, onAskNotifications, u.watchGap, onUsePhone)
        // (What a touch on it brings, for the row's answer: this phone's alert, where the watch alone was to alert; else it is stopped still, until Android's page is dealt with.)
        val stillStopped = stopped != null && (u.settings.alerts.device.includes(com.noor.prayer.alerts.AlertDevice.PHONE) ||
            com.noor.app.ui.adhan.alertStopped(u.readiness, u.settings.alerts.copy(device = com.noor.prayer.alerts.AlertDevice.PHONE), p, onAskNotifications) != null)
        val bellNow = if (stopped != null) com.noor.prayer.alerts.Bell.SILENT else u.settings.alerts.bell(p)
        val wontSound = stringResource(R.string.adhan_hero_blocked)
        TimelineRow(
            p, f.prayerName(p, date), day.clock[p]?.let { f.time(it) },
            // (Worked out where it is shown: "in 2 h 5 min" reads the clock, so only that line follows it.)
            status = {
                listOfNotNull(
                    when {
                        isCurrent -> stringResource(R.string.now)
                        isNext && st != null -> stringResource(R.string.today_in, durationText(timeLeft(clock(), st.next.at), f))
                        else -> null
                    },
                    if (ramadan && p == Prayer.FAJR) suhoor else if (ramadan && p == Prayer.MAGHRIB) iftar else null,
                ).joinToString(" · ").ifEmpty { null }
            },
            isCurrent = isCurrent, isNext = isNext, passed = passed,
            first = first, last = last,
            lineAboveDone = passed || isCurrent, lineBelowDone = passed, fillAbove = fillAbove, fillBelow = fillBelow, f = f,
            // Shuruq marks the end of Fajr's time; it is not a prayer, so its row is quieter and slimmer.
            height = if (p == Prayer.SHURUQ) home.shuruqHeight else home.rowHeight, minor = p == Prayer.SHURUQ,
            // (0.25) While the alerts are off altogether there is no bell: six struck-through bells said "off" six times.
            // 0.27: with the alerts on, each row's bell says what this prayer will do, and a touch moves it round Sound,
            // Notification and Silent: a ringing bell (the Adhan or its sound), a bell (a notification with the phone's
            // sound), a struck-through bell (a notice without a sound), in gold; grey and struck through, switched off.
            // (0.27 review: each its own shape, com.noor.app.ui.adhan.bellSign, so colour is never the only difference.
            // 0.30, the owner: silent is the struck-through bell again; off is its hollow outline, in faint grey.)
            // (0.31, the owner: silent is the grey struck-through bell of 0.26 again; off is hollow and fainter.)
            bell = if (!u.settings.alerts.enabled) null else com.noor.app.ui.adhan.bellSign(bellNow),
            bellTone = com.noor.app.ui.adhan.bellTone(bellNow),
            bellOn = alerting,
            bellText = stringResource(R.string.today_row_alert, if (stopped != null) wontSound else stringResource(if (alerting) com.noor.app.ui.adhan.modeLabel(alert.mode) else R.string.adhan_off)),
            onClick = { onOpenPrayer(p) }, onBell = { on -> if (stopped != null) stopped.onAction?.invoke() else onToggleAlert(p, on) }, bellChange = stopped?.action,
            // (0.35) What the touch makes it, said in the row: the same step the touch saves (bellNext).
            bellAfter = if (stopped != null && !stillStopped) { {
                val b = u.settings.alerts.bell(p)
                BellAnswer(com.noor.app.ui.adhan.bellSign(b), com.noor.app.ui.adhan.bellTone(b), bellWord(p, u.settings.alerts))
            } } else if (stopped != null) { { BellAnswer(com.noor.app.ui.adhan.bellSign(bellNow), com.noor.app.ui.adhan.bellTone(bellNow), wontSound) } } else { {
                val after = u.settings.alerts.bellNext(p)
                val b = after.bell(p)
                BellAnswer(com.noor.app.ui.adhan.bellSign(b), com.noor.app.ui.adhan.bellTone(b), bellWord(p, after))
            } },
            modifier = Modifier.arrives(i + 1, Opening.PANEL_AT),
            stacked = stacked,
        )
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    // The room for a row's words: the column, less the row's padding, its disc and gap, and its bell (or end space).
    val column = if (home.columns == 2) (maxWidth - 40.dp) / 2 else maxWidth
    val words = column - 16.dp - 44.dp - 12.dp - (if (bells) 48.dp else 8.dp) - 4.dp
    val stacked = density.fontScale > 1.15f && with(density) { widestPair.toDp() } > words
    if (home.columns == 2) {
        // (0.25) A wide screen: the morning's three and the afternoon's three, side by side.
        val half = (list.size + 1) / 2
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Column(Modifier.weight(1f)) { for (i in 0 until half) row(i, first = i == 0, last = i == half - 1, stacked = stacked) }
            Column(Modifier.weight(1f)) { for (i in half until list.size) row(i, first = i == half, last = i == list.size - 1, stacked = stacked) }
        }
    } else Column(Modifier.fillMaxWidth()) {
        for (i in list.indices) row(i, first = i == 0, last = i == list.size - 1, stacked = stacked)
    }
    }
}

/** A row's time ("5:40", without its AM/PM): the next and current prayers' a little heavier. */
private fun rowTimeStyle(typo: androidx.compose.material3.Typography, minor: Boolean, bold: Boolean, time: String) =
    typo.titleLarge.merge(Tabular).copy(fontSize = if (minor) 18.sp else 22.sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Light).tight(time, (-0.3).sp)

/** (25 December 2026) The time left to the next prayer as the countdown has it, a second at least: in the last second its row said "in 0 min". */
internal fun timeLeft(now: java.time.Instant, at: java.time.Instant): Duration =
    com.noor.prayer.Countdowns.timeLeft(now, at).coerceAtLeast(Duration.ofSeconds(1))

@Composable
private fun durationText(d: Duration, f: Formatter): String {
    val (h, m) = f.hoursMinutes(d)
    return when {
        h == 0L -> stringResource(R.string.minutes_only, f.number(m.toInt()))
        m == 0L -> stringResource(R.string.alarm_amount_h, f.number(h.toInt()))   // (16 December 2026) "2 h", not "2 h 0 min"
        else -> stringResource(R.string.hours_minutes, f.number(h.toInt()), f.number(m.toInt()))
    }
}

/** The row of the prayer whose time runs: it carries the colour of its own sky, strongest where the disc is. */
internal object LitRow {
    fun alpha(dark: Boolean) = if (dark) 0.30f else 0.16f
    /** The tint at [x] of the row's width (0 where the disc is). */
    fun tint(p: Prayer, dark: Boolean, x: Float): Color = PrayerSkies.of(p).middle.copy(alpha = alpha(dark) * (1f - 0.6f * x))
    /**
     * The ink of its small words ("Now", AM/PM, the bell's answer). In the light theme the dark ink of the name beside them:
     * the grey of the other rows was at 2.7:1 on this tint at night.
     */
    fun words(c: com.noor.app.ui.theme.NoorColors): Color = if (c.isDark) c.textSecondary else c.textPrimary
    /** With the Sun at [e] degrees, before or after noon: may [p]'s time run? (Wide: every place, every way of reckoning.) */
    fun runs(p: Prayer, e: Int, evening: Boolean): Boolean = when (p) {
        Prayer.FAJR -> !evening && e in -20..1
        Prayer.SHURUQ -> !evening && e >= -2
        Prayer.DHUHR -> e >= 5
        Prayer.ASR -> evening && e in -2..75
        Prayer.MAGHRIB -> evening && e in -20..1
        Prayer.ISHA -> e <= -10
    }
}

@Composable
private fun TimelineRow(
    p: Prayer, name: String, time: Pair<String, String?>?, status: @Composable () -> String?,
    isCurrent: Boolean, isNext: Boolean, passed: Boolean, first: Boolean, last: Boolean,
    lineAboveDone: Boolean, lineBelowDone: Boolean, fillAbove: () -> Float, fillBelow: () -> Float, f: Formatter,
    height: Dp = 54.dp, minor: Boolean = false,
    bell: androidx.compose.ui.graphics.vector.ImageVector? = null, bellOn: Boolean = false, bellText: String? = null,
    bellTone: com.noor.app.ui.adhan.BellTone = if (bellOn) com.noor.app.ui.adhan.BellTone.GOLD else com.noor.app.ui.adhan.BellTone.GREY,
    onClick: (() -> Unit)? = null, onBell: ((Boolean) -> Unit)? = null, bellAfter: (() -> BellAnswer)? = null, bellChange: String? = null, modifier: Modifier = Modifier,
    stacked: Boolean = false,
) {
    val c = NoorTheme.colors
    // (0.35) The bell's answer, while it is shown: read only by the status line ([RowStatus]) and the bell's spring.
    val answer = remember { androidx.compose.runtime.mutableStateOf<BellAnswer?>(null) }
    // (0.25, second review: by day the passed prayers were too faint on the pale glass; textSecondary reads there.)
    val fg = if (passed) (if (c.isDark) c.textMuted else c.textSecondary) else c.textPrimary
    val sky = PrayerSkies.of(p)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The lit row carries the colour of its own sky, strongest where the disc is.
    // (0.25: a closed shape, lighter towards its far end; it faded to nothing there and looked cut off on a wide screen.)
    val litA = LitRow.alpha(c.isDark)
    val litBg = Brush.horizontalGradient(
        if (rtl) listOf(sky.middle.copy(alpha = litA * 0.4f), sky.middle.copy(alpha = litA)) else listOf(sky.middle.copy(alpha = litA), sky.middle.copy(alpha = litA * 0.4f)),
    )
    Row(
        modifier.fillMaxWidth().heightIn(min = height).height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = stringResource(R.string.today_row_open), onClick = onClick) else Modifier)
            .then(if (isCurrent) Modifier.background(litBg).border(0.75.dp, Brush.horizontalGradient(
                if (rtl) listOf(sky.bottom.copy(alpha = 0.14f), sky.bottom.copy(alpha = 0.35f)) else listOf(sky.bottom.copy(alpha = 0.35f), sky.bottom.copy(alpha = 0.14f))), RoundedCornerShape(20.dp)) else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val track = c.textMuted.copy(alpha = 0.18f)
            val done = c.textMuted.copy(alpha = 0.42f)
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2; val mid = size.height / 2; val w = 1.5.dp.toPx(); val gap = (if (minor) 14 else 18).dp.toPx()
                if (!first) {
                    drawLine(if (lineAboveDone) done else track, Offset(x, -2f), Offset(x, (mid - gap).coerceAtLeast(-2f)), w, StrokeCap.Round)
                    val above = fillAbove()
                    if (above > 0f) drawLine(c.gold, Offset(x, -2f), Offset(x, -2f + (mid - gap + 2f) * above), w * 1.4f, StrokeCap.Round)
                }
                if (!last) {
                    drawLine(if (lineBelowDone) done else track, Offset(x, mid + gap), Offset(x, size.height + 2f), w, StrokeCap.Round)
                    val below = fillBelow()
                    if (below > 0f) drawLine(c.gold, Offset(x, mid + gap), Offset(x, mid + gap + (size.height + 2f - mid - gap) * below), w * 1.4f, StrokeCap.Round)
                }
            }
            SkyDisc(p, when { minor -> 24.dp; isCurrent -> 38.dp; else -> 32.dp }, passed = passed, lit = isCurrent)
            if (isNext) Box(Modifier.size(if (minor) 30.dp else 38.dp).border(1.5.dp, c.gold, CircleShape))
        }
        Spacer(Modifier.width(12.dp))
        // (0.25: with larger text a row grows before its words touch its edge: "Now" sat on the lit row's lower edge.)
        val timeText: @Composable () -> Unit = {
            if (time == null) Text("—", color = c.textMuted)
            else Row(verticalAlignment = Alignment.Bottom) {
                Text(time.first, style = rowTimeStyle(MaterialTheme.typography, minor, bold = isNext || isCurrent, time.first),
                    color = if (isNext) c.goldText else fg)
                if (time.second != null) Text(" " + time.second, style = MaterialTheme.typography.labelMedium, color = if (passed) c.textMuted else if (isCurrent) LitRow.words(c) else c.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        val nameText: @Composable () -> Unit = {
            Text(name, style = (if (minor) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium).copy(fontWeight = if (isCurrent || isNext) FontWeight.SemiBold else FontWeight.Medium),
                color = if (minor && !isNext && !isCurrent) c.textSecondary else fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RowWords(Modifier.weight(1f).padding(vertical = 3.dp), name = {
            // (Large text where name and time do not fit side by side: the time under the name.)
            if (stacked) Column { nameText(); timeText() } else nameText()
        }, status = status, color = if (isCurrent) LitRow.words(c) else c.goldText, answer = answer, lit = isCurrent)
        if (!stacked) timeText()
        // 0.15: the bell is a control of its own, as in other prayer apps (its sound stays as chosen; the row opens it).
        // 0.27: one touch moves it round Sound, Notification and Silent. Gold when it will alert: it can be acted on.
        if (bell != null) {
            val haptics = LocalHapticFeedback.current
            val change = bellChange ?: stringResource(R.string.a027_bell_change)
            // (0.35) The bell answers the touch with a small spring (with animations off Android ends it at once).
            val pop = remember { androidx.compose.animation.core.Animatable(1f) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            Box(
                Modifier.size(48.dp).clip(CircleShape).testTag("row_bell")
                    .then(if (onBell != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = change) {
                        haptics.feel(Feel.CLICK)
                        bellAfter?.let { answer.value = it().copy(serial = System.nanoTime()) }
                        scope.launch { pop.snapTo(0.72f); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 520f)) }
                        onBell(!bellOn)
                    } else Modifier)
                    // (0.35) A polite live region: TalkBack says the bell's new name ("Alert: Notification") once it changes.
                    .semantics { if (bellText != null) contentDescription = bellText; liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                contentAlignment = Alignment.Center,
            ) {
                // (The sign changes with a short cross-fade, so the touch is seen to have done something.)
                // (0.31: the colour from the bell's kind, BellTone: Silent grey as in 0.26, Off fainter.)
                androidx.compose.animation.Crossfade(bell to bellTone, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, label = "bell") { (b, tone) ->
                    val tint = com.noor.app.ui.adhan.bellInk(tone, c, passed)
                    Icon(b, null, tint = tint, modifier = Modifier.size(if (minor) 17.dp else 19.dp))
                }
            }
        } else Spacer(Modifier.width(8.dp))
    }
}

private val NoFill: () -> Float = { 0f }

/**
 * (0.35) What a touched bell says in its row: the new kind's sign and word ("Notification", "Silent", "Adhan"), gold
 * when it will sound, as the bell is. [serial]: each touch its own, so a quick second touch starts its time again.
 */
@androidx.compose.runtime.Immutable
internal data class BellAnswer(val sign: androidx.compose.ui.graphics.vector.ImageVector, val tone: com.noor.app.ui.adhan.BellTone, val word: String, val serial: Long = 0L)

/** (0.35) How long a bell's answer stays in its row, before Android's longer time for those who ask for it. */
internal const val BELL_ANSWER_MS = 2_000L

/**
 * (0.18.2) A row's status line in a scope of its own: the next prayer's "in 2 h 5 min" follows the clock alone.
 *
 * (0.35, the owner: the toast at the screen's foot "covers some of the information ... implement it into the app
 * itself") The row's name and line, and a touched bell's answer: for two seconds the answer takes the line's place,
 * rising in as the line rises out, then gives it back the same way; a second touch changes the word in place. A row
 * without a line makes room by lifting its name by half the answer's height. The row never changes size, in any
 * language or text size: this layout reports the height of the name and the line alone (the answer stands where the
 * line is, or in the room the lifted name leaves), and the movement is placement only, done in the layout phase from
 * [answerIn] without composing anything again. Only this part reads the answer, and its time runs here.
 */
@Composable
private fun RowWords(modifier: Modifier, name: @Composable () -> Unit, status: @Composable () -> String?, color: Color, answer: androidx.compose.runtime.MutableState<BellAnswer?>, lit: Boolean = false) {
    val a = answer.value
    // The answer on show (kept while it leaves) and how far it is in (0..1).
    val shown = remember { androidx.compose.runtime.mutableStateOf<BellAnswer?>(null) }
    val answerIn = remember { androidx.compose.animation.core.Animatable(0f) }
    val a11y = androidx.compose.ui.platform.LocalAccessibilityManager.current
    LaunchedEffect(a) {
        if (a != null) {
            shown.value = a
            launch { answerIn.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f)) }
            kotlinx.coroutines.delay(a11y?.calculateRecommendedTimeoutMillis(BELL_ANSWER_MS, containsIcons = true, containsText = true) ?: BELL_ANSWER_MS)
            if (answer.value == a) answer.value = null
        } else if (shown.value != null) {
            answerIn.animateTo(0f, tween(220))
            shown.value = null
        }
    }
    androidx.compose.ui.layout.Layout(
        content = {
            name()
            // (Polish hunt, 16 December 2026) Where "in 2 h 11 min" does not fit (large text; Urdu's longer words at 1.3), it
            // steps down to three quarters of its size before anything is cut. Where it fits, its size as before.
            Box { status()?.let {
                val st = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, color = color)
                androidx.compose.foundation.text.BasicText(it, style = st, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = st.fontSize * 0.75f, maxFontSize = st.fontSize, stepSize = 0.5.sp))
            } }
            Box {
                // One answer to the next: the word changes in place.
                shown.value?.let { s -> androidx.compose.animation.Crossfade(s, label = "bellAnswer") { BellAnswerLine(it, lit) } }
            }
        },
        modifier = modifier,
    ) { parts, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val n = parts[0].measure(loose)
        val line = parts[1].measure(loose)
        val ans = parts[2].measure(loose)
        val h = n.height + line.height
        val w = c.constrainWidth(maxOf(n.width, line.width, ans.width))
        layout(w, c.constrainHeight(h)) {
            val t = answerIn.value
            val top = (c.constrainHeight(h) - h) / 2
            if (line.height > 0) {
                n.placeRelative(0, top)
                line.placeRelativeWithLayer(0, top + n.height) { alpha = 1f - t; translationY = -t * line.height * 0.5f }
                ans.placeRelativeWithLayer(0, top + n.height) { alpha = t; translationY = (1f - t) * ans.height * 0.5f }
            } else {
                val lift = t * ans.height / 2f
                n.placeRelative(0, top - kotlin.math.round(lift).toInt())
                ans.placeRelativeWithLayer(0, top + n.height - kotlin.math.round(lift).toInt()) { alpha = t; translationY = (1f - t) * ans.height * 0.4f }
            }
        }
    }
}

/** (0.35) The answer itself: the bell's small sign and its word, in the bell's colour (gold when it will sound). */
@Composable
private fun BellAnswerLine(a: BellAnswer, lit: Boolean) {
    val c = NoorTheme.colors
    val ink = when (a.tone) {
        com.noor.app.ui.adhan.BellTone.GOLD -> c.goldText
        com.noor.app.ui.adhan.BellTone.GREY -> c.textSecondary
        com.noor.app.ui.adhan.BellTone.FAINT -> c.textMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("bell_answer")) {
        Icon(a.sign, null, tint = ink, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(a.word, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold), color = if (lit) LitRow.words(c) else ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** No location yet: a dawn sky and one clear action. */
@Composable
private fun NoLocation(top: Dp, bottom: Dp, onOpenLocation: () -> Unit) {
    val sky = Sky.colors(-5.0, false)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(sky.zenith, sky.mid, sky.horizon)))) {
        // (0.32) Over the page's own foot (its bottom padding: the floating tab bar and the system's bar): until 0.31 the
        // column stood 48 dp from the screen's foot and its "Set location" button lay under the tab bar.
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = bottom).padding(horizontal = 28.dp, vertical = 48.dp).padding(top = top).testTag("no_location")) {
            Text(stringResource(R.string.today_set_location_title), style = MaterialTheme.typography.headlineMedium, color = Sky.OnSky)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.today_set_location_body), style = MaterialTheme.typography.bodyLarge, color = Sky.OnSkySecondary)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onOpenLocation, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().height(54.dp).testTag("set_location"),
                colors = ButtonDefaults.buttonColors(containerColor = Sky.OnSky, contentColor = Color(0xFF0C1537))) {
                Text(stringResource(R.string.set_location), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * (10 December 2026) The colour of a scenery's ground at the foot of the sky, met by the weather's page colour [page]:
 * the land's own tint (sand, forest, ice, sea, meadow, red rock), as dark as the hour makes the land (the page's colour
 * says how light the sky is: at night the land is near black, and a pale band of sand lay between dark dunes and the
 * cards), brought towards the page's colour.
 */
internal fun sceneryFoot(b: Biome, page: Color): Color {
    val land = when (b) {
        Biome.DUNES -> Color(0xFFA9825A); Biome.RAINFOREST -> Color(0xFF2F4A3A); Biome.ARCTIC -> Color(0xFFB9C8D6)
        Biome.OCEAN -> Color(0xFF2F5D7A); Biome.MEADOW -> Color(0xFF5E7F3E); Biome.CANYON -> Color(0xFF8C4E34)
    }
    val light = ((page.luminance() - 0.03f) / 0.15f).coerceIn(0.12f, 1f)
    val lit = Color(land.red * light, land.green * light, land.blue * light)
    return androidx.compose.ui.graphics.lerp(page, lit, 0.35f + 0.35f * light)
}

/** (Bug hunt, 11 December 2026) The comma TalkBack reads between the parts of a label: Arabic's "،" in Arabic and Urdu
 *  ("دبي, اخترتها أنت" had a Latin comma in it), as the place names already do (WorldStore). */
@Composable
internal fun spokenComma(): String =
    if (androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language in setOf("ar", "ur", "fa")) "، " else ", "

/**
 * (11 December 2026) The change between the prayers and the weather on the home screen: how long it takes and its curve,
 * and how each side follows its one progress (0 the prayers, 1 the weather). Eased in and out and never past its end:
 * nothing in it bounces, and turned back half way it goes back the way it came.
 */
internal object WxMotion {
    const val MS = 440
    /** Soft off the mark, most of the way in the middle, a long gentle settle; no overshoot (a cubic within 0..1). */
    val Ease = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.12f, 1f)
    /** How far the day's times have gone at [o]: gone by 30% of the way, before the cards are much more than seen. */
    fun prayersGone(o: Float): Float = smooth01(o / 0.3f)
    /**
     * How far the weather's cards have come in at [o]: from 6% of the way, whole by 38%. (The fades are short, about a
     * third of the movement each way, as the AnimatedContent's were (150 and 170 ms): a side part see-through is drawn
     * apart into a picture of its own every frame, and the weather's page is several screens tall. With the fades over
     * half the movement, measured on the emulator, closing the weather cost more frames than before.)
     */
    fun weatherIn(o: Float): Float = smooth01((o - 0.06f) / 0.32f)
    private fun smooth01(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
}

/**
 * (11 December 2026) The day's times and the weather's cards in the one place under the sky ([WxMotion]). Both stay built
 * while they cross and are moved only as pictures, read from [open] when drawn: no frame of the change composes or lays
 * out anything. The day's times stay built while the weather is open (only not placed: neither drawn nor touched), so
 * closing the weather has nothing to build; the weather is built while it is seen or coming ([weatherIn]). The height is
 * the larger of the two placed, so it changes only when one of them comes or goes, at an end of the change.
 *
 * (25 December 2026) The weather reaches [up] over this place, and the layer it comes in with holds all of it: a layer part
 * see-through is drawn apart, cut to its own box, so the first card's top was cut off in a straight line across the screen
 * and stood there at a stroke at 38% of the way. The growing is a layer within that one, or the sheet under the cards ended
 * short of the screen's sides.
 */
@Composable
private fun WxCrossing(open: () -> Float, weatherIn: Boolean, prayersIn: Boolean, rise: Float, up: Dp, weather: @Composable () -> Unit, prayers: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = {
        Box(Modifier.graphicsLayer {
            val o = open().coerceIn(0f, 1f)
            alpha = 1f - WxMotion.prayersGone(o)
            // The times settle down and away a third of the cards' rise, and draw back a little.
            translationY = rise / 3f * o
            val k = 1f - 0.02f * o
            scaleX = k; scaleY = k
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
        }) { prayers() }
        if (weatherIn) Box(Modifier.graphicsLayer { alpha = WxMotion.weatherIn(open().coerceIn(0f, 1f)) }.graphicsLayer {
            val o = open().coerceIn(0f, 1f)
            // The cards rise into place from [rise] below, growing from 97%.
            translationY = rise * (1f - o)
            val k = 0.97f + 0.03f * o
            scaleX = k; scaleY = k
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (size.height > 0f) up.toPx() / size.height else 0f)
        }) { weather() }
    }, Modifier.fillMaxWidth()) { items, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val p = items[0].measure(loose)
        val wx = items.getOrNull(1)?.measure(c.copy(minHeight = 0))
        val w = c.maxWidth
        val over = up.roundToPx()
        val h = maxOf(if (prayersIn) p.height else 0, (wx?.height ?: 0) - over).coerceAtLeast(c.minHeight)
        layout(w, h) {
            if (prayersIn) p.place((w - p.width) / 2, 0)
            wx?.place(0, -over)
        }
    }
}
