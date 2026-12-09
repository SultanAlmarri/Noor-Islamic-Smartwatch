package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import com.noor.app.data.AppSettings
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 0.34: the surfaces drawn outside the app's screens, in each language added in 0.34 (as [LanguageScreensTest] chooses
 * them, `-Pnoor.langs=`): every widget at two sizes, and the countdown notification collapsed and expanded, to
 * `build/screenshots-lang/<tag>/`. Checked as their own tests check English and Arabic: a widget's texts stay inside it
 * and do not touch, none under the readability floor; the notification fits Android's 48 dp collapsed and cuts no word
 * of the prayer, the place or the date expanded. Software renders, not a phone's launcher or shade.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LanguageSurfacesTest {
    private val out = File("build/screenshots-lang")
    private val problems = ArrayList<String>()

    private fun languages(): List<Lang> {
        val asked = System.getProperty("noor.langs")?.trim().orEmpty()
        return when {
            asked.isEmpty() -> listOf(Langs.DE, Langs.RU, Langs.UR, Langs.BN)
            asked == "all" -> Langs.shipped.filter { it != Langs.EN && it != Langs.AR }
            else -> asked.split(',').mapNotNull { Langs.byTag(it) }
        }
    }

    private val sizes = mapOf(
        WidgetKind.NEXT to listOf(176 to 176, 360 to 84), WidgetKind.TODAY to listOf(360 to 176, 360 to 372),
        WidgetKind.STRIP to listOf(360 to 84), WidgetKind.RING to listOf(176 to 176), WidgetKind.SKY to listOf(360 to 176),
        WidgetKind.DATE to listOf(176 to 176, 360 to 84), WidgetKind.QIBLA to listOf(176 to 176, 360 to 84),
        WidgetKind.WEATHER to listOf(176 to 176, 360 to 84), // (0.36 glance)
    )

    @Test fun widgetsAndNotificationInEveryLanguage() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val dubai = ZoneId.of("Asia/Dubai")
        fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 11, 4, h, m, 0, 0, dubai).toInstant()
        val d = app.resources.displayMetrics.density
        for (l in languages()) {
            val dir = File(out, l.tag).apply { mkdirs() }
            repo.setLanguage(Language.entries.first { it.lang == l })
            // ---- Widgets, at night (counting to Fajr) and by day (Friday's Jumu'ah is the widgets' own test).
            for ((kind, list) in sizes) for ((w, h) in list) for ((mn, moment) in listOf("day" to at(14, 10), "night" to at(21, 0))) {
                val name = "w_${kind.name.lowercase()}_${w}x${h}_$mn"
                var built: Built? = null
                val views = Widgets.previewBuilt(app, kind, kind.defaults.copy(background = WidgetBackground.SKY), w, h, moment) { built = it }!!
                val pw = (w * d).toInt(); val ph = (h * d).toInt()
                val frame = WidgetChecks.lay(app, views, pw, ph)
                built?.let { problems += model("${l.tag}/$name", it, w, h) }
                val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                Canvas(bmp).apply { drawColor(WidgetChecks.WALLPAPER); frame.draw(this) }
                File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // ---- The countdown notification, in the language (as StatusNotification.refresh makes it).
            val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb", statusNotification = true,
                language = Language.entries.first { it.lang == l })
            val config = WearSync.configFor(base, 0L, app.container.timetables)!!.copy(placeEn = "Al Barsha South, Dubai")
            val ctx = CoreWords.localized(app, l)
            val words = CoreWords.of(app, l)
            val asr = at(15, 29)
            val c = StatusNotification.content(config, base, asr, false, words)
            val n = StatusNotification.build(ctx, app, c, asr, null)
            val parent = android.widget.FrameLayout(ctx)
            for ((kind, view, maxDp) in listOf(Triple("collapsed", n.contentView, 48), Triple("expanded", n.bigContentView, 252))) {
                val v = view.apply(ctx, parent)
                v.layoutDirection = if (l.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                val w = (270 * d).toInt()
                repeat(2) {
                    v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                    v.layout(0, 0, w, v.measuredHeight)
                }
                if (v.measuredHeight > maxDp * d + 0.5f) problems += "${l.tag} notification $kind: ${v.measuredHeight / d} dp"
                for (id in listOf(R.id.status_line, R.id.status_place, R.id.status_hijri, R.id.status_prayer)) {
                    val tv = v.findViewById<android.widget.TextView>(id) ?: continue
                    if (tv.visibility != View.VISIBLE) continue
                    val layout = tv.layout ?: continue
                    val cut = (0 until layout.lineCount).sumOf { layout.getEllipsisCount(it) }
                    if (cut > 0) problems += "${l.tag} notification $kind: cut \"${tv.text}\""
                }
                val bmp = Bitmap.createBitmap(w, v.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                Canvas(bmp).apply { drawColor(0xFFF2F2F2.toInt()); v.draw(this) }
                File(dir, "n_notification_$kind.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        repo.setLanguage(Language.ENGLISH)
        assertTrue("Problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** The gallery's model checks: inside the widget, inside its picture, no overlap, the readability floor. */
    private fun model(name: String, b: Built, w: Int, h: Int): List<String> {
        val out = ArrayList<String>()
        val drawn = b.design.drawn
        for (t in drawn) {
            val i = t.ink
            if (i.left < -0.5f || i.top < -0.5f || i.right > w + 0.5f || i.bottom > h + 0.5f) out += "$name: ${t.role} \"${t.text}\" outside the widget ($i)"
            if (t.block >= 0) {
                val r = b.design.blocks[t.block].rect
                if (i.left < r.left - 0.5f || i.top < r.top - 0.5f || i.right > r.right + 0.5f || i.bottom > r.bottom + 0.5f) out += "$name: ${t.role} \"${t.text}\" cut by its picture"
            }
            val floor = if (t.role == "countdown" || t.role.endsWith("time_marked")) 12f else 11f
            if (t.size < floor - 0.05f) out += "$name: ${t.role} under the floor (%.1f < %.0f dp): \"${t.text}\"".format(t.size, floor)
        }
        for (i in drawn.indices) for (j in i + 1 until drawn.size) {
            val a = RectF(drawn[i].ink).apply { inset(0.5f, 0.5f) }
            if (RectF.intersects(a, drawn[j].ink)) out += "$name: ${drawn[i].role} \"${drawn[i].text}\" overlaps ${drawn[j].role} \"${drawn[j].text}\""
        }
        return out
    }
}
