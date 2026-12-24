package com.noor.app.adhan

import android.app.Presentation
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.noor.alerts.AdhanService
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/**
 * (23 December 2026, the coordinator: the first Adhan after switching to a language the ringing screen has never shown
 * opened without its scenery) The scene's picture drawn ahead ([RingPicture]) needs where the screen lays its scene out
 * (the land's edge, the foot of the prayer's name, the middle of the Adhan's words), and that was known only once a ring
 * of that language and text size had been on the screen. Now, when it is not known, the ringing screen itself
 * ([RingScreen], the same code, nothing borrowed from another language) is laid out out of sight, in the ring's
 * language and text size, on a display of the window's own size and density that only Minhad draws on, with the system
 * bars the last real window had ([RingPicture.Bars]) and the same ring ([RingPicture.Shape]: its sound, its name shown
 * or not, its words); and its true positions are kept, as the screen keeps its own.
 *
 * Only ahead of a ring, from [RingPicture.render] (a few minutes before it, or again after a change), never on the
 * ring's own path; once per change (a layout kept is used again). Nothing is laid out when it could not be trusted (no
 * real window measured yet, the screen's size or density changed since, an alarm rather than an Adhan): then there is
 * no picture, as before, and the screen opens as it did.
 */
internal object RingLayoutProbe {
    private const val TAG = "NoorRing"

    /** Why the last layout ahead was not made (for the log); empty when it was. */
    @Volatile var lastWhy = "not tried"

    /** (Debug builds only, RING_PICTURE --ez layoutFails true) The layout step fails, to prove the ring then goes on as before. */
    @Volatile var failForTest = false

    private fun none(why: String): Pair<String, RingPicture.Frame>? { lastWhy = why; Log.i(TAG, "Layout ahead not made: $why"); return null }

    /**
     * The layout of a ring of [kind] at [atMs] in [ctx]'s language and text size ([RingPicture.ringContext]), laid out now
     * and kept under its key ([RingPicture.record]); null (and [lastWhy]) when it could not be trusted. Main thread.
     */
    suspend fun measure(app: NoorApplication, ctx: Context, kind: String, s: AppSettings, atMs: Long = System.currentTimeMillis()): Pair<String, RingPicture.Frame>? =
        withContext(Dispatchers.Main) {
            if (failForTest) { lastWhy = "made to fail (debug)"; throw IllegalStateException("layout ahead made to fail (debug)") }
            val prayer = runCatching { Prayer.valueOf(kind) }.getOrNull()?.takeIf { it != Prayer.SHURUQ }
                ?: return@withContext none("only a prayer's Adhan is laid out ahead ($kind)")
            val bars = RingPicture.bars(app) ?: return@withContext none("no ringing window measured yet")
            // (A wrong picture is worse than none: the screen must be the one the bars were measured on.)
            val real = android.util.DisplayMetrics().also { m ->
                @Suppress("DEPRECATION") app.getSystemService(DisplayManager::class.java)?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealMetrics(m)
            }
            val sameSize = minOf(real.widthPixels, real.heightPixels) == minOf(bars.w, bars.h) && maxOf(real.widthPixels, real.heightPixels) == maxOf(bars.w, bars.h)
            if (!sameSize || real.densityDpi != bars.dpi || ctx.resources.displayMetrics.densityDpi != bars.dpi)
                return@withContext none("the screen changed since its window was measured (${real.widthPixels}x${real.heightPixels} ${real.densityDpi} dpi; was ${bars.w}x${bars.h} ${bars.dpi})")
            val shape = RingPicture.shapeFor(app, kind) ?: return@withContext none("no ring of a prayer measured yet")
            if (shape.words && AdhanPhrases.load(ctx, shape.asset) == null) return@withContext none("its Adhan's words cannot be read")
            val zone = RingPrefs.of(s).place?.second ?: ZoneId.systemDefault()
            val locale = ctx.resources.configuration.locales[0]
            val lang = com.noor.prayer.text.Langs.byTag(locale.language) ?: com.noor.prayer.text.Langs.EN
            val place = withContext(Dispatchers.IO) { runCatching { com.noor.alerts.AlertScheduler.lockedConfig(app)?.place(lang) }.getOrNull() }.orEmpty()
            val rtl = android.text.TextUtils.getLayoutDirectionFromLocale(locale) == android.view.View.LAYOUT_DIRECTION_RTL
            val began = SystemClock.uptimeMillis()
            val laid = layOut(ctx, bars, rtl) { onLaid -> ProbeScreen(prayer, atMs, zone, place, s.numerals, s.timeFormat, shape, bars, onLaid) }
                ?: return@withContext none("not laid out in time")
            val key = RingPicture.key(kind, ctx)
            val frame = RingPicture.Frame(bars.w, bars.h, laid.horizon, laid.foot, laid.words, rtl)
            RingPicture.record(app, key, frame, bars, shape)
            lastWhy = ""
            Log.i(TAG, "Laid out ahead: $key ${frame.encode()} in ${SystemClock.uptimeMillis() - began} ms")
            key to frame
        }

    /** Where the screen laid its scene out: the land's edge and the words' foot (parts of the height), the Adhan's words' middle (px). */
    class Laid(val horizon: Float, val foot: Float, val words: Float)

    /** What the screen tells its scene as it lays itself out ([RingScreen]'s `scenery`), read once it has settled. */
    class Holder {
        @Volatile var horizon = 0f
        @Volatile var foot = 0f
        @Volatile var words: FloatState? = null
        fun read() = Laid(horizon, foot, words?.floatValue ?: 0f)
    }

    /** [content] composed on a display of the window's size and density only Minhad draws on, until its layout settles. */
    private suspend fun layOut(context: Context, bars: RingPicture.Bars, rtl: Boolean, content: @Composable (Holder) -> Unit): Laid? {
        val dm = context.getSystemService(DisplayManager::class.java) ?: return null
        val reader = ImageReader.newInstance(bars.w, bars.h, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage()?.close() } }, android.os.Handler(android.os.Looper.getMainLooper()))
        val vd = dm.createVirtualDisplay("NoorRingLayout", bars.w, bars.h, bars.dpi, reader.surface, 0)
        val owner = RingPicture.Owner()
        var shown: Presentation? = null
        try {
            val holder = Holder()
            val pres = Presentation(context, vd.display, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
            shown = pres
            // (The window's own context knows its display, not the ring's language: the screen is composed in a context
            // of both, as the ringing window is, so its words are the ring's own, with their own heights. Without it the
            // Arabic screen was laid out with the English words: 44 px off.)
            val local = pres.context.createConfigurationContext(android.content.res.Configuration(pres.context.resources.configuration).apply {
                setLocales(context.resources.configuration.locales); setLayoutDirection(context.resources.configuration.locales[0])
                fontScale = context.resources.configuration.fontScale
            })
            val view = ComposeView(local).apply {
                setViewTreeLifecycleOwner(owner); setViewTreeSavedStateRegistryOwner(owner); setViewTreeViewModelStoreOwner(owner)
                setContent {
                    CompositionLocalProvider(LocalLayoutDirection provides (if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr)) { content(holder) }
                }
            }
            pres.setContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            pres.window?.decorView?.let { it.setViewTreeLifecycleOwner(owner); it.setViewTreeSavedStateRegistryOwner(owner); it.setViewTreeViewModelStoreOwner(owner) }
            pres.show()
            // (Settled: measured, and the same two reads running, a quarter of a second apart.)
            var last: Laid? = null
            repeat(40) {
                delay(250)
                val now = holder.read()
                val p = last
                if (now.foot > 0f && p != null && p.horizon == now.horizon && p.foot == now.foot && p.words == now.words) return now
                last = now
            }
            return null
        } finally {
            runCatching { shown?.dismiss() }
            owner.destroy()
            vd.release()
            reader.close()
        }
    }
}

/**
 * The ringing screen as it stands for the Adhan of [prayer] at [atMs] ([RingScreen], as AdhanAlertActivity composes it:
 * the same words, sound's name, Adhan's words and buttons), with the system bars [bars] in place of the window's; its
 * layout told to [holder]. In the language and text size of the composition's own context.
 */
@Composable
internal fun ProbeScreen(prayer: Prayer, atMs: Long, zone: ZoneId, place: String, numerals: Numerals, timeFormat: TimeFormat,
                         shape: RingPicture.Shape, bars: RingPicture.Bars, holder: RingLayoutProbe.Holder) {
    val context = LocalContext.current
    val arabic = isArabicUi()
    val uiw = com.noor.app.ui.components.uiWords()
    val lang = LocalConfiguration.current.locales[0].language
    val motion = com.noor.app.ui.components.systemAllowsAmbientMotion()
    val sound = remember(shape, arabic) { ringSound(context, shape.asset, shape.file, arabic) }
    val phrases = remember(shape) { if (shape.words) AdhanPhrases.load(context, shape.asset) else null }
    val formatter = remember(arabic, uiw) { Formatter(arabic, numerals, timeFormat, uiw) }
    val clock = remember(formatter) { Instant.ofEpochMilli(atMs).atZone(zone).let { formatter.time(it.hour * 60 + it.minute) } }
    val ui = remember(arabic, uiw, sound) {
        // (The alert's own lines: its title, and its body "time · place", whose place is the line under the clock.)
        val p = AdhanService.Playing(prayer.en, listOf(clock.first, place).filter { it.isNotBlank() }.joinToString(" · "), atMs, prayer = prayer,
            asset = shape.asset, file = shape.file)
        ringUi(p, arabic, zone, RingSky.Unknown, sound?.name?.takeIf { shape.named }, adhan = sound?.adhan == true && shape.named, words = uiw)
    }
    NoorTheme(ThemeMode.DARK) {
        CompositionLocalProvider(LocalAmbientMotion provides motion) {
            RingScreen(ui, RingPhase.RINGING, clock = { clock }, onStop = {}, onSnooze = {}, onHide = {}, onDone = {}, numerals = numerals,
                insets = WindowInsets(bars.left, bars.top, bars.right, bars.bottom),
                scenery = { horizon, foot, _ -> holder.horizon = horizon; holder.foot = foot; holder.words = LocalRingWords.current },
                live = phrases?.let { w -> { LiveAdhanWords(w, { -1L }, lang) } })
        }
    }
}
