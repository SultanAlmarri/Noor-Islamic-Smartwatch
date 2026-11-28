package com.noor.app.ui.moon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.app.R
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsViewModel
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.today.MoonDisc
import com.noor.app.ui.today.MoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.astro.MoonReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * (0.27) What opens the Moon page: given by the app's navigation (MainActivity); a tap on the Moon in the home sky calls
 * it (LivingSky). Null where there is no page to open (previews, widgets).
 */
val LocalOpenMoon = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * (0.27) The Moon page: the Moon as it looks now from the user's place (its true phase, the tilt of its lit side and of
 * its face, as on the home sky), then a few figures, every one from the app's own ephemeris ([MoonReport], tested against
 * JPL's DE421): its phase and how much of it is lit, its age since the new moon, where it is in the sky, how far and how
 * large, today's moonrise and moonset, the next new and full moons, and the Hijri month as the app's calendar has it.
 * Nothing about sighting the crescent or the start of a month: that is for the authorities.
 *
 * [at] fixes the moment (tests); otherwise now, kept up to date every half minute.
 */
@Composable
fun MoonScreen(contentPadding: PaddingValues, onBack: () -> Unit, at: Instant? = null) {
    val ar = isArabicUi()
    val c = NoorTheme.colors
    val st = androidx.lifecycle.viewmodel.compose.viewModel<SettingsViewModel>().settings.collectAsStateWithLifecycle().value
    val f = Formatter(ar, st?.numerals ?: com.noor.app.data.Numerals.WESTERN, st?.timeFormat ?: com.noor.app.data.TimeFormat.H12)
    var now by remember { mutableStateOf(at ?: Instant.now()) }
    if (at == null) LaunchedEffect(Unit) { while (true) { delay(30_000); now = Instant.now() } }
    val place = st?.let { PrayerProvider.place(it) }
    NoorPage(stringResource(R.string.moon_title), contentPadding, onBack = onBack) {
        if (place == null) return@NoorPage
        val minute = now.epochSecond / 60
        val report = remember(minute, place.point, place.zone) { MoonReport.of(Instant.ofEpochSecond(minute * 60), place.point, place.zone) }
        val m = report.now
        val placeName = if (ar) place.nameAr ?: place.nameEn else place.nameEn
        val phaseName = stringResource(PHASES[report.phase])
        val lit = f.number((m.illuminated * 100).roundToInt()) + if (ar) "٪" else "%"

        // The Moon itself, large, on a round window of night.
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val litLine = stringResource(R.string.moon_lit, lit)
            MoonPicture(report, Modifier.size(244.dp).semantics { contentDescription = "$phaseName, $litLine" })
            Spacer(Modifier.height(18.dp))
            Text(phaseName, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 28.sp, letterSpacing = 0.sp),
                color = c.textPrimary, textAlign = TextAlign.Center)
            Text(stringResource(R.string.moon_lit, lit), style = MaterialTheme.typography.titleMedium.merge(Tabular), color = c.textSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.moon_seen_from, placeName), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = c.textMuted, textAlign = TextAlign.Center)
        }

        SettingsSection(stringResource(R.string.moon_group_now)) {
            // (Its words kept on one line: "جهة الجنوب الغربي" broke before its last word.)
            val dir = stringResource(DIRECTIONS[((m.azimuth / 45.0).roundToInt() % 8 + 8) % 8]).replace(' ', '\u00A0')
            val alt = m.apparentAltitude
            FactRow(stringResource(R.string.moon_position),
                if (m.up) stringResource(R.string.moon_position_up, wholeDegrees(f, alt), dir) else stringResource(R.string.moon_position_down, dir))
            Divider()
            FactRow(stringResource(R.string.moon_distance), f.kilometres(m.distanceKm))
            Divider()
            FactRow(stringResource(R.string.moon_size), arcminutes(f, ar, 2 * m.semidiameter * 60))
            Divider()
            val days = floor(report.ageSeconds / 86400).toInt(); val hours = floor((report.ageSeconds % 86400) / 3600).toInt()
            // (0.27 review: in the language's own forms, "يومان و١٣ ساعة", not "2 يوم 13 ساعة"; a part that is 0 is left out.)
            val dayPart = androidx.compose.ui.res.pluralStringResource(R.plurals.moon_age_days, days, f.number(days))
            val hourPart = androidx.compose.ui.res.pluralStringResource(R.plurals.moon_age_hours, hours, f.number(hours))
            FactRow(stringResource(R.string.moon_age), when {
                days == 0 -> hourPart
                hours == 0 -> dayPart
                else -> stringResource(R.string.moon_age_join, dayPart, hourPart)
            })
        }
        SettingsSection(stringResource(R.string.moon_group_today)) {
            FactRow(stringResource(R.string.moon_rise), report.rise?.let { f.timeAt(it, place.zone) } ?: stringResource(R.string.moon_none_today))
            Divider()
            FactRow(stringResource(R.string.moon_set), report.set?.let { f.timeAt(it, place.zone) } ?: stringResource(R.string.moon_none_today))
        }
        SettingsSection(stringResource(R.string.moon_group_next)) {
            FactRow(stringResource(R.string.moon_next_new), moment(f, report.nextNew, place.zone))
            Divider()
            FactRow(stringResource(R.string.moon_next_full), moment(f, report.nextFull, place.zone))
            Divider()
            val h = HijriDate.of(now.atZone(place.zone).toLocalDate(), st?.hijriAdjust ?: 0)
            FactRow(stringResource(R.string.moon_hijri_month), "${if (ar) h.monthNameAr else h.monthNameEn} ${f.number(h.year)}" + if (ar) " هـ" else " AH")
        }
    }
}

private val PHASES = intArrayOf(
    R.string.moon_phase_new, R.string.moon_phase_waxing_crescent, R.string.moon_phase_first_quarter, R.string.moon_phase_waxing_gibbous,
    R.string.moon_phase_full, R.string.moon_phase_waning_gibbous, R.string.moon_phase_last_quarter, R.string.moon_phase_waning_crescent,
)
private val DIRECTIONS = intArrayOf(
    R.string.moon_dir_n, R.string.moon_dir_ne, R.string.moon_dir_e, R.string.moon_dir_se,
    R.string.moon_dir_s, R.string.moon_dir_sw, R.string.moon_dir_w, R.string.moon_dir_nw,
)

private const val LRM = "‎"
private fun wholeDegrees(f: Formatter, d: Double) = LRM + f.number(d.roundToInt()) + "°" + LRM
private fun arcminutes(f: Formatter, ar: Boolean, m: Double): String {
    val s = f.digits(String.format(java.util.Locale.US, "%.1f", m)).let { if (ar && it.any { ch -> ch in '٠'..'٩' }) it.replace('.', '٫') else it }
    return "$LRM$s′$LRM"
}
private fun moment(f: Formatter, t: Instant, zone: ZoneId): String {
    val d = t.atZone(zone).toLocalDate()
    return "${f.weekdayShort(d.dayOfWeek)} ${f.number(d.dayOfMonth)} ${f.monthShort(d.month)}, ${f.timeAt(t, zone)}"
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = NoorTheme.colors.separator)

@Composable
private fun FactRow(label: String, value: String) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge.merge(Tabular), color = c.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f, fill = false))
    }
}

/**
 * The Moon as it is seen from the place now, drawn by the home sky's own disc ([MoonDisc]) at the size of the page, off
 * the main thread, floating on the page itself (0.27 review: until then on a round window of night, a heavy black disc
 * on the light page and a dark ring on the dark one). Up on the picture is up in the sky there (the zenith).
 *
 * On the dark page the Moon is as it is at night: its dark part faintly in earthshine, a little of its light in the air
 * round it. On the light page it is as it is by day: the dark part is the page's own colour, and the lit soil is shown in
 * its own greys (as a photograph of the Moon is printed), with a soft shade of the page round its lit edge only, so that
 * it does not vanish into a pale page. Its phase, the tilt of its lit side and its face are the same on both.
 */
@Composable
private fun MoonPicture(report: MoonReport, modifier: Modifier) {
    val assets = LocalContext.current.assets
    val density = LocalDensity.current
    val dark = NoorTheme.colors.isDark
    val state = report.now
    val key = "${(state.brightLimb * 4).roundToInt()} ${(state.phaseAngle * 8).roundToInt()} ${(state.axis * 4).roundToInt()} ${(state.librationLon * 8).roundToInt()} ${(state.librationLat * 8).roundToInt()} $dark"
    Box(modifier, contentAlignment = Alignment.Center) {
        val sizePx = with(density) { 244.dp.roundToPx() }
        val moonR = sizePx * 0.37f
        fun paint(map: MoonFace.Map?): Pair<ImageBitmap, ImageBitmap?> {
            val pad = if (dark) 0 else SHADE_PAD
            val n = (moonR * 2).toInt() + 4 + 2 * pad
            val px = IntArray(n * n)
            MoonDisc.render(px, n, moonR, MoonLook.lightOf(state), MoonLook.faceOf(state), night = if (dark) 1f else 0f, low = 0f,
                illuminated = state.illuminated.toFloat(), map = map, exposure = if (dark) 1f else LIGHT_PAGE_EXPOSURE)
            val moon = android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
            return moon to (if (dark) null else shadeOf(px, n, moonR).asImageBitmap())
        }
        // (Off the main thread; at once where the sky is computed on the spot: renders in tests.)
        val first = remember(key, sizePx) { if (com.noor.app.ui.today.SkyCompute.synchronous) paint(MoonFace.map ?: MoonFace.load(assets)) else null }
        // (Made again when the Moon or the page's theme changes: produceState keeps its first value across new keys.)
        val holder = remember(key, sizePx) { mutableStateOf(first) }
        LaunchedEffect(key, sizePx) {
            if (holder.value == null) holder.value = withContext(Dispatchers.Default) { paint(MoonFace.map ?: withContext(Dispatchers.IO) { MoonFace.load(assets) }) }
        }
        val image = holder.value?.first
        val shade = holder.value?.second
        Canvas(Modifier.size(244.dp)) {
            val cx = size.width / 2; val cy = size.height / 2
            val lit = state.illuminated.toFloat()
            if (dark) {
                // Its light in the air round it, as on the home sky at night: faint, and only as much as it is lit.
                val r = moonR * 1.55f
                drawCircle(Brush.radialGradient(0f to Color(0xFFDCE4FF).copy(alpha = 0.10f * lit + 0.02f), 0.62f to Color(0xFFDCE4FF).copy(alpha = 0.04f * lit),
                    1f to Color.Transparent, center = Offset(cx, cy), radius = r), r, Offset(cx, cy))
            }
            image?.let { img ->
                val at = IntOffset((cx - img.width / 2f).roundToInt(), (cy - img.height / 2f).roundToInt())
                // On the light page, a soft shade round its lit edge, outside the disc only ([shadeOf]).
                shade?.let { drawImage(it, srcOffset = IntOffset.Zero, srcSize = IntSize(it.width, it.height), dstOffset = at, dstSize = IntSize(it.width, it.height)) }
                drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height), dstOffset = at, dstSize = IntSize(img.width, img.height))
            }
        }
    }
}

/** The lit soil's light on the light page (on the sky it is 1): the Moon in its own greys, not white on a pale page. */
private const val LIGHT_PAGE_EXPOSURE = 0.62f
/** Room round the disc for the light page's shade (px), and how far it spreads. */
private const val SHADE_PAD = 16
private const val SHADE_SPREAD = 5

/**
 * The light page's shade round the Moon's lit edge: the lit part's opacity, blurred (three box passes, nearly a
 * Gaussian), in the page's ink, faint, and kept outside the disc: never on its dark part, never a disc of its own (by day
 * the dark part is the sky's colour and casts nothing). [px] is [MoonDisc.render]'s picture, [n] square, radius [r].
 */
private fun shadeOf(px: IntArray, n: Int, r: Float): android.graphics.Bitmap {
    var a = FloatArray(n * n) { (px[it] ushr 24) / 255f }
    var b = FloatArray(n * n)
    repeat(3) {
        for (pass in 0..1) {
            for (j in 0 until n) for (i in 0 until n) {
                var sum = 0f; var cnt = 0
                for (k in -SHADE_SPREAD..SHADE_SPREAD) {
                    val x = if (pass == 0) i + k else i; val y = if (pass == 0) j else j + k
                    if (x in 0 until n && y in 0 until n) { sum += a[y * n + x]; cnt++ }
                }
                b[j * n + i] = sum / cnt
            }
            val t = a; a = b; b = t
        }
    }
    val c = n / 2f
    val out = IntArray(n * n)
    for (j in 0 until n) for (i in 0 until n) {
        val d = kotlin.math.hypot(i + 0.5f - c, j + 0.5f - c)
        val outside = ((d - r) / 1.5f).coerceIn(0f, 1f)
        val alpha = (0.34f * a[j * n + i] * outside * 255f).roundToInt().coerceIn(0, 255)
        out[j * n + i] = (alpha shl 24) or 0x1C2033
    }
    return android.graphics.Bitmap.createBitmap(out, n, n, android.graphics.Bitmap.Config.ARGB_8888)
}
