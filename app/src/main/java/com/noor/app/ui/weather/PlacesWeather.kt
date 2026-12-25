package com.noor.app.ui.weather

import com.noor.app.ui.today.skyGlassOf
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ResolvedPlace
import com.noor.app.data.WorldStore
import com.noor.app.ui.location.PlaceText
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.app.weather.Confidence
import com.noor.app.weather.Forecast
import com.noor.app.weather.PlaceForecasts
import com.noor.app.weather.SavedPlace
import com.noor.app.weather.SavedPlacesRules
import com.noor.app.weather.WeatherPlace
import com.noor.prayer.Prayer
import com.noor.prayer.geo.Flags
import com.noor.prayer.geo.Gazetteer
import com.noor.prayer.geo.WorldPlaces
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * (0.36, plan 036 places) The places of the weather, swiped between as in Apple's and Samsung's weather: the first page
 * is always the place of the prayer times (the owner: "the weather follows the place the prayer times are for"), labelled
 * as such and never removed; after it, up to nine places the user adds (SavedPlacesRules). Everything else in Minhad (the
 * home screen's degrees, the sky, the map, the notification, the prayer times) follows the prayer place only.
 *
 * The live sky behind the page is the prayer place's: on another place's page a veil of that place's own weather colours
 * (weatherMood) covers it, so the sky never pretends to be somewhere it is not.
 */
@Stable
class WxPlaces internal constructor(
    val pager: PagerState,
    private val pagesState: State<List<WeatherPlace>>,
    private val readingsState: State<Map<String, WeatherReading>>,
    private val confidences: Map<String, Confidence?>,
    private val waitingState: State<Set<String>>,
    internal val store: PlaceForecasts,
    internal val prayerPlace: State<ResolvedPlace>,
    internal val hijriAdjust: State<Int>,
) {
    val pages: List<WeatherPlace> get() = pagesState.value
    /** The places' sheet (add, remove, reorder) is open. */
    var managing by mutableStateOf(false)

    /** Where the pager stands, in pages (fractional while swiping). Read it in layers or derived states. */
    fun position(): Float = pager.currentPage + pager.currentPageOffsetFraction
    /** 0 on the prayer place's page, 1 a whole page or more away from it. */
    fun elsewhere(): Float = position().coerceIn(0f, 1f)
    fun place(page: Int): WeatherPlace? = pages.getOrNull(page)
    /** An added place's reading, or null (the prayer place's is TodayContent's own). */
    fun reading(page: Int): WeatherReading? = (place(page) as? WeatherPlace.Extra)?.let { readingsState.value[it.place.id] }
    fun confidence(page: Int): Confidence? = when (val p = place(page)) {
        is WeatherPlace.Extra -> confidences[p.place.id]
        else -> confidences[PlaceForecasts.PRAYER]
    }
    /** Whether an added place's forecast is being asked for (none kept yet). */
    fun waiting(page: Int): Boolean = (place(page) as? WeatherPlace.Extra)?.let { it.place.id in waitingState.value } == true
}

internal fun SavedPlace.zone(): ZoneId = runCatching { com.noor.prayer.geo.ZoneLaw.of(zoneId) }.getOrDefault(ZoneId.of("UTC"))

/**
 * A place's name as shown: its Arabic name on the Arabic page where it has one, else its name in plain letters.
 * (Bug hunt, 22 December 2026) In the other languages, as the other screens name places: a bundled city's own name in
 * the language (Places.namesFor), in Urdu else the Arabic name (PlaceNaming.arabicStandsIn); until now English ("Dubai"
 * in Latin letters on an Urdu page, "Dubai" for «Дубай» in Russian).
 */
internal fun SavedPlace.shownName(f: com.noor.app.util.Formatter): String {
    val lang = f.lang
    val own = when {
        lang == com.noor.prayer.text.Langs.AR -> nameAr
        lang == com.noor.prayer.text.Langs.EN -> null
        else -> com.noor.prayer.Places.namesFor(nameEn, countryCode)[lang.tag]
            ?: nameAr?.takeIf { com.noor.prayer.geo.PlaceNaming.arabicStandsIn(lang) }
    }
    return own?.takeIf { it.isNotBlank() } ?: PlaceText.latin(nameEn, countryCode, lang)
}

private fun SavedPlace.resolved() = ResolvedPlace(point, zone(), nameEn, nameAr, false, countryCode, regionCode, null, contextEn, contextAr, precise = true)

/**
 * The weather's places for TodayContent: the list (kept on the phone), the pager, each added place's forecast and
 * reading, and the confidence of each place. While the weather is [open] (and [on]: the Real weather switch), the
 * page settled on is fetched if its forecast is old (as the prayer place's: every 30 minutes at most) and its ensemble
 * if more than 6 hours old; the other pages only read what is kept. Closing the weather goes back to the prayer place.
 */
@Composable
fun rememberWxPlaces(on: Boolean, open: Boolean, place: ResolvedPlace, settings: AppSettings, now: Instant): WxPlaces {
    val context = LocalContext.current
    val store = remember { PlaceForecasts.of(context) }
    val extras by store.places.places.collectAsState()
    LaunchedEffect(Unit) { store.places.load() }
    val pages = remember(extras, place.point) { SavedPlacesRules.pages(extras, place.point) }
    val pagesState = rememberUpdatedState(pages)
    val pager = rememberPagerState { pagesState.value.size }
    LaunchedEffect(open) { if (!open && pager.currentPage != 0) pager.scrollToPage(0) }

    // What is kept of each added place's weather (read from the phone; nothing fetched), and each place's confidence.
    val forecasts = remember { mutableStateMapOf<String, Forecast?>() }
    val confidences = remember { mutableStateMapOf<String, Confidence?>() }
    LaunchedEffect(on, extras) {
        if (!on) { forecasts.clear(); confidences.clear(); return@LaunchedEffect }
        coroutineScope {
            for (p in extras) {
                launch { runCatching { store.load(p) }; store.forecast(p).collect { forecasts[p.id] = it } }
                launch { store.confidence(p.id).collect { confidences[p.id] = it } }
            }
            launch { store.confidence(PlaceForecasts.PRAYER).collect { confidences[PlaceForecasts.PRAYER] = it } }
        }
    }
    // The page looked at is brought up to date (only it, and only while the weather is open).
    val waiting = remember { mutableStateOf(emptySet<String>()) }
    val settled = pager.settledPage
    // (Bug hunt, 10 December 2026) Only while the app is in view (STARTED), as TodayScreen's weather loop: the plain
    // loops went on fetching in the background while Android kept the process with the weather left open.
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(on, open, settled, pages, place.point, place.zone, life) {
        if (!on || !open) return@LaunchedEffect
        val p = pages.getOrNull(settled)
        life.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            when (p) {
                is WeatherPlace.Extra -> while (true) {
                    val sp = p.place
                    if (forecasts[sp.id] == null) waiting.value = waiting.value + sp.id
                    runCatching { store.refresh(sp) }
                    waiting.value = waiting.value - sp.id
                    runCatching { store.refreshConfidence(sp.id, sp.point, sp.zone()) }
                    // (12 Dec 2026) Sooner when Open-Meteo's refusal ends sooner.
                    delay(store.repository(sp).nextAskInMs(10 * 60_000L))
                }
                else -> while (true) {
                    runCatching { store.refreshConfidence(PlaceForecasts.PRAYER, place.point, place.zone) }
                    delay(30 * 60_000L)
                }
            }
        }
    }

    // Each added place's reading: its forecast with its own prayer times (worked out as Minhad would for that place: the
    // same method and settings, the place's own time zone), kept a day at a time.
    val tables = remember { (context.applicationContext as? com.noor.app.NoorApplication)?.container?.timetables }
    val prayerCache = remember { HashMap<String, Pair<Any, List<Pair<Prayer, Instant>>>>() }
    val kept = forecasts.toMap()
    val readings = remember(extras, kept, now, settings) {
        extras.mapNotNull { p ->
            val fc = kept[p.id]?.takeIf { it.covers(now) } ?: return@mapNotNull null
            val zone = p.zone()
            val today = now.atZone(zone).toLocalDate()
            val cacheKey = Triple(today, settings, p)
            val prayers = prayerCache[p.id]?.takeIf { it.first == cacheKey }?.second ?: prayersOf(p, today, settings, tables).also { prayerCache[p.id] = cacheKey to it }
            p.id to WeatherReading(fc, now, zone, prayers)
        }.toMap()
    }
    val readingsState = rememberUpdatedState(readings)
    val placeState = rememberUpdatedState(place)
    val adjustState = rememberUpdatedState(settings.hijriAdjust)
    return remember(pager, store) { WxPlaces(pager, pagesState, readingsState, confidences, waiting, store, placeState, adjustState) }
}

/** (12 Dec 2026) Whether Open-Meteo is refusing the forecast's requests now (too many from this network): the weather says it is busy. */
@Composable
private fun wxBusyNow(): Boolean {
    val until by com.noor.app.weather.ForecastGate.of(LocalContext.current).until.collectAsState()
    return until > System.currentTimeMillis()
}

/** Today's and tomorrow's prayers (and Shuruq) at an added place, exactly as Minhad would give them there; empty if they cannot be worked out. */
internal fun prayersOf(p: SavedPlace, today: LocalDate, s: AppSettings, tables: com.noor.shared.geo.OfficialTimetables?): List<Pair<Prayer, Instant>> = runCatching {
    val rp = p.resolved()
    val profile = PrayerProvider.profile(s, rp)
    listOf(today, today.plusDays(1)).flatMap { d ->
        val day = PrayerProvider.resolve(d, rp, profile, s, tables).day
        Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
    }.sortedBy { it.second }
}.getOrDefault(emptyList())

/**
 * The weather's words over the sky for the page on show: the prayer place's ([prayerHero], as before), or an added
 * place's, crossfading as the pages are swiped.
 */
@Composable
fun PlacesHero(w: WxPlaces?, units: WxUnits, at: Instant, away: Boolean, onNow: () -> Unit, prayerHero: @Composable () -> Unit) {
    if (w == null || w.pages.size < 2) { prayerHero(); return }
    val near by remember(w) { derivedStateOf { val p = w.position(); floor(p).toInt() to ceil(p).toInt() } }
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Box {
        for (k in listOf(near.first, near.second).distinct()) key(k) {
            Box(Modifier.graphicsLayer {
                val d = k - w.position()
                alpha = (1f - abs(d)).coerceIn(0f, 1f); translationX = d * 36.dp.toPx() * dir
            }) {
                if (k == 0) prayerHero()
                else {
                    val r = w.reading(k)
                    // (An added place has no Sun or Moon behind its words: its own colours lie over the home sky.)
                    if (r != null) androidx.compose.runtime.CompositionLocalProvider(com.noor.app.ui.today.LocalSkyDiscs provides null) { WeatherHero(r, units, at, away, onNow) }
                    else HeroWait { Text(stringResource(if (wxBusyNow()) R.string.wx_busy else if (w.waiting(k)) R.string.wx_waiting else R.string.wx_offline), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium), color = Sky.OnSky) }
                }
            }
        }
    }
}

/**
 * Over the live sky, on an added place's page: the colours of that place's own weather at the moment shown (deeper
 * above, lighter towards the cards), faded in as the page comes. It also takes the touches meant for the prayer place's
 * name and locate button, which it hides. [open]: how far the weather is open (0–1).
 */
@Composable
fun PlacesVeil(w: WxPlaces?, open: () -> Float, at: Instant) {
    if (w == null || w.pages.size < 2) return
    val nearest by remember(w) { derivedStateOf { w.position().roundToInt().coerceAtLeast(1) } }
    val mood = w.reading(nearest)?.let { weatherMood(it, at) } ?: listOf(Color(0x0017357F), Color(0xFF17357F), Color(0xFF0A2766), Color(0xFF07215A))
    val top by animateColorAsState(mood[2], tween(500), label = "veilTop")
    val bottom by animateColorAsState(mood[1], tween(500), label = "veilBottom")
    val blocking by remember(w) { derivedStateOf { w.elsewhere() > 0.5f } }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = w.elsewhere() * open() }.background(Brush.verticalGradient(listOf(top, bottom)))
        .then(if (blocking) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier))
}

/**
 * On an added place's page, where the prayer place's name stands on the sky: the place's flag, name and its own time
 * now. A touch opens the places.
 */
@Composable
fun PlacesTitle(w: WxPlaces?, units: WxUnits, now: Instant, modifier: Modifier = Modifier) {
    if (w == null || w.pages.size < 2) return
    val nearest by remember(w) { derivedStateOf { w.position().roundToInt().coerceAtLeast(1) } }
    val p = (w.place(nearest) as? WeatherPlace.Extra)?.place ?: return
    val active by remember(w) { derivedStateOf { w.elsewhere() > 0.5f } }
    val arabic = units.f.arabic
    val name = p.shownName(units.f)
    val time = units.time(now, p.zone())
    val label = stringResource(R.string.wx_pl_manage)
    Row(
        modifier.graphicsLayer { alpha = w.elsewhere() }.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
            .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
            .then(if (active) Modifier.clickable(role = Role.Button, onClickLabel = label) { w.managing = true } else Modifier)
            .heightIn(min = 40.dp).padding(horizontal = 14.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$name, $time" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Flags.emoji(p.countryCode)?.let { Text(it, fontSize = 16.sp, modifier = Modifier.padding(end = 8.dp)) }
        Text(name, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Sky.OnSky, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text("  " + time, style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Sky.OnSkySecondary, maxLines = 1)
    }
}

/**
 * (The owner, 10 Dec 2026, Samsung's recording: "the location you're in stays in the same spot even though you're
 * scrolling down. And you can even click the location ... and change the location") Once the weather page is scrolled,
 * the place's name stays at the top, where the place stood: the place of the page on show, with its flag; a touch opens
 * the places (to choose another, or add one). Without the places (none kept), it opens the prayer place's page.
 */
@Composable
fun PinnedPlace(w: WxPlaces?, prayerName: String, prayerFlag: String?, units: WxUnits, onPrayerPlace: () -> Unit, modifier: Modifier = Modifier,
                pinned: () -> Float = { 1f }, now: Instant = Instant.now()) {
    val current by remember(w) { derivedStateOf { w?.position()?.roundToInt() ?: 0 } }
    val extra = (w?.place(current) as? WeatherPlace.Extra)?.place
    val name = extra?.shownName(units.f) ?: prayerName
    val label = stringResource(R.string.wx_pl_manage)
    // (The owner, 10 December 2026: "The location thing needs to be in the same place as the Samsung Weather app.")
    // Samsung's: the place's name and a pin, alone at the top on the start side, over the scene; once the page is
    // scrolled, the same words in a dark capsule that stays there. No flag, no arrow ([prayerFlag] is kept for callers).
    // With more than one place, the dots under the name say which page is on show (Samsung's).
    // (10 December 2026, measured on the owner's Samsung recording: the name about 26 sp, bold, its pin after it.) Here
    // 22 sp, as it stands beside the switch on the sky line (48 dp, centred with every control on it); once the page is
    // scrolled, 15 sp in a capsule as tall as the rest (SkyBar.FACE), dark so it reads over the cards.
    // (10 December 2026, the owner's recording, again: "Look at the Samsung app. Look at the name, the location name, how it
    // acts when I scroll down" and "the location name is always in the middle top section ... have some consistency")
    // The very capsule the prayers show, in the very same place (the sky line's middle, TodayScreen's PlaceSpot), so
    // opening the weather leaves it where it is. Scrolled, as Samsung's name does, it keeps its place and its size and
    // only its glass turns dark, so it reads over the cards: nothing else changes, and nothing is laid behind it.
    // (10 December 2026, the owner, with Samsung's recording measured frame by frame: "Look at the text saying [the
    // place's name], I want Minhad to act in the exact same way".) At rest: the name alone over the scene, bold, white, 21 sp
    // (Samsung's capitals 44 px tall at density 3), its pin at the line's start side; no capsule. Once the page is
    // scrolled ([pinned], run by the caller as Samsung's runs, 0..1 in 0.2 s): a dark capsule (#3F3D3B, 48 dp tall)
    // fades in under it in the first half, and the words settle to 17 sp (36 px capitals), the pin staying where it was.
    // Inside the capsule: 18 dp before the words, 10 dp beyond the pin's own box, the pin 3 dp from the words.
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.height(com.noor.app.ui.today.SkyBar.TOUCH)
        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = label,
            onClick = com.noor.app.ui.components.withTick { if (w != null) w.managing = true else onPrayerPlace() })
        .semantics(mergeDescendants = true) { contentDescription = name }, contentAlignment = Alignment.Center) {
    PlaceWords(name, pinned, modifier = Modifier.testTag("wx_place_pill"))
    }
    val pages = w?.pages?.size ?: 0
    if (pages > 1) {
        val desc = stringResource(R.string.wx_pl_page_of, name, units.f.number(current + 1), units.f.number(pages))
        Row(Modifier.padding(top = 2.dp).graphicsLayer { alpha = 1f - pinned().coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clearAndSetSemantics { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
                repeat(pages) { i ->
                    val on = i == current
                    Box(Modifier.padding(end = 6.dp).size(6.dp).clip(CircleShape).background(if (on) Color.White else Color(0x66FFFFFF)))
                }
            }
            // An added place's own time (it may be hours from the prayer place's), as the strip over the cards said it.
            if (extra != null) Text(stringResource(R.string.wx_pl_local_time, units.time(now, extra.zone())),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), blurRadius = 6f)).merge(Tabular),
                color = Sky.OnSkySecondary, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
        }
    }
    }
}

/** Samsung's scrolled name capsule, as measured on the owner's recording (63, 61, 59). */
private val PinnedDark = Color(0xFF3F3D3B)

/**
 * (10 December 2026, the owner: "there's not much consistency with the way that Madinat al Matar looks. On the prayer
 * section and in the weather section, it looks different. I don't like that inconsistency.") The place's name as it is
 * written on both pages, the same in every way: bold white words over the scene with a pin at the line's start side
 * (a small spinner there while the phone's position is looked for: [busy]), 21 sp at rest; once the weather is
 * scrolled ([pinned] 0..1), in a dark capsule, 17 sp (Samsung's, measured). The capsule is 48 dp tall, or what the line
 * allows.
 */
@Composable
internal fun PlaceWords(name: String, pinned: () -> Float = { 0f }, busy: Boolean = false, modifier: Modifier = Modifier) {
    val p = pinned().coerceIn(0f, 1f)
    Row(
        modifier.heightIn(max = 48.dp).fillMaxHeight()
            .clip(CircleShape)
            .drawBehind { val a = (pinned() * 2f).coerceIn(0f, 1f); if (a > 0f) drawRect(PinnedDark.copy(alpha = a)) }
            .padding(start = 10.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(Icons.Outlined.LocationOn, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(3.dp))
        // (10 December 2026, checked on the emulator with "Mohammed Bin Zayed City": "Mohammed …" on the prayers and
        // "Mohammed Bin Z…" on the weather, with room still beside it; the owner: "my location's name seems to get cut off
        // early, even though there's obviously some space available".) A long name first gets smaller, down to 15 sp, to
        // fit the room it has, and is cut only when even that is not enough.
        val most = 21f - 4f * p
        val style = TextStyle(color = Color.White, fontSize = most.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp,
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.28f * (1f - p)), blurRadius = 8f))
        // (Polish hunt, 15 December 2026) A name too long for one line even at its smallest ("Dubai International
        // Financial Centre": "Dubai International Finan…", cut inside a word) goes onto two lines at that size, which
        // the line's 48 dp hold, and is cut with dots only past them.
        val least = minOf(15f, most)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            val room = constraints.maxWidth
            val two = remember(name, least, room) {
                room != androidx.compose.ui.unit.Constraints.Infinity &&
                    measurer.measure(name, style.copy(fontSize = least.sp), maxLines = 1, softWrap = false).size.width > room
            }
            if (two) androidx.compose.foundation.text.BasicText(name, style = style.copy(fontSize = least.sp, lineHeight = (least + 3f).sp),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            else androidx.compose.foundation.text.BasicText(name, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = least.sp, maxFontSize = most.sp, stepSize = 0.5.sp))
        }
    }
}

/**
 * The weather's cards for each place, swiped between, under a slim line: on the prayer place's page its tag, on another
 * its time there; the page dots; the places button. [prayerPage]: the prayer place's cards, as before. With no added
 * place there is no pager at all, only the line (so a place can be added) over the same cards.
 */
@Composable
fun PlacesPager(w: WxPlaces?, units: WxUnits, at: Instant, now: Instant, prayerPage: @Composable () -> Unit) {
    if (w == null) { prayerPage(); return }
    // (The owner, 10 December 2026: "the button that says prayer place, and the button on the right ... Why is that even
    // there? I can just press the location on the top.") The strip over the cards is gone: the place's name at the top
    // opens the places, and the dots stand under it there, as Samsung's.
    if (w.pages.size < 2) {
        CompositionLocalProvider(LocalWxConfidence provides w.confidence(0)) { prayerPage() }
    } else {
        HorizontalPager(w.pager, Modifier.fillMaxWidth(), pageSpacing = 16.dp, verticalAlignment = Alignment.Top,
            key = { k -> when (val p = w.place(k)) { is WeatherPlace.Extra -> p.place.id; else -> "prayer" } }) { page ->
            CompositionLocalProvider(LocalWxConfidence provides w.confidence(page)) {
                when (val p = w.place(page)) {
                    is WeatherPlace.Extra -> ExtraPage(w, p.place, page, units, at)
                    else -> prayerPage()
                }
            }
        }
    }
    if (w.managing) PlacesSheet(w, units, now)
}

@Composable
private fun ExtraPage(w: WxPlaces, p: SavedPlace, page: Int, units: WxUnits, at: Instant) {
    val r = w.reading(page)
    val name = p.shownName(units.f)
    if (r == null) {
        Card(padding = 18.dp) {
            Text(name, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Value)
            Text(stringResource(if (wxBusyNow()) R.string.wx_busy else if (w.waiting(page)) R.string.wx_pl_fetching else R.string.wx_pl_none_yet), style = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp), color = Label, modifier = Modifier.padding(top = 4.dp))
        }
        return
    }
    Column {
        WeatherCards(r, units, at, p.point, com.noor.prayer.qibla.Qibla.from(p.point).bearingDeg, hijriText(units.f, r.today, w.hijriAdjust.value),
            onOpenMoon = null, onOpenMap = null)
        // (Honest about the prayers among the hours: they are this place's own, and nothing of the user's changes.)
        Text(stringResource(R.string.wx_pl_prayers_note, name), style = TextStyle(fontSize = 12.sp, lineHeight = 17.sp), color = Color(0x99FFFFFF),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** The line over the cards: the tag or the place's time, the dots, the places button. */
@Composable
private fun PlacesStrip(w: WxPlaces, units: WxUnits, now: Instant) {
    val pages = w.pages
    val current by remember(w) { derivedStateOf { w.position().roundToInt() } }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            when (val p = w.place(current)) {
                is WeatherPlace.Extra -> Text(stringResource(R.string.wx_pl_local_time, units.time(now, p.place.zone())), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium).merge(Tabular),
                    color = Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                else -> PrayerTag()
            }
        }
        if (pages.size > 1) {
            val name = when (val p = w.place(current)) { is WeatherPlace.Extra -> p.place.shownName(units.f); else -> stringResource(R.string.wx_pl_prayer_place) }
            val desc = stringResource(R.string.wx_pl_page_of, name, units.f.number(current + 1), units.f.number(pages.size))
            Row(Modifier.clearAndSetSemantics { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
                repeat(pages.size) { i ->
                    val on = i == current
                    // (The prayer place's dot is a small ring when it is not the page on show: it is the place that is always first.)
                    Box(Modifier.padding(horizontal = 3.dp).size(if (on) 7.dp else 6.dp).clip(CircleShape)
                        .then(if (i == 0 && !on) Modifier.border(1.2.dp, Color(0xB3FFFFFF), CircleShape) else Modifier.background(if (on) Value else Color(0x59FFFFFF))))
                }
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            val label = stringResource(R.string.wx_pl_manage)
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x26FFFFFF)).border(0.75.dp, Color(0x2EFFFFFF), CircleShape)
                .clickable(role = Role.Button, onClickLabel = label, onClick = com.noor.app.ui.components.withTick { w.managing = true })
                .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                // A list: three lines, a dot before each (Apple's places button).
                Canvas(Modifier.size(16.dp)) {
                    val s = size.minDimension; val sw = s * 0.11f
                    for (k in 0..2) {
                        val y = s * (0.22f + 0.28f * k)
                        drawCircle(Color.White, sw * 0.75f, Offset(s * 0.1f, y))
                        drawLine(Color.White, Offset(s * 0.32f, y), Offset(s * 0.95f, y), sw, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerTag() {
    Row(Modifier.clip(CircleShape).background(Color(0x33F1E1B8)).border(0.75.dp, Color(0x66F1E1B8), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_tab_today), null, tint = Color(0xFFF1E1B8), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.wx_pl_prayer_place), style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFFF1E1B8), maxLines = 1)
    }
}

/** The list of places changed: not taken by the phone's storage, that is said, and the change ends ([com.noor.app.data.NotSaved]). */
private suspend fun <T> saving(context: android.content.Context, write: suspend () -> T): T {
    val app = context.applicationContext as? com.noor.app.NoorApplication ?: return write()
    return app.container.settings.saving(write = write)
}

/**
 * The places: the prayer place first (tagged, never removed), then the added ones, each moved up or down or removed;
 * a search of the offline list of places (the Location page's, on the phone: nothing is sent while typing) adds one.
 * A touch on a place shows its weather.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacesSheet(w: WxPlaces, units: WxUnits, now: Instant) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val world = remember { (context.applicationContext as? com.noor.app.NoorApplication)?.container?.world }
    val arabic = units.f.arabic
    val lang = com.noor.app.ui.components.uiLang()
    val extras by w.store.places.places.collectAsState()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<WorldPlaces.Place>>(emptyList()) }
    var note by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(query) {
        note = null
        if (query.trim().length < 2 || world == null) { found = emptyList(); return@LaunchedEffect }
        delay(150)
        found = com.noor.app.util.orNull { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { PlaceText.search(world.places(), query, 12) } }.orEmpty()
    }
    fun close() { scope.launch { state.hide() }.invokeOnCompletion { w.managing = false } }
    fun show(page: Int) { scope.launch { w.pager.scrollToPage(page) }; close() }
    val prayerPoint = w.prayerPlace.value.point
    val under = com.noor.app.ui.components.darkIconsUnderSheet()
    ModalBottomSheet(
        onDismissRequest = { w.managing = false }, sheetState = state, containerColor = Color(0xFF14243D), contentColor = Value, scrimColor = Color(0x4D000000),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null, tonalElevation = 0.dp,
    ) {
        com.noor.app.ui.components.SheetBars(under, darkSheet = true)
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).background(Brush.verticalGradient(listOf(Color(0xFF243C5E), Color(0xFF14243D), Color(0xFF0C1528))))) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 36.dp, height = 5.dp).clip(CircleShape).background(Color(0x59FFFFFF)))
            }
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.wx_pl_title), style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold), color = Value, modifier = Modifier.weight(1f))
                RoundButton(Icons.Rounded.Close, stringResource(R.string.wx_pl_close)) { close() }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.wx_pl_intro), style = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp), color = Label, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                // Adding: the offline list's search.
                if (extras.size < SavedPlacesRules.MAX_EXTRA) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x1FFFFFFF)).border(0.75.dp, Color(0x2EFFFFFF), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = Label, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text(stringResource(R.string.wx_pl_add_hint), style = TextStyle(fontSize = 16.sp), color = Color(0x99FFFFFF), maxLines = 1)
                            BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = Value), cursorBrush = SolidColor(Color(0xFFF1E1B8)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else Text(stringResource(R.string.wx_pl_full, units.f.number(SavedPlacesRules.MAX_PLACES)), style = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp), color = Color(0xFFF1E1B8),
                    modifier = Modifier.padding(start = 4.dp))
                note?.let { Text(stringResource(it), style = TextStyle(fontSize = 14.sp), color = Color(0xFFF1E1B8), modifier = Modifier.padding(start = 4.dp)) }
                if (found.isNotEmpty()) Card(padding = 0.dp) {
                    found.forEach { p ->
                        val region = (if (arabic) p.regionNameAr else null) ?: p.regionName.takeIf { it.isNotBlank() && it != p.name }?.let { PlaceText.latin(it, p.countryCode, lang) }
                        val sub = listOfNotNull(region, WorldStore.countryName(p.countryCode, lang)).joinToString(PlaceText.comma(lang))
                        PlaceLine(Flags.emoji(p.countryCode), PlaceText.of(p, lang), sub, onClick = add@{
                            if (world == null) return@add
                            scope.launch {
                                if (Gazetteer.distanceKm(p.point, prayerPoint) < SavedPlacesRules.SAME_KM) { note = R.string.wx_pl_already; return@launch }
                                val picked = runCatching { world.picked(p) }.getOrNull() ?: return@launch
                                val sp = SavedPlace(SavedPlace.idOf(p.point.latitude, p.point.longitude), p.point.latitude, p.point.longitude, picked.zoneId,
                                    picked.nameEn, picked.nameAr, picked.countryCode, picked.regionCode, picked.contextEn, picked.contextAr)
                                when (saving(context) { w.store.places.add(sp) }) {
                                    SavedPlacesRules.Added.ADDED -> { query = ""; note = null }
                                    SavedPlacesRules.Added.ALREADY -> note = R.string.wx_pl_already
                                    SavedPlacesRules.Added.FULL -> note = null
                                }
                            }
                        }) {}
                    }
                }
                // The places, in their order.
                Card(padding = 0.dp) {
                    val prayer = w.prayerPlace.value
                    PlaceLine(Flags.emoji(prayer.countryCode), prayer.name(lang), null, onClick = { show(0) }) { PrayerTag() }
                    w.pages.forEachIndexed { page, wp ->
                        val p = (wp as? WeatherPlace.Extra)?.place ?: return@forEachIndexed
                        val i = extras.indexOfFirst { it.id == p.id }
                        val name = p.shownName(units.f)
                        PlaceLine(Flags.emoji(p.countryCode), name, stringResource(R.string.wx_pl_local_time, units.time(now, p.zone())), onClick = { show(page) }) {
                            if (i > 0) RoundButton(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.wx_pl_up, name), small = true) { scope.launch { saving(context) { w.store.places.move(p.id, -1) } } }
                            if (i in 0 until extras.size - 1) RoundButton(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.wx_pl_down, name), small = true) { scope.launch { saving(context) { w.store.places.move(p.id, +1) } } }
                            RoundButton(Icons.Rounded.Close, stringResource(R.string.wx_pl_remove, name), small = true) { scope.launch { saving(context) { w.store.remove(p) } } }
                        }
                    }
                }
                Text(stringResource(R.string.wx_pl_privacy, units.f.number(5)), style = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp), color = Color(0x99FFFFFF), modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PlaceLine(flag: String?, title: String, subtitle: String?, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(flag ?: "", fontSize = 20.sp, modifier = Modifier.width(34.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Value, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = TextStyle(fontSize = 13.sp).merge(Tabular), color = Label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { trailing() }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, small: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(if (small) 34.dp else 40.dp).clip(CircleShape).background(Color(0x26FFFFFF)).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Value, modifier = Modifier.size(if (small) 18.dp else 20.dp))
    }
}
