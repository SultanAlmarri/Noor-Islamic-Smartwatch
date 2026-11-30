package com.noor.app.ui.watch

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.studio.StudioActions
import com.noor.app.ui.watch.studio.StudioHome
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.StudioTab
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceTemplates
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Minhad Studio's page on a bench, for its tests and its pictures: any state, language, theme, text size and screen size
 * (a [frame] smaller than the test's window stands at its top left and is what [save] writes), with the view model's
 * behaviour but none of its storage or its watch. Software renders, not photos of a phone.
 */
internal class StudioBench(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    var arabic by mutableStateOf(false)
    var theme by mutableStateOf(ThemeMode.DARK)
    var fontScale by mutableFloatStateOf(1f)
    var motion by mutableStateOf(false)
    var s by mutableStateOf(StudioState(FaceTemplates.HORIZON))
    var status by mutableStateOf(StudioStatus.NONE)
    var link by mutableStateOf(WatchLink(true, "Galaxy Watch5 Pro"))
    var frame by mutableStateOf<DpSize?>(null)
    private var fresh by mutableIntStateOf(0)
    private var startCustomising = false
    private var startTab = StudioTab.LAYOUT
    var sends = 0

    val actions = StudioActions(
        edit = { f -> val n = f(s.design); if (n != s.design) s = s.copy(design = n, undo = s.undo + s.design, redo = emptyList(), hint = false) },
        undo = { s.undo.lastOrNull()?.let { p -> s = s.copy(design = p, undo = s.undo.dropLast(1), redo = s.redo + s.design) } },
        redo = { s.redo.lastOrNull()?.let { p -> s = s.copy(design = p, redo = s.redo.dropLast(1), undo = s.undo + s.design) } },
        select = { slot -> s = s.copy(selected = if (s.selected == slot) null else slot) },
        ambient = { on -> s = s.copy(ambient = on) },
        use = { d -> if (d != s.design) s = s.copy(design = d, undo = s.undo + s.design, redo = emptyList(), selected = null) },
        save = { name -> val d = s.design.copy(id = if (s.design.id.startsWith("my_")) s.design.id else "my_${s.saved.size + 1}", name = name); s = s.copy(design = d, saved = listOf(d) + s.saved.filter { it.id != d.id }) },
        delete = { id -> s = s.copy(saved = s.saved.filter { it.id != id }) },
        send = { sends++; s = s.copy(sentDesign = s.design, sentAt = 1L) },
        rename = { id, name -> s = s.copy(saved = s.saved.map { if (it.id == id) it.copy(name = name) else it }, design = if (s.design.id == id) s.design.copy(name = name) else s.design) },
        restore = { d -> s = s.copy(saved = listOf(d) + s.saved) },
    )

    /** Opens the page afresh (as when it is entered), choosing or customising on [tab]. */
    fun open(state: StudioState, customising: Boolean = false, tab: StudioTab = StudioTab.LAYOUT) {
        s = state; startCustomising = customising; startTab = tab; fresh++
        settle()
    }

    fun start() {
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val conf = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale); fontScale = this@StudioBench.fontScale }
            val ctx = base.createConfigurationContext(conf)
            CompositionLocalProvider(
                LocalContext provides ctx, LocalConfiguration provides conf, LocalAmbientMotion provides motion,
                LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalLayoutDirection provides LayoutDirection.Ltr,
            ) {
                NoorTheme(theme) {
                    val size = frame
                    Box(if (size != null) Modifier.size(size).clipToBounds() else Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                            NoorBackground {
                                key(fresh) {
                                    StudioHome(PaddingValues(top = 24.dp), s, DUBAI, status, link, actions, {}, clock = MOMENT, startCustomising = startCustomising, startTab = startTab)
                                }
                            }
                        }
                    }
                }
            }
        }
        settle()
    }

    fun settle() {
        rule.waitForIdle()
        if (rule.mainClock.autoAdvance) { rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    }

    /** The page as a picture (the frame alone when there is one). */
    fun picture(): Bitmap {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val all = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(all))
        val f = frame ?: return all
        val d = rule.density.density
        return Bitmap.createBitmap(all, 0, 0, (f.width.value * d).toInt().coerceAtMost(all.width), (f.height.value * d).toInt().coerceAtMost(all.height))
    }

    fun save(name: String, dir: String = DIR): Bitmap = picture().also { write(it, name, dir) }

    companion object {
        const val DIR = "build/design/studio033"
        val MOMENT: ZonedDateTime = ZonedDateTime.of(2026, 11, 29, 19, 3, 20, 0, ZoneId.of("Asia/Dubai"))
        val DUBAI = WatchConfig(
            point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
            profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
            offsets = emptyMap(), hijriAdjust = 0, language = "", arabicDigits = false, use24h = false, updatedAtEpochMs = 1L,
        )

        fun write(b: Bitmap, name: String, dir: String = DIR) {
            File(File(dir).apply { mkdirs() }, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        /** Pictures side by side, each under its name, scaled to one height: a sheet to judge them together. */
        fun sheet(name: String, pictures: List<Pair<String, Bitmap>>, height: Int = 1100, perRow: Int = 6, dir: String = DIR) {
            if (pictures.isEmpty()) return
            val gap = 24; val label = 44
            val scaled = pictures.map { (n, b) -> n to Bitmap.createScaledBitmap(b, (b.width.toFloat() * height / b.height).toInt().coerceAtLeast(1), height, true) }
            val rows = scaled.chunked(perRow)
            val w = rows.maxOf { r -> r.sumOf { it.second.width + gap } + gap }
            val out = Bitmap.createBitmap(w, rows.size * (height + label + gap) + gap, Bitmap.Config.ARGB_8888)
            val c = Canvas(out); c.drawColor(Color.rgb(24, 26, 32))
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 230, 235); textSize = 26f }
            rows.forEachIndexed { r, row ->
                var x = gap
                val y = gap + r * (height + label + gap)
                for ((n, b) in row) { c.drawText(n, x.toFloat(), y + 30f, ink); c.drawBitmap(b, x.toFloat(), (y + label).toFloat(), null); x += b.width + gap }
            }
            write(out, name, dir)
        }
    }
}
