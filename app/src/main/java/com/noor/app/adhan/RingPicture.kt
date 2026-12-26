package com.noor.app.adhan

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Presentation
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.noor.alerts.RingAhead
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File

/**
 * (16 December 2026, the owner on the recordings: "at the very first of the Adhan the scenery is not even visible, it just
 * appears out of thin air") The ringing screen's scene, drawn a few minutes before each ring ([LEAD_MS]) for the very
 * moment it rings, out of sight, by the same code that draws it on the screen ([RingScenery], on a display of the phone's
 * own size that only Minhad draws on), and kept as a picture in the app's files. When the screen opens, the picture is its
 * first frame, at once: the whole scene of that moment, its clouds, land and light. The live scene takes over over it once
 * its own first whole picture is drawn, in about a second: the same moment, the same weather, the same cloud sets, so
 * that what changes is only how far the clouds have glided since.
 *
 * The scene stands where the screen's words and buttons put it (the land's edge, the Sun's arch under the prayer's name,
 * clear of the Adhan's words). Those are measured on the screen itself, and kept, for each kind of ring, language and
 * text size ([record]); the picture is drawn with them, and the screen then lays its live scene out the same way. One
 * not yet seen is laid out ahead ([RingLayoutProbe]); where that cannot be, there is no picture, and the screen opens on the
 * sky of the moment (AdhanAlertActivity).
 */
internal object RingPicture {
    /** How long before a ring its picture is drawn. */
    const val LEAD_MS = 3 * 60_000L
    /** A picture serves a ring whose moment is this near its own. */
    const val NEAR_MS = 4 * 60_000L
    private const val TAG = "NoorRing"
    private const val DIR = "ring_picture"
    private const val ACTION = "com.noor.app.RING_PICTURE"
    private const val REQUEST = 7390

    /** Where the screen laid its scene out: its size (px), the land's edge and the words' foot (parts of the height), the Adhan's words' middle (px; 0: none), and right to left. */
    data class Frame(val w: Int, val h: Int, val horizon: Float, val wordsFoot: Float, val wordsAt: Float, val rtl: Boolean,
                     /** (26 December 2026) The words the Moon stands clear of ([RingSkyPlan.clearOfName]); null: kept by an older version. */
                     val box: RingWordsBox? = null) {
        fun encode() = "$w,$h,$horizon,$wordsFoot,$wordsAt,$rtl" + (box?.let { ",${it.top},${it.foot},${it.half}" } ?: "")
        companion object {
            fun decode(s: String?): Frame? = runCatching {
                val f = s!!.split(',')
                Frame(f[0].toInt(), f[1].toInt(), f[2].toFloat(), f[3].toFloat(), f[4].toFloat(), f[5].toBooleanStrict(),
                    if (f.size >= 9) RingWordsBox(f[6].toFloat(), f[7].toFloat(), f[8].toFloat()) else null)
            }.getOrNull()
        }
    }

    /** A picture: the moment it shows, the ring's kind key ([key]), the screen's layout, and what the scene was made from ([look]). */
    data class Meta(val atMs: Long, val key: String, val frame: Frame, val look: String, val madeAtMs: Long)

    class Shown(val bitmap: ImageBitmap, val meta: Meta)

    /** The kind of ring a layout is kept for: an alarm, or a prayer's alert by its prayer. */
    fun kind(prayer: com.noor.prayer.Prayer?, alarm: Boolean): String = if (alarm || prayer == null) "ALARM" else prayer.name

    /**
     * The key a layout is kept under: the kind of ring, the language and the text size, as [context] has them (the ringing
     * window itself, or [ringContext] for its picture drawn ahead). (21 December 2026: no longer AppCompat's list of the
     * app's languages first. That is the app's language only while one of its windows is open, empty otherwise (Android
     * 13 and later) or not yet read (12 and earlier), so a picture drawn ahead was keyed and laid out in the phone's language.)
     */
    fun key(kind: String, context: Context): String {
        val c = context.resources.configuration
        return "$kind|${c.locales[0].language}|${c.fontScale}"
    }

    /**
     * (21 December 2026) The language a ring's window opens in, worked out where none of Minhad's windows is open (the
     * picture is drawn a few minutes ahead, from an alarm): Minhad's own language as Android keeps it ([perApp]: Android
     * 13 and later, also when chosen in Android's settings), else the one chosen in Minhad ([setting]: Settings sets
     * both; on Android 12 and earlier AppCompat's copy is read only when a window opens), else the phone's ([phone]).
     */
    internal fun language(perApp: java.util.Locale?, setting: com.noor.app.data.Language, phone: java.util.Locale): java.util.Locale =
        perApp ?: setting.tag.takeIf { it.isNotEmpty() }?.let { java.util.Locale.forLanguageTag(it) } ?: phone

    /** (21 December 2026) [app] in the language and the direction of a ring's window ([language]): what its picture is drawn in. */
    internal fun ringContext(app: Context, setting: com.noor.app.data.Language): Context {
        val perApp = runCatching {
            if (Build.VERSION.SDK_INT >= 33) app.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)
            else androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()[0]
        }.getOrNull()
        val locale = language(perApp, setting, android.content.res.Resources.getSystem().configuration.locales[0])
        val now = app.resources.configuration
        if (now.locales[0] == locale && now.layoutDirection == android.text.TextUtils.getLayoutDirectionFromLocale(locale)) return app
        return app.createConfigurationContext(android.content.res.Configuration(now).apply { setLocale(locale); setLayoutDirection(locale) })
    }

    /**
     * (21 December 2026) What a ring's picture is drawn from, of the settings: the language, the place and the scene
     * (scenery, graphics, the Moon's day, seasons, stars), the real weather switch. Its picture is drawn again when this
     * changes, or the day's weather does ([watch]).
     */
    internal fun drawnFrom(s: com.noor.app.data.AppSettings): Any = listOf(s.language, RingPrefs.of(s).scene, s.skyGraphics, s.realWeather)

    /**
     * What the scene is made from, as a line: the place, the scenery and its options, the graphics level it is drawn at
     * ([level], resolved), the day's real weather where it is followed ([weather]: Observed's key), and (debug builds)
     * another day's weather. A picture is used only where the screen's is the same.
     */
    fun look(place: RingPlace, level: String, weather: Int?): String =
        listOf(place.point.latitude, place.point.longitude, place.zone.id, place.scenery.name, place.graphics.name, place.hijriAdjust, place.landSeed,
            place.seasons, place.trueStars, level, weather ?: 0, RingDebug.seedOffset).joinToString("|")

    /** (25 December 2026) What two [look]s differ in, for the log: the parts' names, never what they hold (the place's position). */
    fun apart(a: String, b: String): String {
        val x = a.split('|'); val y = b.split('|')
        return if (x.size != y.size) "another form" else x.indices.filter { x[it] != y[it] }.map { PARTS.getOrElse(it) { "?" } }.distinct().joinToString(", ").ifEmpty { "nothing" }
    }
    private val PARTS = listOf("place", "place", "time zone", "scenery", "graphics", "Hijri day", "land", "seasons", "stars", "level", "weather", "debug weather")

    /** Whether two [look]s are of the same scene; [weather] false: whatever the day's weather (not read yet). */
    fun sameScene(a: String, b: String, weather: Boolean = true): Boolean {
        val x = a.split('|'); val y = b.split('|')
        return x.size == y.size && x.indices.all { (!weather && it == WEATHER_AT) || x[it] == y[it] }
    }
    private const val WEATHER_AT = 10

    private fun frames(context: Context) = context.getSharedPreferences("ring_frames", Context.MODE_PRIVATE)
    /** (23 December 2026) With each layout: the density it was measured at, and what rang ([Shape]); and the window's [Bars]. */
    internal fun frameMeta(context: Context) = context.getSharedPreferences("ring_frames_meta", Context.MODE_PRIVATE)

    /**
     * (24 December 2026, the coordinator) The system's navigation mode (Settings.Secure "navigation_mode": buttons,
     * two buttons, gestures; -1 unknown): it changes the bottom bar's height without changing the screen's size, so the
     * bars and layouts measured under another mode are not used.
     */
    fun navMode(context: Context): Int =
        runCatching { android.provider.Settings.Secure.getInt(context.contentResolver, "navigation_mode", -1) }.getOrDefault(-1)

    /**
     * (23 December 2026) The ringing window itself as last measured on the screen: its size (px), the display's density
     * (dpi), and what the system's bars and cutouts take at each side (px; the screen's `WindowInsets.safeDrawing`). The
     * screen is laid out ahead with these ([RingLayoutProbe]) in a language it has not shown yet.
     */
    data class Bars(val w: Int, val h: Int, val dpi: Int, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        fun encode() = "$w,$h,$dpi,$left,$top,$right,$bottom"
        companion object {
            fun decode(s: String?): Bars? = runCatching { val f = s!!.split(',').map { it.toInt() }; Bars(f[0], f[1], f[2], f[3], f[4], f[5], f[6]) }.getOrNull()
        }
    }

    /**
     * (23 December 2026) What rang when a layout was measured, as far as it moves the screen's words and buttons: the
     * sound (a bundled [asset] or the user's [file]), whether its name was shown ([named]) and whether the Adhan's words
     * were ([words]). The same ring is laid out ahead in another language with these.
     */
    data class Shape(val asset: String?, val file: String?, val named: Boolean, val words: Boolean) {
        fun encode() = listOf(asset ?: "", file ?: "", if (named) "1" else "0", if (words) "1" else "0").joinToString("\u001F")
        companion object {
            fun decode(s: String?): Shape? = runCatching {
                val f = s!!.split('\u001F')
                Shape(f[0].ifEmpty { null }, f[1].ifEmpty { null }, f[2] == "1", f[3] == "1")
            }.getOrNull()
        }
    }

    /**
     * The screen's layout for [key], as it was last measured on the screen; (23 December 2026) with the window's [bars]
     * and density, and what rang ([shape]), when known.
     */
    fun record(context: Context, key: String, frame: Frame, bars: Bars? = null, shape: Shape? = null) {
        runCatching {
            frames(context).edit().putString(key, frame.encode()).apply()
            if (bars != null || shape != null) frameMeta(context).edit().apply {
                if (bars != null) {
                    val nav = navMode(context)
                    putString("bars", bars.encode()); putInt("dpi|$key", bars.dpi); putInt("nav", nav); putInt("nav|$key", nav)
                }
                if (shape != null) putString("shape|$key", shape.encode())
            }.apply()
        }
    }

    /** (23 December 2026) The ringing window as last measured ([Bars]); null: never yet. */
    fun bars(context: Context): Bars? {
        val meta = frameMeta(context)
        // (24 December 2026) Measured under another navigation mode: its bottom bar is not this one's. (None kept: an
        // older version's, usable as before.)
        if (meta.getInt("nav", -2).let { it != -2 && it != navMode(context) }) return null
        return Bars.decode(meta.getString("bars", null))
    }

    /**
     * (26 December 2026) The ringing window where none has been on the screen yet: the whole display, upright on a phone, with the
     * bars and cutouts Android says a window has there (as the screen's own, [ringBars]). Android 11 and later; null: not known.
     */
    internal fun wholeWindow(context: Context): Bars? = if (Build.VERSION.SDK_INT < 30) null else runCatching {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)
        val m = android.util.DisplayMetrics().also { @Suppress("DEPRECATION") display.getRealMetrics(it) }
        val window = context.createDisplayContext(display).createWindowContext(android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val i = window.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.windowInsets
            .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
        Bars(m.widthPixels, m.heightPixels, m.densityDpi, i.left, i.top, i.right, i.bottom).takeIf { it.h > it.w || it.h * 160 >= 600 * it.dpi }
    }.onFailure { Log.w(TAG, "The window's bars are not known", it) }.getOrNull()

    /**
     * (26 December 2026) What [prayer]'s ring at [atMs] will sound, from the settings, as the alert itself chooses it, where no
     * prayer's ring has been on the screen yet ([shapeFor]); null: nothing sounds.
     */
    internal fun shapeOf(context: Context, prayer: com.noor.prayer.Prayer, s: com.noor.app.data.AppSettings, atMs: Long): Shape? = runCatching {
        val day = java.time.Instant.ofEpochMilli(atMs).atZone(RingPrefs.of(s).place?.second ?: java.time.ZoneId.systemDefault()).toLocalDate()
        val source = com.noor.alerts.SoundLibrary.get(context).resolve(prayer, s.alerts.alert(prayer), com.noor.alerts.CustomSounds(context), s.alerts.favourites, day)?.source
        val asset = (source as? com.noor.alerts.SoundSource.Asset)?.path; val file = (source as? com.noor.alerts.SoundSource.LocalFile)?.file?.absolutePath
        if (asset == null && file == null) null
        else Shape(asset, file, named = ringSound(context, asset, file, false) != null, words = asset != null && AdhanPhrases.load(context, asset) != null)
    }.getOrNull()

    /** (23 December 2026) What rang when the layout [key] was measured; null: not known. */
    fun shape(context: Context, key: String): Shape? = Shape.decode(frameMeta(context).getString("shape|$key", null))

    /**
     * (23 December 2026) Whether a layout kept under [key] was measured at another density than the display's now, or
     * (24 December 2026) under another navigation mode: not to be used. (None kept: an older version's, usable.)
     */
    private fun otherDensity(context: Context, key: String): Boolean {
        val meta = frameMeta(context)
        return meta.getInt("dpi|$key", -1).let { it != -1 && it != context.resources.displayMetrics.densityDpi } ||
            meta.getInt("nav|$key", -2).let { it != -2 && it != navMode(context) }
    }

    /** The layout to draw a ring of [kind] with: its own, or (a prayer) another prayer's of the same language and text size. */
    fun frameFor(context: Context, kind: String): Pair<String, Frame>? {
        val k = key(kind, context)
        val all = frames(context).all
        if (!otherDensity(context, k)) Frame.decode(all[k] as? String)?.let { return k to it }
        if (kind == "ALARM") return null
        val tail = k.substringAfter('|')
        return all.entries.firstOrNull { (key, _) -> key.substringAfter('|') == tail && key.substringBefore('|').let { it != "ALARM" && it != "SHURUQ" } && !otherDensity(context, key) }
            ?.let { (key, v) -> Frame.decode(v as? String)?.let { key to it } }
    }

    /**
     * (23 December 2026) What rang for a ring of [kind] in some language, to lay its screen out ahead in another
     * ([RingLayoutProbe]): that kind's own, else another prayer's (as [frameFor] takes another prayer's layout).
     */
    fun shapeFor(context: Context, kind: String): Shape? {
        val all = frameMeta(context).all.filterKeys { it.startsWith("shape|") }.mapKeys { it.key.removePrefix("shape|") }
        fun of(k: String) = Shape.decode(all[k] as? String)
        return all.keys.filter { it.substringBefore('|') == kind }.firstNotNullOfOrNull { of(it) }
            ?: all.keys.filter { it.substringBefore('|').let { p -> p != "ALARM" && p != "SHURUQ" } }.firstNotNullOfOrNull { of(it) }
    }

    /** (21 December 2026) The horizon (a share of the height) the screen last laid its scene out at on a window of this size. */
    fun horizonAt(context: Context, w: Int, h: Int): Float? = runCatching {
        frames(context).all.values.mapNotNull { Frame.decode(it as? String) }.firstOrNull { it.w == w && it.h == h && it.horizon in 0.05f..0.95f }?.horizon
    }.getOrNull()

    private fun dir(context: Context) = File(context.filesDir, DIR).apply { mkdirs() }

    /** The picture kept for the moment nearest [momentMs] (within [NEAR_MS]), read; null: none. */
    fun near(context: Context, momentMs: Long, w: Int, h: Int): Shown? {
        val m = nearest(context, momentMs, w, h) ?: return null
        val bmp = BitmapFactory.decodeFile(File(dir(context), "${m.atMs}.jpg").path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: return null
        return Shown(bmp.asImageBitmap(), m)
    }

    private fun nearest(context: Context, momentMs: Long, w: Int, h: Int): Meta? {
        val metas = runCatching { metas(context) }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        return metas.filter { fresh(it.madeAtMs, now) && kotlin.math.abs(it.atMs - momentMs) <= NEAR_MS && it.frame.w == w && it.frame.h == h }
            .minWithOrNull(compareBy<Meta> { kotlin.math.abs(it.atMs - momentMs) }.thenByDescending { it.madeAtMs })
    }

    /**
     * Whether a picture made at [madeAtMs] can still be the scene now: made in the last half hour. One "made" after now
     * was made while the clock stood later (set back since, by hand or by the network): it says nothing of now, and it
     * would never grow old (on the emulator such pictures were kept over every new one and one was shown for a ring).
     */
    internal fun fresh(madeAtMs: Long, nowMs: Long) = madeAtMs in (nowMs - 30 * 60_000L)..(nowMs + 60_000L)

    private fun metas(context: Context): List<Meta> = dir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
        runCatching {
            val o = JSONObject(f.readText())
            Meta(o.getLong("at"), o.getString("key"), Frame.decode(o.getString("frame"))!!, o.getString("look"), o.getLong("made"))
        }.getOrNull()
    }

    private fun keep(context: Context, meta: Meta, bmp: Bitmap) {
        val d = dir(context)
        val tmp = File(d, "${meta.atMs}.jpg.tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        tmp.renameTo(File(d, "${meta.atMs}.jpg"))
        File(d, "${meta.atMs}.json").writeText(JSONObject().put("at", meta.atMs).put("key", meta.key).put("frame", meta.frame.encode())
            .put("look", meta.look).put("made", meta.madeAtMs).toString())
        // (Those of rings gone by are let go, by when they were made (a ring is at most [LEAD_MS] and a little after its
        // picture), and any not [fresh]; at most a few are kept.)
        val now = System.currentTimeMillis()
        val (kept, stale) = metas(context).partition { fresh(it.madeAtMs, now) }
        (stale + kept.sortedByDescending { it.madeAtMs }.drop(6)).forEach { m ->
            File(d, "${m.atMs}.jpg").delete(); File(d, "${m.atMs}.json").delete()
        }
    }

    // ---- When: a few minutes before each ring ----

    private fun ahead(context: Context) = context.getSharedPreferences("ring_ahead", Context.MODE_PRIVATE)

    private fun stored(context: Context): List<Pair<Long, String>> = ahead(context).all.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to (v as? String ?: "ALARM") } }

    /** The rings armed ([AlertHost.onRingsArmed]): kept, and the next one's picture asked for [LEAD_MS] before it. */
    fun planAhead(context: Context, rings: List<RingAhead>, more: Boolean) {
        val now = System.currentTimeMillis()
        // (21 December 2026) Rings told one at a time ([more]: a test of the Adhan, a snooze) are kept until they ring: the
        // whole plan told again after any change of the settings names the prayers, the alarms and the snoozes, never a
        // test, whose picture was then never drawn (a language changed a minute before it: "none due").
        val told = context.getSharedPreferences("ring_ahead_told", Context.MODE_PRIVATE)
        val kept = told.all.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to (v as? String ?: "ALARM") } } +
            (if (more) rings.map { it.atMs to kind(it.prayer, it.alarm) } else emptyList())
        val live = kept.filter { it.first > now - 60_000L }.distinctBy { it.first }
        told.edit().clear().apply { live.forEach { (at, k) -> putString(at.toString(), k) } }.apply()
        val all = (if (more) stored(context) else emptyList()) + rings.map { it.atMs to kind(it.prayer, it.alarm) } + live
        val keep = all.filter { it.first > now - 60_000L }.sortedBy { it.first }.distinctBy { it.first }.take(24)
        ahead(context).edit().clear().apply { keep.forEach { (at, k) -> putString(at.toString(), k) } }.apply()
        armNext(context, keep)
        if (more) rings.firstOrNull { it.atMs - now in 1L..59_999L }?.let { drawAtOnce(context, it.atMs, kind(it.prayer, it.alarm), keep.first { r -> r.first > now }.first) }
    }

    /** The last moments before a ring, in which nothing of a picture is drawn any more: the ring's own. */
    private const val FREE_MS = 1_500L
    /** What a picture needs at the least: none is begun with less left before a ring's own moments. */
    private const val LEAST_MS = 1_000L
    /** A message kept waiting this long on the main thread: the phone is too busy to draw a picture now. */
    private const val HELD_MS = 400L
    /** First the answer of the button that asked for the ring, then its picture. */
    private const val ANSWER_MS = 250L
    private var byHand: kotlinx.coroutines.Job? = null
    /** Whether a picture is being drawn for a ring asked for by hand ([drawAtOnce]). */
    internal val drawingAtOnce: Boolean get() = byHand?.isActive == true

    /**
     * (26 December 2026, a film of the release: "Test in 5 seconds" opened on a bare sky, the dunes 1.2 s later) A ring asked for by
     * hand is seconds away: its picture is drawn now, by the app that is open, from no broadcast of ours that the ring's own
     * would wait for ([renderNext] leaves a ring so near alone for that). The rule above it: **no ring is ever late for a picture.**
     * Both need the main thread, so what is not ready [FREE_MS] before the next ring of all ([nextMs]: this one, or a real one before
     * it) is given up; none is begun that could hardly be ready by then ([LEAST_MS]); and on a phone too busy for it, it is given up
     * at the first sign ([mainThreadHeld]; on an overloaded emulator a drawing that went on made the sound 3.5 s late). The ring
     * then opens as it does without one.
     */
    private fun drawAtOnce(context: Context, atMs: Long, kind: String, nextMs: Long) {
        val app = context.applicationContext as? NoorApplication ?: return
        if (!androidx.core.os.UserManagerCompat.isUserUnlocked(app)) return
        byHand?.cancel()
        byHand = app.container.scope.launch(Dispatchers.Main) {
            val until = nextMs - FREE_MS
            val r = withTimeoutOrNull((until - System.currentTimeMillis()).coerceAtLeast(0L)) {
                kotlinx.coroutines.coroutineScope {
                    val held = async(Dispatchers.Default) { mainThreadHeld() }
                    val work = async { delay(ANSWER_MS); runCatching { render(app, atMs, kind, until) }.getOrElse { "failed: $it" } }
                    kotlinx.coroutines.selects.select<String> { work.onAwait { it }; held.onAwait { "given up: the phone is busy (its main thread held for $it ms)" } }
                        .also { work.cancel(); held.cancel() }
                }
            } ?: "given up: its ring comes"
            Log.i(TAG, "Ring picture at once ($kind): $r")
        }
    }

    /** Comes back once a message like a ring's own had to wait longer than [HELD_MS] for the main thread: how long, in ms. */
    private suspend fun mainThreadHeld(): Long {
        val main = Handler(android.os.Looper.getMainLooper())
        while (true) {
            val asked = System.nanoTime()
            val waited = kotlinx.coroutines.suspendCancellableCoroutine<Long> { c -> main.post { c.resumeWith(Result.success((System.nanoTime() - asked) / 1_000_000L)) } }
            if (waited > HELD_MS) return waited
            delay(50)
        }
    }

    private fun armNext(context: Context, rings: List<Pair<Long, String>> = stored(context), notBefore: Long = 0L) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(context, REQUEST, Intent(context, RingPictureReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val now = System.currentTimeMillis()
        val next = rings.filter { it.first > now + 20_000L }.minByOrNull { it.first }
        if (next == null) { am.cancel(pi); return }
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        // (Without exact alarms, Android may deliver it some minutes late: asked for earlier.)
        val at = maxOf(now + 5_000L, notBefore, next.first - if (exact) LEAD_MS else 2 * LEAD_MS)
        runCatching { if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
            .onFailure { runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } }
    }

    /** The next ring's picture, if it is due within the lead; then the one after is asked for. */
    suspend fun renderNext(app: NoorApplication): String {
        val now = System.currentTimeMillis()
        // (Never while a ring is on the screen: the two would draw at once. Again in a minute.)
        if (com.noor.alerts.AdhanService.nowPlaying.value != null) { armNext(app, stored(app), notBefore = now + 60_000L); return "a ring is on the screen: again in a minute" }
        val next = stored(app).filter { it.first > now + 3_000L && it.first <= now + 2 * LEAD_MS + 60_000L }.minByOrNull { it.first }
        // (24 December 2026, the coordinator) No drawing for a ring under a minute away: drawn from this alarm, it holds
        // the alarm's broadcast open, and the Adhan's own broadcast would wait for it. The ring opens as it does without one.
        val r = if (next == null) "none due" else if (next.first - now < 60_000L) "its ring is under a minute away: no picture" else render(app, next.first, next.second)
        // (21 December 2026) Then the ring after this one: this one, still the next, was asked for again at once (its
        // lead long passed) and drawn again every few seconds until it rang (emulator-5558: 30 times in 3 minutes).
        // A change of what it is drawn from draws it again ([watch]).
        armNext(app, stored(app).filter { next == null || it.first > next.first })
        return r
    }

    /**
     * The scene of a ring of [kind] at [atMs], drawn now and kept. Returns what was done, for the log. Runs on the main
     * thread (the scene is composed there, as on the screen); the drawing itself is the GPU's and the renderer's own thread's.
     * [until]: for a ring seconds away ([drawAtOnce]), the moment by which it must be ready.
     */
    suspend fun render(app: NoorApplication, atMs: Long, kind: String, until: Long? = null): String {
        // (24 December 2026, the coordinator) Given up as soon as a ring begins: the ring has the main thread to itself.
        if (com.noor.alerts.AdhanService.nowPlaying.value != null) return "a ring is on the screen"
        return kotlinx.coroutines.coroutineScope {
            val work = async { renderNow(app, atMs, kind, until) }
            val ring = async { com.noor.alerts.AdhanService.nowPlaying.first { it != null } }
            kotlinx.coroutines.selects.select<String> { work.onAwait { it }; ring.onAwait { "a ring began: the drawing given up" } }
                .also { work.cancel(); ring.cancel(); if (it.startsWith("a ring began")) Log.i(TAG, "Ring picture: $it") }
        }
    }

    private suspend fun renderNow(app: NoorApplication, atMs: Long, kind: String, until: Long?): String = withContext(Dispatchers.Main) {
        fun tooLate() = until != null && until - System.currentTimeMillis() < LEAST_MS
        if (!androidx.core.os.UserManagerCompat.isUserUnlocked(app)) return@withContext "locked"
        val s = app.container.settings.settings.first()
        val prefs = RingPrefs.of(s)
        val place = prefs.scene ?: return@withContext "no place"
        if (s.realWeather) withTimeoutOrNull(3_000L) { runCatching { ringWeather(app, place) } }
        val ctx = ringContext(app, s.language)
        if (tooLate()) return@withContext "not begun: its ring comes"
        // (23 December 2026) None for this language or text size yet: the screen laid out now, out of sight, as it will
        // stand ([RingLayoutProbe]); if that cannot be trusted or fails, no picture, as before.
        val (key, frame) = frameFor(ctx, kind)
            ?: runCatching { withTimeoutOrNull(15_000L) { RingLayoutProbe.measure(app, ctx, kind, s, atMs, byHand = until != null) } }.onFailure { Log.w(TAG, "Layout ahead failed", it) }.getOrNull()
            ?: return@withContext "no layout for $kind yet (${RingLayoutProbe.lastWhy})"
        // (26 December 2026) Tested again a moment later: the picture that is there is this ring's own too.
        if (until != null && nearest(app, atMs, frame.w, frame.h)?.let { it.key == key && it.frame == frame && it.look == lookNow(app, place) } == true) return@withContext "there already ($key)"
        if (tooLate()) return@withContext "not begun: its ring comes"
        com.noor.app.util.SlowForTest.pictureHoldsMs.takeIf { it > 0L }?.let { Log.i(TAG, "The main thread held for $it ms (debug)"); Thread.sleep(it) }
        com.noor.app.util.SlowForTest.pictureMs.takeIf { it > 0L }?.let {
            Log.i(TAG, "Drawing made $it ms slower (debug)")
            com.noor.app.util.SlowForTest.ringDuringS.takeIf { s -> s > 0 }?.let { s ->
                com.noor.app.util.SlowForTest.ringDuringS = 0
                CoroutineScope(Dispatchers.Default).launch {
                    delay(7_000L)
                    val ok = com.noor.alerts.AlertScheduler.scheduleTest(app, com.noor.prayer.Prayer.ASR, s)
                    Log.i(TAG, "A test Adhan set $s s ahead during the drawing (debug): $ok")
                }
            }
            kotlinx.coroutines.delay(it)
        }
        val began = SystemClock.uptimeMillis()
        val bmp = withTimeoutOrNull(40_000L) { draw(ctx, place, atMs, frame) } ?: return@withContext "not drawn in time"
        val level = com.noor.app.sky.SkyLevels.resolve(app, place.graphics).name
        val meta = Meta(atMs, key, frame, lookNow(app, place), System.currentTimeMillis())
        withContext(Dispatchers.IO) { keep(app, meta, bmp) }
        "drawn for ${java.time.Instant.ofEpochMilli(atMs)} ($key, $level) in ${SystemClock.uptimeMillis() - began} ms"
    }

    /** [look] as a scene drawn now has it. */
    private fun lookNow(app: NoorApplication, place: RingPlace): String =
        look(place, com.noor.app.sky.SkyLevels.resolve(app, place.graphics).name, com.noor.app.sky.Observed.today.value?.key)

    /** The scene on a display of the screen's size that only Minhad draws on, read back once it is whole. */
    private suspend fun draw(context: Context, place: RingPlace, atMs: Long, frame: Frame): Bitmap? {
        val dm = context.getSystemService(DisplayManager::class.java) ?: return null
        val reader = ImageReader.newInstance(frame.w, frame.h, PixelFormat.RGBA_8888, 3)
        val thread = HandlerThread("NoorRingPicture").apply { start() }
        val lock = Any()
        var latest: android.media.Image? = null
        reader.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage() }.getOrNull()?.let { img -> synchronized(lock) { latest?.close(); latest = img } } }, Handler(thread.looper))
        val vd = dm.createVirtualDisplay("NoorRingPicture", frame.w, frame.h, context.resources.displayMetrics.densityDpi, reader.surface, 0)
        val owner = Owner()
        var shown: Presentation? = null
        try {
            val done = CompletableDeferred<Unit>()
            val pres = Presentation(context, vd.display, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
            shown = pres
            val view = ComposeView(pres.context).apply {
                setViewTreeLifecycleOwner(owner); setViewTreeSavedStateRegistryOwner(owner); setViewTreeViewModelStoreOwner(owner)
                setContent {
                    val words = androidx.compose.runtime.remember { mutableFloatStateOf(frame.wordsAt) }
                    NoorTheme(ThemeMode.DARK) {
                        CompositionLocalProvider(LocalLayoutDirection provides (if (frame.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr),
                            LocalAmbientMotion provides com.noor.app.ui.components.systemAllowsAmbientMotion(), LocalRingWords provides words) {
                            Box(Modifier.fillMaxSize().background(RingInk.Night)) {
                                RingScenery(place, frame.horizon, wordsFoot = frame.wordsFoot, onShown = { done.complete(Unit) }, hidden = { true }, atMs = atMs, fixed = frame)
                            }
                        }
                    }
                }
            }
            pres.setContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            pres.window?.decorView?.let { it.setViewTreeLifecycleOwner(owner); it.setViewTreeSavedStateRegistryOwner(owner); it.setViewTreeViewModelStoreOwner(owner) }
            pres.show()
            done.await()
            // (A few more frames, so that what is read back is the frame with the whole scene in it.)
            delay(300); view.invalidate(); delay(200)
            val img = synchronized(lock) { latest.also { latest = null } } ?: return null
            return img.use { im ->
                val plane = im.planes[0]
                val stride = plane.rowStride / plane.pixelStride
                val full = Bitmap.createBitmap(stride, frame.h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }
                if (stride == frame.w) full else Bitmap.createBitmap(full, 0, 0, frame.w, frame.h).also { full.recycle() }
            }
        } finally {
            runCatching { shown?.dismiss() }
            owner.destroy()
            vd.release()
            synchronized(lock) { latest?.close(); latest = null }
            reader.close()
            thread.quitSafely()
        }
    }

    /** What a composition out of any activity needs: a lifecycle (resumed while it draws), saved state and view models. */
    internal class Owner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
        override val viewModelStore = ViewModelStore()
        init { saved.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
        fun destroy() { registry.currentState = Lifecycle.State.DESTROYED; viewModelStore.clear() }
    }

    /** The receiver's work, on its own scope: at most a minute (an alarm's broadcast may take that long). */
    private val changes = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)

    /** (21 December 2026) Minhad's language or the phone's changed (NoorApplication.onConfigurationChanged). */
    fun languageChanged() { changes.tryEmit("the language") }

    /**
     * (21 December 2026) The next ring's picture drawn again when what it is drawn from changes ([drawnFrom], the day's
     * weather, [languageChanged]) while it is due, a few minutes before the ring ([renderNext]: nothing when none is).
     * Without it a picture drawn before the change was not the ring's own and was not used. Once the app has started.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun watch(app: NoorApplication, scope: kotlinx.coroutines.CoroutineScope) {
        scope.launch {
            val settings = kotlinx.coroutines.flow.combine(app.container.settings.settings.map { drawnFrom(it) }.distinctUntilChanged(),
                androidx.compose.runtime.snapshotFlow { com.noor.app.sky.Observed.today.value?.key }.distinctUntilChanged()) { a, w -> a to w }
                .distinctUntilChanged().drop(1).map { "the settings or the day's weather" }
            kotlinx.coroutines.flow.merge(settings, changes).debounce(1_500L).collect { why ->
                val r = withTimeoutOrNull(50_000L) { runCatching { renderNext(app) }.getOrElse { "failed: $it" } } ?: "timed out"
                Log.i(TAG, "Ring picture again ($why changed): $r")
            }
        }
    }

    fun onAlarm(app: NoorApplication, done: () -> Unit) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val r = withTimeoutOrNull(50_000L) { runCatching { renderNext(app) }.getOrElse { "failed: $it" } } ?: "timed out"
                Log.i(TAG, "Ring picture: $r")
            } finally { done() }
        }
    }
}

/** (16 December 2026) A few minutes before a ring: its scene's picture ([RingPicture]). */
class RingPictureReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? NoorApplication ?: return
        // (24 December 2026) Let go before the next ring, the drawing going on (HeldBroadcast).
        val done = com.noor.alerts.HeldBroadcast.hold(app, goAsync())
        RingPicture.onAlarm(app) { done() }
    }
}
