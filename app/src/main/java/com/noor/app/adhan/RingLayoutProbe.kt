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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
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
 * ring's own path; once per change (a layout kept is used again). Nothing is laid out when it could not be trusted (the
 * screen's size or density changed since its window was measured): then there is no picture, as before, and the screen opens
 * as it did. (26 December 2026) Before any ring has been on the screen, the window is the whole display as Android describes
 * it ([RingPicture.wholeWindow]) and what sounds is the settings' ([RingPicture.shapeOf]), so that the first Adhan of all opens
 * on its scene too; and so does the first alarm, with the words it will ring with ([AlertScheduler.alarmAhead]).
 */
internal object RingLayoutProbe {
    private const val TAG = "NoorRing"

    /** Why the last layout ahead was not made (for the log); empty when it was. */
    @Volatile var lastWhy = "not tried"

    /** (Debug builds only, RING_PICTURE --ez layoutFails true) The layout step fails, to prove the ring then goes on as before. */
    @Volatile var failForTest = false

    /** (Debug builds only, RING_PICTURE --ez layoutCrashes true) The hidden screen throws as it is composed: the app ends. */
    @Volatile var crashForTest = false

    /** (Debug builds only, RING_PICTURE --ez layoutHolds true) The layout never settles (until its time is up): a ring can start meanwhile. */
    @Volatile var holdForTest = false

    /**
     * (24 December 2026, the coordinator) A latch against a layout that ends the app: an exception while the hidden
     * screen is composed, measured or drawn is thrown in its frame on the main thread, outside [measure]'s own coroutine,
     * and would end the app shortly before an Adhan, and again at each try. So "trying <key> <version>" is written
     * (synchronously) before the screen is laid out and taken away however [measure] ends with the app alive; if it is
     * still there, the last try ended the app, and this version does not try again (a new version may).
     */
    private const val LATCH = "trying"

    /** Whether the last try of this [version] ended the app (the latch is there); another version's latch is taken away. */
    internal fun latchBlocks(context: Context, version: Int = com.noor.app.BuildConfig.VERSION_CODE): Boolean {
        val meta = RingPicture.frameMeta(context)
        val was = meta.getString(LATCH, null) ?: return false
        if (was.substringAfterLast(' ').toIntOrNull() == version) return true
        meta.edit().remove(LATCH).commit()
        return false
    }

    /** [block] with the latch on (written before it starts), taken away however it ends with the app alive. */
    internal suspend fun <T> latched(context: Context, key: String, version: Int = com.noor.app.BuildConfig.VERSION_CODE, block: suspend () -> T): T {
        val meta = RingPicture.frameMeta(context)
        meta.edit().putString(LATCH, "$key $version").commit()
        try { return block() } finally { meta.edit().remove(LATCH).commit() }
    }

    private fun none(why: String): Pair<String, RingPicture.Frame>? { lastWhy = why; Log.i(TAG, "Layout ahead not made: $why"); return null }

    /**
     * The layout of a ring of [kind] at [atMs] in [ctx]'s language and text size ([RingPicture.ringContext]), laid out now
     * and kept under its key ([RingPicture.record]); null (and [lastWhy]) when it could not be trusted. Main thread.
     * [byHand]: for a ring asked for by hand, seconds away, drawn from no broadcast ([RingPicture.drawAtOnce]).
     */
    suspend fun measure(app: NoorApplication, ctx: Context, kind: String, s: AppSettings, atMs: Long = System.currentTimeMillis(), byHand: Boolean = false): Pair<String, RingPicture.Frame>? =
        withContext(Dispatchers.Main) {
            if (failForTest) { lastWhy = "made to fail (debug)"; throw IllegalStateException("layout ahead made to fail (debug)") }
            // (24 December 2026) Never while a ring is on: the ring has the main thread and the screen to itself.
            if (AdhanService.nowPlaying.value != null) return@withContext none("a ring is on the screen")
            // (24 December 2026) Nor when its ring is under a minute away: a picture drawn from the picture's alarm holds that
            // alarm's broadcast open while it is made, and the app's next broadcasts, the Adhan's own among them, wait for
            // it (seen on 5558: a ring 5 s late behind a layout held open). The layout is not to add to that wait.
            // (A moment set by the debug hook RING_SKY is no ring's: not counted.)
            if (!byHand && RingDebug.skyAtMs == 0L && atMs - System.currentTimeMillis() < 60_000L) return@withContext none("its ring is under a minute away")
            if (latchBlocks(app)) return@withContext none("the last try ended the app (${RingPicture.frameMeta(app).getString(LATCH, "")})")
            val alarm = kind == "ALARM"
            val prayer = runCatching { Prayer.valueOf(kind) }.getOrNull()?.takeIf { it != Prayer.SHURUQ }
            if (prayer == null && !alarm) return@withContext none("only an Adhan or an alarm is laid out ahead ($kind)")
            val bars = RingPicture.bars(app) ?: RingPicture.wholeWindow(app) ?: return@withContext none("no ringing window measured yet")
            // (A wrong picture is worse than none: the screen must be the one the bars were measured on.)
            val real = android.util.DisplayMetrics().also { m ->
                @Suppress("DEPRECATION") app.getSystemService(DisplayManager::class.java)?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealMetrics(m)
            }
            val sameSize = minOf(real.widthPixels, real.heightPixels) == minOf(bars.w, bars.h) && maxOf(real.widthPixels, real.heightPixels) == maxOf(bars.w, bars.h)
            if (!sameSize || real.densityDpi != bars.dpi || ctx.resources.displayMetrics.densityDpi != bars.dpi)
                return@withContext none("the screen changed since its window was measured (${real.widthPixels}x${real.heightPixels} ${real.densityDpi} dpi; was ${bars.w}x${bars.h} ${bars.dpi})")
            val shape = (if (prayer == null) RingPicture.Shape(null, null, named = false, words = false) else RingPicture.shapeFor(app, kind) ?: RingPicture.shapeOf(app, prayer, s, atMs))
                ?: return@withContext none("no ring of a prayer measured yet")
            if (shape.words && AdhanPhrases.load(ctx, shape.asset) == null) return@withContext none("its Adhan's words cannot be read")
            val zone = RingPrefs.of(s).place?.second ?: ZoneId.systemDefault()
            val locale = ctx.resources.configuration.locales[0]
            val lang = com.noor.prayer.text.Langs.byTag(locale.language) ?: com.noor.prayer.text.Langs.EN
            val config = withContext(Dispatchers.IO) { com.noor.alerts.AlertScheduler.lockedConfig(app) }
            val place = runCatching { config?.place(lang) }.getOrNull().orEmpty()
            val says = if (prayer != null) null else withContext(Dispatchers.Default) { runCatching { config?.let { com.noor.alerts.AlertScheduler.alarmAhead(ctx, it, atMs) } }.getOrNull() }
                ?: return@withContext none("the alarm's words are not known")
            val rtl = android.text.TextUtils.getLayoutDirectionFromLocale(locale) == android.view.View.LAYOUT_DIRECTION_RTL
            val began = SystemClock.uptimeMillis()
            val key = RingPicture.key(kind, ctx)
            val frame = latched(app, key) {
                val laid = layOut(ctx, bars, rtl) { onLaid -> ProbeScreen(prayer, atMs, zone, place, s.numerals, s.timeFormat, shape, bars, onLaid, says) }
                    ?: return@latched null
                RingPicture.Frame(bars.w, bars.h, laid.horizon, laid.foot, laid.words, rtl, laid.box).also { RingPicture.record(app, key, it, bars, shape) }
            } ?: return@withContext none(if (AdhanService.nowPlaying.value != null) "a ring began meanwhile" else "not laid out in time")
            lastWhy = ""
            Log.i(TAG, "Laid out ahead: $key ${frame.encode()} in ${SystemClock.uptimeMillis() - began} ms")
            key to frame
        }

    /** Where the screen laid its scene out: the land's edge and the words' foot (parts of the height), the Adhan's words' middle (px). */
    class Laid(val horizon: Float, val foot: Float, val words: Float, val box: RingWordsBox?)

    /** What the screen tells its scene as it lays itself out ([RingScreen]'s `scenery`), read once it has settled. */
    class Holder {
        @Volatile var horizon = 0f
        @Volatile var foot = 0f
        @Volatile var words: FloatState? = null
        @Volatile var box: androidx.compose.runtime.State<RingWordsBox?>? = null
        fun read() = Laid(horizon, foot, words?.floatValue ?: 0f, box?.value)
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
            // (Settled: measured, and the same two reads running, a quarter of a second apart. (24 December 2026) Left at
            // once when a ring begins meanwhile: nothing then, the ring has the main thread.)
            return coroutineScope {
                val settled = async {
                    var last: Laid? = null
                    repeat(40) {
                        delay(250)
                        val now = holder.read()
                        val p = last
                        if (!holdForTest && now.foot > 0f && p != null && p.horizon == now.horizon && p.foot == now.foot && p.words == now.words) return@async now
                        last = now
                    }
                    null
                }
                val ring = async { AdhanService.nowPlaying.first { it != null } }
                select<Laid?> { settled.onAwait { it }; ring.onAwait { null } }.also { settled.cancel(); ring.cancel() }
            }
        } finally {
            runCatching { shown?.dismiss() }
            owner.destroy()
            vd.release()
            reader.close()
        }
    }
}

/**
 * The ringing screen as it stands for the Adhan of [prayer], or for the alarm that will say [says], at [atMs] ([RingScreen], as
 * AdhanAlertActivity composes it: the same words, sound's name, Adhan's words and buttons), with the system bars [bars] in
 * place of the window's; its layout told to [holder]. In the language and text size of the composition's own context.
 */
@Composable
internal fun ProbeScreen(prayer: Prayer?, atMs: Long, zone: ZoneId, place: String, numerals: Numerals, timeFormat: TimeFormat,
                         shape: RingPicture.Shape, bars: RingPicture.Bars, holder: RingLayoutProbe.Holder, says: AdhanService.Playing? = null) {
    if (RingLayoutProbe.crashForTest) throw IllegalStateException("the hidden ringing screen throws as it is composed (debug)")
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
        val p = says ?: AdhanService.Playing(prayer?.en.orEmpty(), listOf(clock.first, place).filter { it.isNotBlank() }.joinToString(" · "), atMs, prayer = prayer,
            asset = shape.asset, file = shape.file)
        ringUi(p, arabic, zone, RingSky.Unknown, sound?.name?.takeIf { shape.named }, adhan = sound?.adhan == true && shape.named, words = uiw)
    }
    NoorTheme(ThemeMode.DARK) {
        CompositionLocalProvider(LocalAmbientMotion provides motion) {
            RingScreen(ui, RingPhase.RINGING, clock = { clock }, onStop = {}, onSnooze = {}, onHide = {}, onDone = {}, numerals = numerals,
                insets = WindowInsets(bars.left, bars.top, bars.right, bars.bottom),
                scenery = { horizon, foot, _ -> holder.horizon = horizon; holder.foot = foot; holder.words = LocalRingWords.current; holder.box = LocalRingWordsBox.current },
                live = phrases?.let { w -> { LiveAdhanWords(w, { -1L }, lang) } })
        }
    }
}
