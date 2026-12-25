package com.noor.app.ui.weather

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.today.LocalSkyDiscs
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyDiscs
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.SunDisc
import com.noor.app.ui.today.Terrain
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (Night hunt, 25 December 2026) With the weather open the rising Sun was a grey disc in English and the setting Sun one in Arabic and
 * Urdu: the soft shade behind the hero's words lay over it. A disc and its near glow keep the light the sky gives them; the
 * words near it stay as readable as they were; nothing jumps as it comes or goes. (The places are those seen on a phone.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h400dp-420dpi")
class HeroLeavesTheDiscsAloneTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val discs = SkyDiscs()
    private var lang by mutableStateOf("en")
    private var words by mutableStateOf(true)
    /** Where the disc is painted, and where the hero is told of one. */
    private var painted by mutableStateOf<Offset?>(null)
    private var cloud by mutableStateOf(false)
    private var radius by mutableStateOf(16f)
    private var glow by mutableStateOf(70f)

    /** The disc's size and its near glow's as the real sky or the simple one has them, low over the land ([SkyDiscs.sun]). */
    private fun sizeOf(simple: Boolean) {
        val w = 1080f; val h = 1055f; val d = 2.625f; val here = GeoPoint(25.2048, 55.2708)
        val path = SunPath.of(LocalDate.of(2026, 12, 25), here, ZoneId.of("Asia/Dubai"))
        val scene = SkyScene(path, emptyList(), path.start.plusSeconds(12 * 3600), Prayer.MAGHRIB, 10, false, Terrain.DUNES, 1L, 7L, latitude = here.latitude, longitude = here.longitude)
        val view = SkyView(scene, w, h, d, SceneLayout(cloudTop = 0.707f, arcTop = 0.727f, horizon = 0.796f, ground = 0.985f), false, SunDisc.radius(!simple, simple, true, w, d))
        val disc = SkyDiscs.sun(SkyLook.at(scene, view, 16.95 / 24), real = !simple, simple = simple, gpu = true, w = w, density = d, golden = 0.7f)
        radius = disc.radius; glow = disc.glow
        println("${if (simple) "simple" else "real"} sky: radius $radius, near glow $glow")
    }
    private fun tell(at: Offset?, moon: Boolean = false) {
        val d = at?.let { SkyDiscs.Disc(it.x, it.y, radius, 1f, glow) }
        discs.sun = if (moon) null else d; discs.moon = if (moon) d else null
    }
    private fun picture(): Bitmap {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }
    private fun apart(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
    private fun light(c: Int) = (c shr 16 and 255) * 0.2126 + (c shr 8 and 255) * 0.7152 + (c and 255) * 0.0722
    private fun lines(): List<Rect> = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot }

    @Test fun theSunAndTheMoonKeepTheirLight() {
        val x = WxFixture(); val now = x.today(6, 30); val r = x.reading(now)
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl, LocalSkyDiscs provides discs) {
                Box(Modifier.fillMaxSize().onPlaced { discs.header = it }.drawBehind {
                    if (cloud) drawRect(Color(0xFFE6ECF2)) else drawRect(Brush.verticalGradient(listOf(Color(0xFF4A6FA8), Color(0xFFE8C07A))))
                    painted?.let { p ->
                        drawCircle(Brush.radialGradient(0f to Color(0xCCFFE9B0), 1f to Color(0x00FFE9B0), center = p, radius = glow * 1.6f), glow * 1.6f, p)
                        drawCircle(Color(0xFFFFF6E0), radius, p)
                    }
                }) {
                    if (words) key(lang) {
                        Box(Modifier.padding(top = 86.dp, start = 22.dp, end = 22.dp)) {
                            WeatherHero(r, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, away = false, onNow = {})
                        }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        // The disc and its near glow, with the words and without them.
        for (simple in listOf(false, true)) { sizeOf(simple); val sky = if (simple) "simple sky" else "real sky"
        for (l in listOf("en", "ar", "ur")) for ((name, at) in listOf("sunrise" to Offset(336f, 666f), "sunset" to Offset(748f, 670f), "mid-morning" to Offset(430f, 560f))) for (moon in listOf(false, true)) {
            lang = l; painted = at; tell(at, moon)
            words = true; val with = picture(); val boxes = lines().map { it.inflate(20f) }
            words = false; val without = picture()
            var disc = 0; var near = 0
            for (py in (at.y - glow).toInt()..(at.y + glow).toInt()) for (px in (at.x - glow).toInt()..(at.x + glow).toInt()) {
                val far = hypot(px - at.x, py - at.y); if (far > glow || boxes.any { it.contains(Offset(px.toFloat(), py.toFloat())) }) continue
                val d = apart(with.getPixel(px, py), without.getPixel(px, py))
                if (far <= radius) disc = maxOf(disc, d) else near = maxOf(near, d)
            }
            println("$sky, $l $name ${if (moon) "Moon" else "Sun"}: disc $disc, near glow $near")
            if (disc > 2 || near > 2) wrong += "$sky, $l, $name, ${if (moon) "Moon" else "Sun"}: the disc changes by $disc of 255, its near glow by $near"
        } }
        assertEquals("the sky's own light", emptyList<String>(), wrong)
        // The words over bright cloud: beside a disc they stand out no less than they do without one.
        words = true; painted = null; cloud = true
        for (l in listOf("en", "ar")) {
            lang = l; tell(null); val today = picture(); val line = lines().sortedBy { it.top }
            for (b in line.drop(1)) {
                val at = Offset(if (l == "en") b.right else b.left, b.center.y); tell(at); val beside = picture()
                var a = 0.0; var c = 0.0; var n = 0
                for (py in b.top.toInt()..b.bottom.toInt()) for (px in maxOf(b.left, at.x - 60).toInt()..minOf(b.right, at.x + 60).toInt()) {
                    if (light(today.getPixel(px, py)) > 250) continue
                    if ((-3..3).none { k -> light(today.getPixel((px + k).coerceIn(0, today.width - 1), py)) > 252 }) continue
                    a += light(today.getPixel(px, py)); c += light(beside.getPixel(px, py)); n++
                }
                println("$l, line at ${b.top}: beside its letters ${a / n} today, ${c / n} with a disc there ($n)")
                assertTrue("$l: the ground at the letters is ${c / n}, today ${a / n}", n > 50 && c / n <= a / n + 1)
            }
        }
        // It comes and goes without a jump.
        lang = "en"; tell(null); var before = picture(); val none = before; var most = 0
        for (step in 0..70) {
            tell(Offset(800f - step * 8f, 560f)); val p = picture(); var d = 0
            for (py in 200 until 760 step 2) for (px in 0 until 700 step 2) d = maxOf(d, apart(p.getPixel(px, py), before.getPixel(px, py)))
            most = maxOf(most, d); before = p
        }
        println("the largest change of a pixel in a step of 3 dp: $most")
        assertTrue("a pixel jumps by $most of 255 in a step of 3 dp", most <= 24)
        tell(Offset(1500f, -500f)); assertTrue("a disc far away changes nothing", none.sameAs(picture()))
    }
}
