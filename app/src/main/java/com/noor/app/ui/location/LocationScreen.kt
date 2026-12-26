package com.noor.app.ui.location

import com.noor.app.ui.components.uiWords
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.R
import com.noor.app.data.FoundPlace
import com.noor.app.data.LocationMode
import com.noor.app.data.PickedPlace
import com.noor.app.data.WorldStore
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.components.Noor
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.geo.Coordinates
import com.noor.prayer.geo.Flags
import com.noor.prayer.geo.WorldPlaces
import com.noor.prayer.geo.ZoneLaw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** The steps of choosing a location (0.9.7). */
sealed interface LocStep {
    data object Home : LocStep
    data object Countries : LocStep
    data class Regions(val countryCode: String) : LocStep
    data class Cities(val countryCode: String, val region: WorldPlaces.Region? = null) : LocStep
    data class Areas(val city: WorldPlaces.Place, val areas: List<WorldPlaces.Place>) : LocStep
    data class MapPick(val start: GeoPoint?, val zoom: Double) : LocStep
    data object Confirm : LocStep
}

/**
 * The steps on the way, as text, so that they outlive the screen (0.33). A step that names places is brought back from
 * the world list, by their rows, when it is loaded (it is while the page's ViewModel lives: a rebuilt screen); after the
 * app was ended it is not yet, and the way is kept up to the step before. The confirmation comes back only while its
 * place is still there (or being named).
 */
internal object LocSteps {
    fun encode(step: LocStep): String = when (step) {
        LocStep.Home -> "H"
        LocStep.Countries -> "N"
        LocStep.Confirm -> "F"
        is LocStep.Regions -> "R\t" + step.countryCode
        is LocStep.Cities -> "C\t" + step.countryCode + (step.region?.let { r ->
            listOf(r.index, r.code, r.name, r.nameAr ?: "", r.places, r.largest?.row ?: -1).joinToString("\t", prefix = "\t")
        } ?: "")
        is LocStep.Areas -> "A\t" + step.city.row + "\t" + step.areas.joinToString(",") { it.row.toString() }
        is LocStep.MapPick -> "M\t" + (step.start?.let { "${it.latitude}\t${it.longitude}" } ?: "\t") + "\t" + step.zoom
    }

    /** The step [text] was, or null if it cannot be brought back now ([world] not loaded, or not readable). */
    fun decode(text: String, world: WorldPlaces?): LocStep? = runCatching {
        val f = text.split('\t')
        when (f[0]) {
            "H" -> LocStep.Home
            "N" -> LocStep.Countries
            "F" -> LocStep.Confirm
            "R" -> LocStep.Regions(f[1])
            "C" -> if (f.size == 2) LocStep.Cities(f[1]) else {
                val largest = f[7].toInt()
                if (largest >= 0 && world == null) null
                else LocStep.Cities(f[1], WorldPlaces.Region(f[2].toInt(), f[1], f[3], f[4], f[5].ifEmpty { null }, f[6].toInt(),
                    if (largest >= 0) world!!.place(largest) else null))
            }
            "A" -> world?.let { w -> LocStep.Areas(w.place(f[1].toInt()), f[2].split(',').filter { it.isNotEmpty() }.map { w.place(it.toInt()) }) }
            "M" -> LocStep.MapPick(if (f[1].isEmpty()) null else GeoPoint(f[1].toDouble(), f[2].toDouble()), f[3].toDouble())
            else -> null
        }
    }.getOrNull()

    /** The steps, brought back up to the first that cannot be (always at least the first list). */
    fun restore(saved: List<String>, world: WorldPlaces?, confirmable: Boolean): List<LocStep> {
        val out = ArrayList<LocStep>()
        for (t in saved) {
            val step = decode(t, world) ?: break
            if (step == LocStep.Confirm && !confirmable) break
            out += step
        }
        if (out.firstOrNull() != LocStep.Home) return listOf(LocStep.Home)
        return out
    }

    fun saver(vm: LocationViewModel) = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<LocStep>, String>(
        save = { list -> list.map(::encode) },
        restore = { saved -> mutableStateListOf<LocStep>().apply { addAll(restore(saved, vm.world.value, vm.preview.value != null || vm.resolving.value)) } },
    )
}

/**
 * Choosing where prayer times are for (0.9.7): one search box for everything (cities, towns, villages, districts,
 * addresses, coordinates and map links); the phone's own location; a satellite map with a pin; coordinates typed by
 * hand; and country → city → area browsing. Every way ends on one confirmation, which shows the exact point, its time
 * zone and today's times there, computed exactly as the app will compute them, before anything changes.
 */
@Composable
fun LocationScreen(contentPadding: PaddingValues, onDone: () -> Unit, vm: LocationViewModel = viewModel()) {
    // (0.33 bug hunt: kept when Android rebuilds the screen, a language changed in Android's settings or the app ended in
    // the background; until 0.32 it started again at its first list. [LocSteps].)
    val stack = rememberSaveable(saver = LocSteps.saver(vm)) { mutableStateListOf<LocStep>(LocStep.Home) }
    // (0.33 bug hunt) Never the same step twice in a row: two quick taps on a place, on "Use these coordinates" or on
    // the map's button pushed the confirmation twice, and Back then left a second one waiting for ever ("Finding the
    // place's name…": the place had been let go with the first).
    fun push(s: LocStep) { if (stack.last() != s) stack += s }
    fun pop() { if (stack.size > 1) { if (stack.last() == LocStep.Confirm) vm.clearPreview(); stack.removeAt(stack.lastIndex) } else onDone() }
    BackHandler(enabled = stack.size > 1) { pop() }
    var coordsDialog by rememberSaveable { mutableStateOf(false) }
    // (25 December 2026) The word searched for outlives the app as the steps do: it was the view model's alone, and after
    // the app was ended in the background the page came back without it. It is searched for again then.
    var typed by rememberSaveable { mutableStateOf(vm.search.value.query) }
    val arabic = isArabicUi()
    LaunchedEffect(vm) {
        if (typed.isNotBlank() && vm.search.value.query.isBlank()) vm.setQuery(typed, arabic)
        vm.search.collect { typed = it.query }
    }
    val top = stack.last()
    // The keyboard never stays open over the next step (it would cover the confirmation's buttons).
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(top) { keyboard?.hide(); focus.clearFocus() }
    // The map's tiles stay in memory while the location screens are open (map ↔ confirmation), then are let go.
    val tiles = rememberTileCache()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { tiles.release() } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // (25 December 2026) A list keeps its place while a step opened from it is on show (as Settings' pages do): the
    // countries scrolled down to Belarus came back at their top, as the regions, cities and districts did. Only the steps
    // on the way back keep theirs: one opened again starts at its top. (The map keeps its own, as before.)
    val places = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val kept = remember { HashSet<String>() }
    LaunchedEffect(stack.toList()) {
        val way = stack.map(LocSteps::encode).toSet()
        for (k in kept - way) places.removeState(k)
        kept.clear(); kept += way
    }
    AnimatedContent(top, transitionSpec = {
        val forward = stack.indexOf(targetState) >= stack.indexOf(initialState) && targetState != initialState
        val dir = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
        (slideInHorizontally(tween(260)) { it / 5 * dir } + fadeIn(tween(220))) togetherWith (slideOutHorizontally(tween(220)) { -it / 6 * dir } + fadeOut(tween(160)))
    }, label = "locStep") { step ->
        // Lists and cards keep a readable width on wide screens (a foldable's inner screen, tablets: [Pane]); the map
        // fills it.
        if (step is LocStep.MapPick) MapPane(vm, step.start, step.zoom, onBack = { pop() }, onPinned = { p -> vm.pin(p); push(LocStep.Confirm) })
        else places.SaveableStateProvider(LocSteps.encode(step)) { when (step) {
            LocStep.Home -> HomePane(contentPadding, vm, onBack = { pop() }, onCountries = { push(LocStep.Countries) },
                onMap = { push(LocStep.MapPick(it, if (it == null) 2.5 else 12.0)) }, onCoords = { coordsDialog = true },
                // (Only while this list is on show: the position may come when the person has gone on to choose a place.)
                onPicked = { push(LocStep.Confirm) }, onAutomatic = { if (stack.last() == LocStep.Home) onDone() })
            // 0.9.8: country → region → city → area, narrowing step by step. Small countries skip the regions.
            LocStep.Countries -> CountriesPane(contentPadding, vm, onBack = { pop() }, onCountry = { cc ->
                val w = vm.world.value
                val named = w?.regions(cc)?.count { it.name.isNotBlank() } ?: 0
                push(if (w != null && named > 1 && w.count(cc) > 40) LocStep.Regions(cc) else LocStep.Cities(cc))
            })
            is LocStep.Regions -> RegionsPane(contentPadding, vm, step.countryCode, onBack = { pop() },
                onRegion = { push(LocStep.Cities(step.countryCode, it)) },
                onCity = { city, areas -> if (areas.isEmpty()) { vm.pick(city); push(LocStep.Confirm) } else push(LocStep.Areas(city, areas)) })
            is LocStep.Cities -> CitiesPane(contentPadding, vm, step.countryCode, step.region, onBack = { pop() },
                onCity = { city, areas -> if (areas.isEmpty()) { vm.pick(city); push(LocStep.Confirm) } else push(LocStep.Areas(city, areas)) })
            is LocStep.Areas -> AreasPane(contentPadding, vm, step.city, step.areas, onBack = { pop() },
                onPick = { vm.pick(it); push(LocStep.Confirm) }, onMap = { push(LocStep.MapPick(step.city.point, 13.5)) })
            is LocStep.MapPick -> {}
            LocStep.Confirm -> ConfirmPane(contentPadding, vm, onBack = { pop() },
                onAdjust = { p -> push(LocStep.MapPick(p, 16.0)) }, onSaved = onDone)
        } }
    }
    if (coordsDialog) CoordinatesDialog(onDismiss = { coordsDialog = false }, onPoint = { p -> coordsDialog = false; vm.pin(p); push(LocStep.Confirm) })
}

// ---------------------------------------------------------------------------------------------------------------------
// Home: what is chosen now, one search box, and the ways to choose.

@OptIn(FlowPreview::class)
@Composable
private fun HomePane(
    contentPadding: PaddingValues, vm: LocationViewModel, onBack: () -> Unit, onCountries: () -> Unit, onMap: (GeoPoint?) -> Unit,
    onCoords: () -> Unit, onPicked: () -> Unit, onAutomatic: () -> Unit,
) {
    val c = NoorTheme.colors
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    val s = vm.settings.collectAsStateWithLifecycle().value
    val search = vm.search.collectAsStateWithLifecycle().value
    // (0.18: precise and approximate together, so Android 12+ offers "precise"; once refused for good, Android's page for the app.)
    val context = androidx.compose.ui.platform.LocalContext.current
    // (25 December 2026: at the next touch, not over the second "Don't allow" just given in Android's own dialog.)
    val refusal = com.noor.app.ui.components.rememberRefusal(android.Manifest.permission.ACCESS_COARSE_LOCATION)
    val permission = com.noor.app.ui.components.rememberSingleLauncher(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) vm.useAutomatic(onAutomatic)
        else if (refusal.forGood()) runCatching { context.startActivity(com.noor.app.ui.components.appDetailsSettings(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    // (0.33: kept for the settings in force. It was worked out again at every recomposition, twice for each letter typed
    // in the search; with the automatic location that is the nearest of the built-in cities each time.)
    val current = s?.let { st -> remember(st, java.util.TimeZone.getDefault().id) { com.noor.app.data.PrayerProvider.place(st) } }
    Pane(contentPadding, stringResource(R.string.loc_title), onBack) {
        SearchField(search.query, stringResource(R.string.loc_search_hint), onChange = { vm.setQuery(it, ar) })
        if (search.query.isNotBlank()) {
            SearchResults(vm, search, ar, onPoint = { p, title -> vm.pin(p, title); onPicked() }, onPlace = { vm.pick(it); onPicked() })
            return@Pane
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (current != null) GlassCard(Modifier.fillMaxWidth(), padding = 16.dp, corner = 24.dp) {
                Text(stringResource(R.string.loc_now_for), style = MaterialTheme.typography.labelMedium, color = c.textMuted)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Flags.emoji(current.countryCode) ?: "", fontSize = 20.sp, modifier = Modifier.padding(end = 10.dp))
                    Column(Modifier.weight(1f)) {
                        val cc = current.countryCode
                        Text(PlaceText.of(current, lang), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        // (0.25: no coordinates here: five decimals under a city's name say nothing to the eye. They are
                        // shown where a point is chosen or confirmed: the coordinates' own dialog, the map, the confirmation.)
                        val sub = if (s.locationMode == LocationMode.AUTO) stringResource(R.string.loc_now_auto)
                            else PlaceText.contextOf(current, lang)
                                ?: stringResource(R.string.loc_label_manual)
                        Text(sub, style = com.noor.app.ui.settings.FootnoteStyle, color = c.textSecondary)
                    }
                }
            }
            GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
                // (Polish hunt, 16 December 2026, seen on the emulator) Ticked only when the phone's location has given
                // a place: at the first setup, just after "Choose a city instead", automatic is only the default and no
                // place has come from it, yet the row stood ticked as if chosen.
                // (25 December 2026: while it looks the row says so, and when nothing was found; the words of Settings'
                // "Refresh location now".)
                val locating by vm.locating.collectAsStateWithLifecycle()
                val located by vm.located.collectAsStateWithLifecycle()
                OptionRow(Icons.Rounded.MyLocation, stringResource(R.string.loc_current),
                    if (locating) stringResource(R.string.locate_busy) else located?.let { com.noor.app.ui.today.locateWords(it, ar)?.line },
                    selected = s?.locationMode == LocationMode.AUTO && current != null) {
                    if (vm.hasLocationPermission()) vm.useAutomatic(onAutomatic)
                    else { refusal.asking(); permission.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }
                }
                // (0.25: the dividers of every grouped list: from under the text to the card's edge.)
                com.noor.app.ui.settings.SettingsDivider()
                OptionRow(Icons.Rounded.Map, stringResource(R.string.loc_map), null) { onMap(current?.point) }
                com.noor.app.ui.settings.SettingsDivider()
                OptionRow(Icons.Rounded.Tune, stringResource(R.string.loc_coords), null, onClick = onCoords)
                com.noor.app.ui.settings.SettingsDivider()
                OptionRow(Icons.Rounded.Public, stringResource(R.string.loc_browse), null, onClick = onCountries)
            }
            // (0.25, second review: the place names' and time zones' licences are no longer under the ways to choose:
            // they are in Settings → About Minhad → Acknowledgements, with every other source. The map keeps its own.)
        }
    }
}

@Composable
private fun SearchResults(vm: LocationViewModel, search: SearchState, ar: Boolean, onPoint: (GeoPoint, String?) -> Unit, onPlace: (WorldPlaces.Place) -> Unit) {
    val c = NoorTheme.colors
    LazyColumn(Modifier.fillMaxSize()) {
        search.coordinates?.let { p ->
            item { PlaceRow(icon = Icons.Rounded.Place, title = stringResource(R.string.loc_use_coords), subtitle = coords(p)) { onPoint(p, null) } }
        }
        if (search.offline.isNotEmpty()) item { SectionLabel(stringResource(R.string.loc_places)) }
        // (0.33: the rows of one kind named as such, here and in the lists below: a row scrolled out of sight is used
        // again for the next row of its kind.)
        items(search.offline, key = { "o" + it.row }, contentType = { "place" }) { p -> PlaceItem(p, ar) { onPlace(p) } }
        if (search.online.isNotEmpty() || search.searchingOnline) item { SectionLabel(stringResource(R.string.loc_online_results)) }
        // (25 December 2026) Keyed by its place in the answer: point and title are not one row's alone (a service that
        // answers a place twice closed the app, "Key ... was already used"), and "o" and "n" keep the two lists apart.
        itemsIndexed(search.online, key = { i, _ -> "n$i" }, contentType = { _, _ -> "found" }) { _, f ->
            PlaceRow(flag = Flags.emoji(f.countryCode), title = f.title, subtitle = f.subtitle) { onPoint(f.point, f.title) }
        }
        if (search.searchingOnline) item {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = c.gold, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.loc_online_searching), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
            }
        }
        if (!search.searchingOnline && search.offline.isEmpty() && search.online.isEmpty() && search.coordinates == null && search.query.trim().length >= 2) item {
            Text(stringResource(R.string.search_no_results, search.query), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp))
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Country → city → area.

@Composable
private fun CountriesPane(contentPadding: PaddingValues, vm: LocationViewModel, onBack: () -> Unit, onCountry: (String) -> Unit) {
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    val world = vm.world.collectAsStateWithLifecycle().value
    val s = vm.settings.collectAsStateWithLifecycle().value
    var filter by rememberSaveable { mutableStateOf("") }
    // (0.33: kept for the settings in force, as on the location page; it was worked out again for each letter typed.)
    val here = s?.let { st -> remember(st) { com.noor.app.data.PrayerProvider.place(st)?.countryCode } }
    val all = remember(world, lang) {
        val collator = Collator.getInstance(Locale.forLanguageTag(if (lang == com.noor.prayer.text.Langs.IN) "id" else lang.tag))
        world?.countries()?.map { it to WorldStore.countryName(it, lang) }?.sortedWith { a, b -> collator.compare(a.second, b.second) }.orEmpty()
    }
    val shown = remember(all, filter) {
        val f = WorldPlaces.fold(filter.trim())
        if (f.isEmpty()) all else all.filter { (cc, name) -> WorldPlaces.fold(name).contains(f) || WorldPlaces.fold(WorldStore.countryName(cc, false)).contains(f) || cc.equals(filter.trim(), true) }
    }
    Pane(contentPadding, stringResource(R.string.loc_browse), onBack) {
        SearchField(filter, stringResource(R.string.loc_countries_filter), onChange = { filter = it })
        if (world == null) Loading()
        LazyColumn(Modifier.fillMaxSize()) {
            if (filter.isBlank() && here != null) all.firstOrNull { it.first == here }?.let { (cc, name) ->
                item(key = "here") { PlaceRow(flag = Flags.emoji(cc), title = name, subtitle = null, chevron = true) { onCountry(cc) } }
                item(key = "hereSep") { Hairline() }
            }
            // Israel and Palestine are both named Palestine (the display rule): each says its largest places, so the
            // two rows can be told apart.
            items(shown, key = { it.first }, contentType = { "country" }) { (cc, name) ->
                val twin = all.count { it.second == name } > 1
                val sub = if (twin) remember(world, cc, lang) { world?.largest(cc, 3)?.joinToString(PlaceText.comma(lang)) { PlaceText.of(it, lang) } } else null
                PlaceRow(flag = Flags.emoji(cc), title = name, subtitle = sub, chevron = true) { onCountry(cc) }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

/**
 * What a country's regions are called (emirates, states, governorates, provinces, regions). (0.35, bug hunt E12: string
 * resources in all eleven languages; until 0.34 English and Arabic only, so the nine read "Provinces".)
 */
internal fun regionsWord(cc: String): Int = when (cc) {
    "AE" -> R.string.loc_regions_emirates
    "US", "IN", "MY", "NG", "SD", "SS", "AU", "MX", "BR", "DE", "AT", "VE", "TR" -> R.string.loc_regions_states
    "EG", "JO", "IQ", "SY", "YE", "OM", "KW", "BH", "PS", "LB", "TN" -> R.string.loc_regions_governorates
    "CA", "PK", "IR", "AF", "ID", "CN", "ZA", "IT", "ES", "NL", "AR", "PH", "KR", "DZ" -> R.string.loc_regions_provinces
    else -> R.string.loc_regions_regions
}

/**
 * (25 December 2026) True from the first time [now] is: a list whose rows are worked out in the background is drawn once it
 * has them. Drawn empty for a moment, it could not come back to the place it was left at.
 */
@Composable
private fun onceReady(now: Boolean): Boolean {
    val was = remember { booleanArrayOf(false) }
    if (now) was[0] = true
    return was[0]
}

/** One place in a list, opening its areas (or choosing it at once when it has none). */
@Composable
private fun OpenablePlace(p: WorldPlaces.Place, ar: Boolean, opener: PlaceOpener, showRegion: Boolean) =
    PlaceItem(p, ar, showRegion = showRegion, inCountry = true, busy = opener.opening == p.row) { opener.touch(p) }

/**
 * (25 December 2026) Opens the place touched in a page's list, its areas worked out in the background in the page's [scope].
 * It was the row's own: a row that left the list meanwhile (the search cleared, the list scrolled) took the answer with it,
 * and the page stood as opening for ever: no place on it answered a touch until the page was left.
 */
private class PlaceOpener(
    private val scope: kotlinx.coroutines.CoroutineScope, private val world: () -> WorldPlaces?,
    private val onCity: (WorldPlaces.Place, List<WorldPlaces.Place>) -> Unit,
) {
    /** The row whose place is being opened: it shows so, and no other is opened meanwhile. */
    var opening by mutableStateOf<Int?>(null)
        private set

    fun touch(p: WorldPlaces.Place) {
        if (opening != null) return
        val w = world()
        if (p.neighbourhood || w == null) { onCity(p, emptyList()); return }
        opening = p.row
        scope.launch {
            val areas = try { withContext(Dispatchers.Default) { w.areas(p) } } finally { opening = null }
            onCity(p, areas)
        }
    }
}

@Composable
private fun rememberPlaceOpener(world: WorldPlaces?, onCity: (WorldPlaces.Place, List<WorldPlaces.Place>) -> Unit): PlaceOpener {
    val scope = rememberCoroutineScope()
    val worldNow = androidx.compose.runtime.rememberUpdatedState(world); val onCityNow = androidx.compose.runtime.rememberUpdatedState(onCity)
    return remember { PlaceOpener(scope, { worldNow.value }) { p, areas -> onCityNow.value(p, areas) } }
}

/** A country with regions: its largest cities at a glance, then its regions; a search across the whole country. */
@Composable
private fun RegionsPane(contentPadding: PaddingValues, vm: LocationViewModel, countryCode: String, onBack: () -> Unit,
                        onRegion: (WorldPlaces.Region) -> Unit, onCity: (WorldPlaces.Place, List<WorldPlaces.Place>) -> Unit) {
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    val c = NoorTheme.colors
    val world = vm.world.collectAsStateWithLifecycle().value
    var filter by rememberSaveable { mutableStateOf("") }
    val opener = rememberPlaceOpener(world, onCity)
    val country = WorldStore.countryName(countryCode, lang)
    val regions by produceState<List<WorldPlaces.Region>?>(null, world, countryCode, ar) { value = world?.let { w -> withContext(Dispatchers.Default) { w.regions(countryCode, ar) } } }
    val largestOrNone by produceState<List<WorldPlaces.Place>?>(null, world, countryCode) { value = world?.let { w -> withContext(Dispatchers.Default) { w.largest(countryCode, 6) } } }
    val largest = largestOrNone.orEmpty()
    val found by produceState<List<WorldPlaces.Place>?>(null, world, filter) {
        val f = filter.trim()
        value = if (f.length < 2) null else world?.let { w -> withContext(Dispatchers.Default) { PlaceText.search(w, f, 200, countryCode) } }
    }
    val uiw = uiWords()
    val f2 = Formatter(ar, vm.settings.collectAsStateWithLifecycle().value?.numerals ?: com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H12, uiw)
    Pane(contentPadding, (Flags.emoji(countryCode)?.let { "$it  " } ?: "") + country, onBack) {
        SearchField(filter, stringResource(R.string.loc_find_in, country), onChange = { filter = it })
        if (regions == null) Loading()
        if (onceReady(if (filter.trim().length < 2) regions != null && largestOrNone != null else found != null)) LazyColumn(Modifier.fillMaxSize()) {
            val f = found
            if (f != null) {
                items(f, key = { "f" + it.row }, contentType = { "place" }) { p -> OpenablePlace(p, ar, opener, showRegion = true) }
                if (f.isEmpty()) item {
                    Text(stringResource(R.string.search_no_results, filter), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp))
                }
            } else {
                if (largest.isNotEmpty()) item { SectionLabel(stringResource(R.string.loc_largest_cities)) }
                items(largest, key = { "l" + it.row }, contentType = { "place" }) { p -> OpenablePlace(p, ar, opener, showRegion = true) }
                item { SectionLabel(stringResource(regionsWord(countryCode))) }
                items(regions.orEmpty(), key = { "r" + it.index }, contentType = { "region" }) { r ->
                    val name = PlaceText.of(r, lang).ifBlank { stringResource(R.string.loc_other_places) }
                    // (0.25, second review) The largest place is named only where it says something the region's own
                    // name does not ("Eastern Province: Largest: Dammam"); "Ajman: Largest: Ajman" said it twice.
                    val largestName = r.largest?.let { PlaceText.of(it, lang) }?.takeIf { l ->
                        val a = PlaceText.key(l); val b = PlaceText.key(name)
                        a.isNotEmpty() && !b.contains(a) && !a.contains(b)
                    }
                    val count = pluralStringResource(R.plurals.loc_places_count, r.places, f2.number(r.places))
                    PlaceRow(icon = Icons.Rounded.Public, title = name, chevron = true,
                        // (0.32 bug hunt: the count as its plural, "1 place", «٥ أماكن»; the line said "1 places" and «٥ مكانًا».)
                        subtitle = if (largestName != null) stringResource(R.string.loc_region_sub, largestName, count) else count) { onRegion(r) }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

/**
 * The towns and cities of a region (or of a whole small country): largest first; the villages and places GeoNames has
 * no population for are folded under one row, so a long list never comes all at once.
 */
@Composable
private fun CitiesPane(contentPadding: PaddingValues, vm: LocationViewModel, countryCode: String, region: WorldPlaces.Region?, onBack: () -> Unit,
                       onCity: (WorldPlaces.Place, List<WorldPlaces.Place>) -> Unit) {
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    val world = vm.world.collectAsStateWithLifecycle().value
    var filter by rememberSaveable { mutableStateOf("") }
    val opener = rememberPlaceOpener(world, onCity)
    var villagesOpen by rememberSaveable { mutableStateOf(false) }
    val cities by produceState<List<WorldPlaces.Place>?>(null, world, countryCode, region) {
        value = world?.let { w -> withContext(Dispatchers.Default) { if (region != null) w.cities(region) else w.cities(countryCode) } }
    }
    val filtered by produceState<List<WorldPlaces.Place>?>(null, world, filter, cities) {
        val f = filter.trim()
        value = if (f.length < 2) null else world?.let { w -> withContext(Dispatchers.Default) {
            // (0.32 bug hunt) In a region, the whole country's matches are searched before keeping the region's: the
            // country's 300 largest matches, taken first, could all lie in other regions ("No place matches").
            if (region == null) PlaceText.search(w, f, 300, countryCode)
            else PlaceText.search(w, f, Int.MAX_VALUE, countryCode).filter { it.admin1Code == region.code }.take(300)
        } }
    }
    val regionName = region?.let { PlaceText.of(it, lang).ifBlank { stringResource(R.string.loc_other_places) } }
    val title = regionName ?: ((Flags.emoji(countryCode)?.let { "$it  " } ?: "") + WorldStore.countryName(countryCode, lang))
    Pane(contentPadding, title, onBack) {
        SearchField(filter, stringResource(R.string.loc_find_in, regionName ?: WorldStore.countryName(countryCode, lang)), onChange = { filter = it })
        val all = filtered ?: cities
        if (all == null) Loading()
        // (0.33) Kept until the list changes. Both were worked out again at every recomposition of this page (each
        // letter typed in the filter, each tap on a place, the villages opened): for a large region, thousands of
        // names folded and sorted on the main thread each time.
        val searched = filtered != null
        val towns = remember(all, searched) { all.orEmpty().filter { searched || it.population > 0 } }
        val villages = remember(all, searched) { if (searched) emptyList() else all.orEmpty().filter { it.population <= 0 }.sortedBy { WorldPlaces.sortKey(it.name) } }
        if (onceReady(if (filter.trim().length < 2) cities != null else filtered != null)) LazyColumn(Modifier.fillMaxSize()) {
            items(towns, key = { it.row }, contentType = { "place" }) { p -> OpenablePlace(p, ar, opener, showRegion = region == null) }
            if (villages.isNotEmpty()) {
                item(key = "villages") {
                    val uiw = uiWords()
                    val f2 = Formatter(ar, vm.settings.collectAsStateWithLifecycle().value?.numerals ?: com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H12, uiw)
                    PlaceRow(icon = Icons.Rounded.Place, title = stringResource(R.string.loc_villages, f2.number(villages.size)), subtitle = null,
                        chevron = !villagesOpen) { villagesOpen = !villagesOpen }
                }
                if (villagesOpen) items(villages, key = { "v" + it.row }, contentType = { "place" }) { p -> OpenablePlace(p, ar, opener, showRegion = region == null) }
            }
            if (filtered != null && filtered!!.isEmpty()) item {
                Text(stringResource(R.string.search_no_results, filter), style = MaterialTheme.typography.bodyMedium, color = NoorTheme.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp))
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun AreasPane(contentPadding: PaddingValues, vm: LocationViewModel, city: WorldPlaces.Place, areas: List<WorldPlaces.Place>, onBack: () -> Unit,
                      onPick: (WorldPlaces.Place) -> Unit, onMap: () -> Unit) {
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    var filter by rememberSaveable { mutableStateOf("") }
    val cityName = PlaceText.of(city, lang)
    // (0.33: the filter folded once for the list, not once for each of its places; the same places.)
    val shown = remember(areas, filter) { if (filter.isBlank()) areas else PlaceText.key(filter.trim()).let { f -> areas.filter { PlaceText.matchesKey(it, f) } } }
    Pane(contentPadding, stringResource(R.string.loc_areas_title, cityName), onBack) {
        SearchField(filter, stringResource(R.string.loc_areas_filter), onChange = { filter = it })
        LazyColumn(Modifier.fillMaxSize()) {
            if (filter.isBlank()) {
                item { PlaceRow(icon = Icons.Rounded.Place, title = stringResource(R.string.loc_city_centre, cityName), subtitle = null) { onPick(city) } }
                item { PlaceRow(icon = Icons.Rounded.Map, title = stringResource(R.string.loc_pin_exact), subtitle = null) { onMap() } }
            }
            // (0.25, second review) One heading over the list, where "District" stood under almost every row (and
            // not under the others, so the rows were of two heights).
            if (shown.isNotEmpty()) item { SectionLabel(stringResource(R.string.loc_areas_header)) }
            items(shown, key = { it.row }, contentType = { "place" }) { p -> PlaceItem(p, ar, showRegion = false, showKind = false) { onPick(p) } }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Confirmation: the exact point, its time zone and today's times there.

@Composable
private fun ConfirmPane(contentPadding: PaddingValues, vm: LocationViewModel, onBack: () -> Unit, onAdjust: (GeoPoint) -> Unit, onSaved: () -> Unit) {
    val c = NoorTheme.colors
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    val s = vm.settings.collectAsStateWithLifecycle().value
    val preview = vm.preview.collectAsStateWithLifecycle().value
    val uiw = uiWords()
    val f = Formatter(ar, s?.numerals ?: com.noor.app.data.Numerals.WESTERN, s?.timeFormat ?: com.noor.app.data.TimeFormat.H12, uiw)
    Pane(contentPadding, stringResource(R.string.loc_confirm_title), onBack) {
        if (preview == null) {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(28.dp), color = c.gold, strokeWidth = 2.5.dp)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.loc_naming), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
            return@Pane
        }
        val p = preview.picked
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Noor.Gap)) {
            // The point on the satellite picture.
            Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(Noor.CardRadius))) {
                val state = remember(p.point, preview.zoom) { MapState(p.point, preview.zoom) }
                TileMap(state, MapLayer.SATELLITE, rememberTileCache(), Modifier.fillMaxSize())
                Pin(Modifier.align(Alignment.Center), lifted = false)
            }
            Column(Modifier.padding(horizontal = 4.dp)) {
                val cc = p.countryCode
                // (0.25, second review) A point named after a district leads with its city, the district under it.
                val city = preview.city
                val title = if (city != null) PlaceText.of(city, lang) else PlaceText.of(p, lang)
                val under = if (city != null) listOfNotNull(PlaceText.of(p, lang),
                    cc?.let { WorldStore.countryName(it, lang) }).joinToString(PlaceText.comma(lang))
                    else PlaceText.contextOf(p, lang)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Flags.emoji(cc)?.let { Text(it, fontSize = 22.sp, modifier = Modifier.padding(end = 10.dp)) }
                    Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                }
                under?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary) }
            }
            GlassCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Fact(stringResource(R.string.loc_coordinates), coords(p.point))
                Spacer(Modifier.height(12.dp))
                val zone = ZoneLaw.of(p.zoneId)
                val now = Instant.now()
                // (0.25: the zone's name on the line, its offset with the small print under it. On one line they broke
                // on a phone after the dot between them, which then hung at the end of the first. Second review: the
                // name as people say it, without the database's "(Asia/Riyadh)", and the offset as "UTC+3".)
                val (zoneName, offset) = zoneText(p.zoneId, lang, f, now)
                val utc = stringResource(R.string.loc_utc_offset, offset).trim()
                Fact(stringResource(R.string.loc_time_zone), zoneName ?: utc)
                val dst = zone.rules.isDaylightSavings(now)
                val changes = zone.rules.nextTransition(now) != null && ZoneLaw.everyYear(zone)
                // (0.30 text pass: a line on daylight saving only where the clocks change; none where they never do.)
                val dstLine = when { dst -> stringResource(R.string.loc_dst_now); changes -> stringResource(R.string.loc_dst_rule); else -> null }
                val small = listOfNotNull(utc.takeIf { zoneName != null }, dstLine).joinToString("  ·  ")
                if (small.isNotEmpty()) Text(small,
                    style = com.noor.app.ui.settings.FootnoteStyle, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
            }
            preview.day?.let { day ->
                GlassCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                    Text(stringResource(R.string.loc_today_times), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    for (pr in Prayer.entries) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(f.prayerName(pr, day.date), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.weight(1f))
                            Text(day.clock[pr]?.let { f.timeText(it) } ?: "—", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = c.textPrimary)
                        }
                    }
                    val method = if (ar) preview.methodAr else preview.methodEn
                    // (0.35: with Asr calculated for the school the user chose, said, so it is not called official.)
                    Text(stringResource(if (preview.official) R.string.loc_official else R.string.loc_method, method) +
                        if (preview.official && preview.asrCalculated) "\n" + stringResource(R.string.basis_asr_calculated) else "", style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        // 0.25: the app's own buttons, the one that finishes first and full width, the other quiet under it (they
        // were two boxes side by side, of a shape no other page has).
        Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
            PrimaryButton(stringResource(R.string.loc_use_this), Modifier.fillMaxWidth()) { vm.save(p, onSaved) }
            SecondaryButton(stringResource(R.string.loc_adjust_pin), Modifier.fillMaxWidth()) { onAdjust(p.point) }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    val c = NoorTheme.colors
    Text(label, style = MaterialTheme.typography.labelMedium, color = c.textMuted)
    Text(value, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
}

// ---------------------------------------------------------------------------------------------------------------------
// The map: satellite or street, a fixed pin in the middle, search, my location.

@Composable
private fun MapPane(vm: LocationViewModel, start: GeoPoint?, startZoom: Double, onBack: () -> Unit, onPinned: (GeoPoint) -> Unit) {
    val c = NoorTheme.colors
    val ar = isArabicUi()
    val lang = com.noor.app.ui.components.uiLang()
    val state = remember { MapState(start ?: GeoPoint(21.4225, 39.8262), if (start == null) 2.5 else startZoom) }
    val cache = rememberTileCache()
    var layer by rememberSaveable { mutableStateOf(MapLayer.SATELLITE) }
    val scope = rememberCoroutineScope()
    val world = vm.world.collectAsStateWithLifecycle().value
    var label by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = vm.search.collectAsStateWithLifecycle().value
    var searching by remember { mutableStateOf(false) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun closeSearch() { searching = false; keyboard?.hide(); focus.clearFocus() }
    LaunchedEffect(state.moving) { if (state.moving) closeSearch() }
    // The place under the pin, once the map rests.
    LaunchedEffect(world) {
        val w = world ?: return@LaunchedEffect
        PinName(lang, { p, km -> w.nearest(p, km) }) { vm.store.nameAt(it, lang) }.follow(state) { label = it }
    }
    Box(Modifier.fillMaxSize().background(layer.ground)) {
        TileMap(state, layer, cache, Modifier.fillMaxSize())
        com.noor.app.ui.components.PageBars.Ground(dark = layer == MapLayer.SATELLITE)
        Pin(Modifier.align(Alignment.Center), lifted = state.moving)
        // Top: back and search, and what the search finds.
        val found: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = if (!searching || query.isBlank()) null else ({
            search.coordinates?.let { p -> item { PlaceRow(icon = Icons.Rounded.Place, title = stringResource(R.string.loc_use_coords), subtitle = coords(p)) {
                closeSearch(); scope.launch { state.animateTo(p, 17.0) } } } }
            items(search.offline.take(25), key = { "o" + it.row }) { p -> PlaceItem(p, ar) {
                closeSearch(); scope.launch { state.animateTo(p.point, if (p.neighbourhood) 15.5 else if (p.population > 200_000) 12.0 else 14.0) } } }
            itemsIndexed(search.online, key = { i, _ -> "n$i" }) { _, f -> // (as in the search's own list)
                PlaceRow(flag = Flags.emoji(f.countryCode), title = f.title, subtitle = f.subtitle) { closeSearch(); scope.launch { state.animateTo(f.point, 16.5) } }
            }
            if (search.searchingOnline) item { MapSearching() }
        })
        // Right: layers, zoom, my location.
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Rounded.Layers, stringResource(if (layer == MapLayer.SATELLITE) R.string.loc_map_streets else R.string.loc_map_satellite)) {
                layer = if (layer == MapLayer.SATELLITE) MapLayer.STREETS else MapLayer.SATELLITE
            }
            RoundButton(Icons.Rounded.Add, stringResource(R.string.loc_zoom_in)) { scope.launch { state.animateTo(state.center, state.zoom + 1) } }
            RoundButton(Icons.Rounded.Remove, stringResource(R.string.loc_zoom_out)) { scope.launch { state.animateTo(state.center, state.zoom - 1) } }
            if (vm.hasLocationPermission()) RoundButton(Icons.Rounded.MyLocation, stringResource(R.string.loc_my_location)) {
                scope.launch { vm.lastPosition()?.let { state.animateTo(it, 16.5) } }
            }
        }
        // Bottom: what is under the pin, and the button.
        MapFoot(label, { coords(state.center) }, layer.attribution, cache.offline, Modifier.align(Alignment.BottomCenter)) { onPinned(state.center) }
        // (Journeys, 25 December 2026) Last, so that the list of results lies over the buttons: they took the taps at a row's end.
        MapHead(query, { query = it; searching = it.isNotBlank(); vm.setQuery(it, ar) }, onBack, found)
    }
}

/**
 * (Journeys, 25 December 2026) Under the glass of what floats over the map a ground as solid as the round buttons': in the dark
 * theme the glass alone was clear, and nothing on it could be read.
 */
private fun Modifier.mapGround(c: com.noor.app.ui.theme.NoorColors, corner: androidx.compose.ui.unit.Dp = Noor.CardRadius) = background(c.surfaceRaised, RoundedCornerShape(corner))

/** The dark ground under the satellite pictures, before they are there. */
private val MapInk = Color(0xFF0B1A2A)
/** (Journeys, 25 December 2026) A layer's ground is as dark or as light as its pictures: the clock can be read before they come. */
internal val MapLayer.ground: Color get() = if (this == MapLayer.SATELLITE) MapInk else Color(0xFFE9E5DC)

/**
 * The map's head: back and search, and what the search has [found]. (0.25, second review: the app's own gold chevron and its
 * pill search field, on one pane of glass that floats over the picture, as the panel at the bottom does; they were an arrow in
 * a circle and a rounded box, the map's own controls.)
 */
@Composable
internal fun MapHead(query: String, onQuery: (String) -> Unit, onBack: () -> Unit, found: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)?) {
    val c = NoorTheme.colors
    // (A screen reader meets the search and all it has found first, then the buttons.)
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).semantics { isTraversalGroup = true; traversalIndex = -1f }) {
        // (The light theme's bar is white enough by itself, over any map. In the dark one the raised glass would be too light for the hint.)
        val ground = if (c.isDark) Modifier.mapGround(c, 30.dp) else Modifier
        GlassCard(Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(30.dp)).then(ground), corner = 30.dp, padding = 4.dp, highlighted = !c.isDark) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.noor.app.ui.components.BackButton(onBack)
                Box(Modifier.weight(1f)) { SearchField(query, stringResource(R.string.loc_map_search), raised = true, onChange = onQuery) }
            }
        }
        if (found != null) GlassCard(Modifier.fillMaxWidth().heightIn(max = 340.dp).padding(top = 6.dp).mapGround(c), padding = 0.dp) { LazyColumn(content = found) }
    }
}

/** The last line of the results while the online search is under way. */
@Composable
internal fun MapSearching() =
    Text(stringResource(R.string.loc_online_searching), style = MaterialTheme.typography.bodySmall, color = NoorTheme.colors.textMuted, modifier = Modifier.padding(16.dp))

/** The map's foot: a word where there is no connection, the place under the pin with its button, and the map's [sources]. */
@Composable
internal fun MapFoot(place: String?, point: @Composable () -> String, sources: String, offline: Boolean, modifier: Modifier = Modifier, onUse: () -> Unit) {
    val c = NoorTheme.colors
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
        // (0.25, second review: a card of the panel's own glass, where it was a black banner of another app.)
        val solid = Modifier.shadow(12.dp, RoundedCornerShape(Noor.CardRadius)).mapGround(c)
        if (offline) GlassCard(Modifier.fillMaxWidth().padding(bottom = 8.dp).then(solid), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudOff, null, tint = c.textSecondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.loc_map_offline), style = com.noor.app.ui.settings.FootnoteStyle, color = c.textPrimary)
            }
        }
        GlassCard(Modifier.fillMaxWidth().then(solid), padding = 16.dp) {
            Text(place ?: stringResource(R.string.loc_map_hint), style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(point(), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Spacer(Modifier.height(12.dp))
            PrimaryButton(stringResource(R.string.loc_use_this), Modifier.fillMaxWidth(), onUse)
        }
        // (On a strip of its own: over a bright picture the white line could not be read.)
        Text(sources, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color.White.copy(alpha = 0.9f), maxLines = 2,
            modifier = Modifier.padding(top = 6.dp).background(MapInk.copy(alpha = 0.85f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** The pin: its point is exactly the centre of the map. It lifts while the map moves. */
@Composable
internal fun Pin(modifier: Modifier, lifted: Boolean) {
    val c = NoorTheme.colors
    val lift by animateFloatAsState(if (lifted) 1f else 0f, tween(160), label = "pinLift")
    Canvas(modifier.size(44.dp, 88.dp)) {
        // The tip at the centre of this box (which is the centre of the map); the head above it.
        val tip = Offset(size.width / 2, size.height / 2)
        val up = 10.dp.toPx() * lift
        drawCircle(Color.Black.copy(alpha = 0.35f), radius = 3.dp.toPx() + 2.dp.toPx() * lift, center = tip)
        val head = Offset(tip.x, tip.y - 30.dp.toPx() - up)
        val r = 13.dp.toPx()
        val path = Path().apply {
            moveTo(tip.x, tip.y - up)
            lineTo(head.x - r * 0.72f, head.y + r * 0.7f)
            lineTo(head.x + r * 0.72f, head.y + r * 0.7f)
            close()
        }
        drawPath(path, c.gold)
        drawCircle(c.gold, r, head)
        drawCircle(Color.White, r, head, style = Stroke(2.dp.toPx()))
        drawCircle(Color.White, r * 0.38f, head)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Coordinates typed by hand.

@Composable
private fun CoordinatesDialog(onDismiss: () -> Unit, onPoint: (GeoPoint) -> Unit) {
    val c = NoorTheme.colors
    var lat by rememberSaveable { mutableStateOf("") }
    var lon by rememberSaveable { mutableStateOf("") }
    val point = remember(lat, lon) { if (lon.isBlank()) Coordinates.parse(lat) else Coordinates.parse("$lat, $lon") }
    val tried = lat.isNotBlank() && (lon.isNotBlank() || lat.length > 6)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        title = { Text(stringResource(R.string.loc_coords), color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CoordField(lat, stringResource(R.string.loc_coords_lat)) { lat = it }
                CoordField(lon, stringResource(R.string.loc_coords_lon)) { lon = it }
                Text(stringResource(R.string.loc_coords_example), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                if (point != null) Text(coords(point), style = MaterialTheme.typography.bodyMedium, color = c.goldText)
                else if (tried) Text(stringResource(R.string.loc_coords_invalid), style = MaterialTheme.typography.bodySmall, color = c.danger)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { point?.let(onPoint) }, enabled = point != null) {
                Text(stringResource(R.string.loc_continue), color = if (point != null) c.goldText else c.textMuted)
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel), color = c.textSecondary) } },
    )
}

@Composable
private fun CoordField(value: String, label: String, onChange: (String) -> Unit) {
    val c = NoorTheme.colors
    TextField(value, onChange, singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(focusedContainerColor = c.glassRaised, unfocusedContainerColor = c.glass, cursorColor = c.gold,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedLabelColor = c.goldText),
        modifier = Modifier.fillMaxWidth())
}

// ---------------------------------------------------------------------------------------------------------------------
// Pieces.

/**
 * Coordinates as maps and GPS apps write them: "25.20480° N, 55.27080° E"; in Arabic "25.20480° ش، 55.27080° ق"
 * (each number kept whole, left to right, inside the Arabic sentence), with the digits chosen in the settings.
 */
@Composable
internal fun coords(p: GeoPoint): String {
    val ar = isArabicUi()
    if (!ar) return Coordinates.format(p)
    val numerals = (androidx.lifecycle.viewmodel.compose.viewModel<LocationViewModel>().settings.collectAsStateWithLifecycle().value?.numerals)
        ?: com.noor.app.data.Numerals.WESTERN
    return arabicCoords(p, numerals)
}

/** [coords] in Arabic, with [numerals]. */
internal fun arabicCoords(p: GeoPoint, numerals: com.noor.app.data.Numerals): String {
    val f = Formatter(true, numerals, com.noor.app.data.TimeFormat.H24)
    // Left-to-right marks around each number keep "31.20180°" whole inside the Arabic sentence (as Formatter.degrees).
    // (0.32 bug hunt: with Arabic-Indic digits the Arabic decimal separator, as Formatter.degrees and the Qibla and Moon
    // pages write it; it was a Western point between Arabic-Indic digits.)
    fun sep(s: String) = if (numerals == com.noor.app.data.Numerals.ARABIC_INDIC) s.replace('.', '٫') else s
    fun n(v: Double) = "\u200E" + sep(f.digits("%.5f".format(Locale.ROOT, kotlin.math.abs(v)))) + f.bidiJoin + "°\u200E"
    return n(p.latitude) + " " + (if (p.latitude >= 0) "ش" else "ج") + "، " + n(p.longitude) + " " + (if (p.longitude >= 0) "ق" else "غ")
}

/**
 * The time zone in words, and its offset from UTC: ("Gulf Standard Time", "+4"), ("India Standard Time", "+5:30"),
 * (null, "-3:30") where Android has no name for it in that language; "" for UTC itself. The offset is in the user's
 * digits, kept left to right inside an Arabic sentence, and is shown as "UTC+4" (`loc_utc_offset`). (0.25, second
 * review: no longer "Gulf Standard Time (Asia/Dubai) · UTC+04:00": the database's name and the zero-padded hours are a
 * programmer's way to write it.)
 */
internal fun zoneText(zoneId: String, ar: Boolean, f: Formatter, now: Instant = Instant.now()): Pair<String?, String> =
    zoneText(zoneId, if (ar) com.noor.prayer.text.Langs.AR else com.noor.prayer.text.Langs.EN, f, now)

/**
 * (0.35, bug hunt E12) In any of the app's languages, from Android's own data (until 0.34 English for all but Arabic). A
 * name Android has only in another script (Latin in Arabic, say) is not shown: the offset alone is.
 */
internal fun zoneText(zoneId: String, lang: com.noor.prayer.text.Lang, f: Formatter, now: Instant = Instant.now()): Pair<String?, String> {
    val zone = ZoneLaw.of(zoneId)
    val offset = zone.rules.getOffset(now)
    // (Android has the names, by its own zone; none where it does not know the zone at all.)
    val tz = com.noor.prayer.geo.KnownZones.of(zoneId)?.let { java.util.TimeZone.getTimeZone(ZoneId.of(it)) }
    val name = tz?.getDisplayName(zone.rules.isDaylightSavings(now), java.util.TimeZone.LONG, Locale.forLanguageTag(if (lang == com.noor.prayer.text.Langs.IN) "id" else lang.tag))
        ?.takeIf { it.isNotBlank() && !it.startsWith("GMT") && (lang.script == com.noor.prayer.text.Script.LATIN || com.noor.prayer.geo.PlaceScript.fits(it, lang)) }
    return name to utcOffset(offset.totalSeconds, f)
}

/** An offset from UTC as people write it: "+4", "-3:30", "+5:45"; "" for none. */
internal fun utcOffset(totalSeconds: Int, f: Formatter): String {
    if (totalSeconds == 0) return ""
    val m = kotlin.math.abs(totalSeconds) / 60
    val text = (if (totalSeconds < 0) "-" else "+") + f.number(m / 60) + (if (m % 60 != 0) ":" + f.digits("%02d".format(Locale.ROOT, m % 60)) else "")
    return if (f.arabic) "‎" + text + "‎" else text
}

@Composable
private fun Header(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    com.noor.app.ui.components.NavBar(title, onBack, modifier)
}

@Composable
private fun SearchField(value: String, hint: String, raised: Boolean = false, onChange: (String) -> Unit) {
    // 0.14: the app's one search field. (0.25, second review: the map's too, inside its floating pane of glass; it
    // had a rounded box of its own.)
    com.noor.app.ui.components.NoorSearchField(value, onChange, hint, if (raised) Modifier else Modifier.padding(top = 4.dp, bottom = 12.dp))
}

/**
 * A location page other than the map: the slim bar across the whole screen (its chevron where every page has it),
 * and under it a column of readable width, centred: on a foldable's inner screen or a tablet the rows do not run
 * 800 dp wide (0.9.7; 0.25, second review: [com.noor.app.ui.components.Page.MaxWidth], as every other page).
 */
@Composable
private fun Pane(contentPadding: PaddingValues, title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(contentPadding), horizontalAlignment = Alignment.CenterHorizontally) {
        Header(title, onBack, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.widthIn(max = com.noor.app.ui.components.Page.MaxWidth).fillMaxWidth().weight(1f).padding(horizontal = 16.dp), content = content)
    }
}

@Composable
private fun OptionRow(icon: ImageVector, title: String, subtitle: String?, selected: Boolean = false, onClick: () -> Unit) {
    val c = NoorTheme.colors
    // 0.25: the very row of every other grouped list (0.14 had copied its tile and small print); what is chosen now
    // carries the gold check a chosen thing has everywhere in the app (it was a green dot).
    com.noor.app.ui.settings.SettingsItem(icon, title, subtitle, onClick,
        trailing = if (selected) ({ Icon(Icons.Rounded.Check, stringResource(R.string.loc_chosen), tint = c.gold, modifier = Modifier.size(22.dp)) }) else null)
}

@Composable
private fun PlaceItem(p: WorldPlaces.Place, ar: Boolean, showRegion: Boolean = true, inCountry: Boolean = false, busy: Boolean = false,
                      showKind: Boolean = true, onClick: () -> Unit) {
    val lang = com.noor.app.ui.components.uiLang()
    val region = if (ar) p.regionNameAr else (if (lang != com.noor.prayer.text.Langs.EN) p.regionNameIn(lang) else null)
        ?: p.regionName.takeIf { it.isNotBlank() && it != p.name }?.let { PlaceText.latin(it, p.countryCode, lang) }
    val sub = listOfNotNull(
        if (p.neighbourhood && showKind) stringResource(R.string.loc_neighbourhood) else null,
        region.takeIf { showRegion }, WorldStore.countryName(p.countryCode, lang).takeIf { showRegion && !inCountry },
    ).joinToString(PlaceText.comma(lang))
    PlaceRow(flag = Flags.emoji(p.countryCode).takeIf { showRegion && !inCountry }, icon = if (inCountry || !showRegion) Icons.Rounded.Place else null,
        title = PlaceText.of(p, lang), subtitle = sub.ifBlank { null }, busy = busy, onClick = onClick)
}

@Composable
internal fun PlaceRow(flag: String? = null, icon: ImageVector? = null, title: String, subtitle: String?, chevron: Boolean = false, busy: Boolean = false, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Noor.RowRadius)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        when {
            icon != null -> Icon(icon, null, tint = c.goldText, modifier = Modifier.width(36.dp).size(22.dp))
            flag != null -> Text(flag, fontSize = 22.sp, modifier = Modifier.width(36.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = c.gold, strokeWidth = 2.dp)
        else if (chevron) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp), color = NoorTheme.colors.textMuted,
        modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 4.dp))
}

@Composable
private fun Hairline() = Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(NoorTheme.colors.separator)) // (from under the rows' text, as in every list)

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(Modifier.size(24.dp), color = NoorTheme.colors.gold, strokeWidth = 2.dp)
}

@Composable
private fun RoundButton(icon: ImageVector, description: String?, onClick: () -> Unit) {
    val c = NoorTheme.colors
    // (0.25, second review: with the lit edge of the panels over the map.)
    Box(Modifier.size(48.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(c.surfaceRaised)
        .glassEdge(CircleShape, c.glassEdge, c.glassEdgeLow).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .semantics { if (description != null) contentDescription = description }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    com.noor.app.ui.components.NoorButton(text, onClick, modifier)
}

@Composable
private fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    com.noor.app.ui.components.NoorButton(text, onClick, modifier, kind = com.noor.app.ui.components.ButtonKind.Plain)
}
