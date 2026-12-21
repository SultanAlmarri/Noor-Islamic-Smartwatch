package com.noor.app.sky

import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Log
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics

/**
 * The six sceneries of the real sky, as different from each other as land can be: sand, forest and snow peak, ice,
 * water, green hills and red rock. Each is a path-traced picture of a place (assets/sky2/land/<id>), which also says
 * how high the camera stands and where its water lies. [signatureYear] is the time of year it is shown in when the
 * seasons are not followed (0 midwinter .. 0.5 midsummer).
 */
enum class Biome(val id: String, val eye: Float, val focal: Float, val waterRough: Float, val waterClear: Float, val signatureYear: Float) {
    /** The Arabian sand sea, from the crest of a high dune. */
    DUNES("dunes", 1.9f, 1.15f, 0.3f, 0.2f, 0.12f),
    /** The Pacific Northwest: tall firs, still water, a snow-capped volcano. */
    RAINFOREST("pnw", 2.0f, 1.15f, 0.10f, 0.45f, 0.42f),
    /** The far north in winter: snow peaks over a fjord, the aurora. */
    ARCTIC("arctic", 2.0f, 1.15f, 0.08f, 0.30f, 0.0f),
    /** The sea and the sky. */
    OCEAN("ocean", 3.0f, 1.15f, 0.55f, 0.25f, 0.40f),
    /** Green hills and oaks in spring. */
    MEADOW("meadow", 2.0f, 1.15f, 0.12f, 0.35f, 0.30f),
    /** Red rock (0.14): Cathedral Rock over a pool of Oak Creek, its cottonwoods and willows (Sedona, Arizona). */
    CANYON("canyon", 2.0f, 1.15f, 0.12f, 0.32f, 0.35f);

    companion object {
        /**
         * The scenery for a choice in Settings. (0.30: until 0.29 "Automatic", the default, chose one from the place's
         * country, latitude and height; the owner had it removed, and the dunes are the default.)
         */
        fun of(scenery: Scenery): Biome = when (scenery) {
            Scenery.DUNES -> DUNES
            Scenery.HILLS, Scenery.RAINFOREST -> RAINFOREST
            Scenery.ARCTIC -> ARCTIC
            Scenery.SEA -> OCEAN
            Scenery.SAVANNA -> MEADOW
            Scenery.MOUNTAINS, Scenery.CANYON -> CANYON
        }
    }
}

/**
 * Whether the real sky can be used on this phone, at which quality, and what to do when it cannot.
 *
 * - It needs OpenGL ES 3.0 with float render targets (nearly every phone since about 2016). Where that is missing, or
 *   a shader is refused, [fail] is called and the 0.9 sky is used instead, for good until the app is updated.
 * - A native crash cannot be caught, so each start is counted before the renderer is built ([beginAttempt]) and
 *   cleared once a picture is on screen ([succeeded]): after three starts of this version that never got that far,
 *   the 0.9 sky is used.
 * - The quality tier is chosen from the phone's GPU and memory, and steps down by itself if pictures take too long
 *   ([stepDown]); Settings can fix it, or choose the 0.9 sky ("Classic").
 */
object RealSky {
    /**
     * How much is drawn: the size of the picture relative to the screen, how often it is redrawn (ms: at most, when
     * nothing but the air moves, when there is water), and by how much the clouds' and the land's pictures are
     * coarsened when read (1 = as shipped, 2 = half).
     */
    enum class Tier(val sceneScale: Float, val frameMs: Long, val stillMs: Long, val waterMs: Long, val cloudSample: Int, val landSample: Int) {
        ULTRA(1.00f, 33, 66, 33, 1, 1),
        HIGH(0.85f, 33, 100, 40, 1, 1),
        MEDIUM(0.72f, 40, 150, 55, 2, 1),
        LOW(0.58f, 50, 220, 80, 2, 2),
    }

    private const val PREFS = "noor_ui"
    private const val K_ATTEMPTS = "real_sky_attempts"
    private const val K_ATTEMPTS_FOR = "real_sky_attempts_for"
    private const val K_FAILED = "real_sky_failed_for"
    private const val K_TIER = "real_sky_tier"
    private const val K_TIER_FOR = "real_sky_tier_for"
    private const val TAG = "NoorRealSky"
    private const val K_SOFTWARE = "real_sky_software_gpu"

    /**
     * (15 December 2026) Whether this phone's GPU is really its CPU (SwiftShader, llvmpipe, softpipe: emulators, a phone
     * without a working graphics driver), as the real sky's renderer found it: it asks on its one-pixel surface before it
     * makes any surface on the screen, and refuses there, left to choose (AUTO). null until it has asked once on this
     * build of Android. Observable (Compose state, set on the main thread); [softwareGpu] also reads what an earlier run
     * found, kept in the app's settings with the build of Android it was found on.
     */
    val gpuIsSoftware = androidx.compose.runtime.mutableStateOf<Boolean?>(null)

    /** (15 December 2026) [gpuIsSoftware], or what an earlier run of the app found on this build of Android; null: not known yet. Cheap: no GPU is asked. */
    fun softwareGpu(context: Context): Boolean? {
        gpuIsSoftware.value?.let { return it }
        val kept = runCatching { context.getSharedPreferences(PREFS, 0).getString(K_SOFTWARE, null) }.getOrNull() ?: return null
        val at = kept.lastIndexOf('|')
        if (at < 0 || kept.substring(0, at) != android.os.Build.FINGERPRINT) return null
        return (kept.substring(at + 1) == "1")
    }

    /** A renderer's name that is a GPU drawn by the CPU. */
    internal fun isSoftware(renderer: String): Boolean = Regex("swiftshader|llvmpipe|softpipe|software").containsMatchIn(renderer.lowercase())

    /** The renderer has said what it is (on any thread): kept for [softwareGpu]. Returns whether it is software. */
    internal fun noteRenderer(context: Context, renderer: String): Boolean {
        val soft = isSoftware(renderer)
        main.post { gpuIsSoftware.value = soft }
        runCatching { context.getSharedPreferences(PREFS, 0).edit().putString(K_SOFTWARE, android.os.Build.FINGERPRINT + "|" + (if (soft) "1" else "0")).apply() }
        return soft
    }

    /**
     * (0.14) The renderer has a surface and has not yet put its first picture on it: the opening holds its dusk closed
     * over that moment (a short while at most: Opening.drive), so it opens onto the scene and not onto the waiting sky.
     */
    val waitingForPicture = androidx.compose.runtime.mutableStateOf(false)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    internal fun waiting(now: Boolean) { main.post { waitingForPicture.value = now } }

    /** 0 = may be used, 1 = cannot be used on this phone (observed by the home screen). */
    val unusable = mutableIntStateOf(-1)
    /** The quality chosen in Settings. */
    @Volatile var graphics: SkyGraphics = SkyGraphics.AUTO

    /** The sky that holds the scene's place until its first picture; `final.frag` fades in from the same colour. */
    val WAITING_SKY = androidx.compose.ui.graphics.Color(0xFF26355C)
    @Volatile private var engine: RealSkyEngine? = null
    /** Tests and previews have no GPU. */
    @Volatile var forceOff = false
    /** When the sky was last touched (uptime, ms) and how many times: a touch sends a breath of wind through it. */
    @Volatile internal var gustAt = 0L
    @Volatile internal var gusts = 0

    /** A touch on the sky: a breath of wind. The grass bends, the rain slants; then it settles. (0.30: not the water, RealSkyFrame.water; 0.33: not the clouds, RealSkyEngine.cloudPlace.) */
    fun gust() {
        gustAt = android.os.SystemClock.uptimeMillis()
        gusts++
        engine?.wake()
    }

    private fun version(context: Context): Long = runCatching {
        @Suppress("DEPRECATION") context.packageManager.getPackageInfo(context.packageName, 0).let { if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
    }.getOrDefault(0L)

    /** Whether to show the real sky now. */
    fun usable(context: Context, choice: SkyGraphics): Boolean {
        graphics = choice
        if (forceOff) return false
        if (unusable.intValue < 0) {
            val p = runCatching { context.getSharedPreferences(PREFS, 0) }.getOrNull()
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val es3 = (am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0) >= 0x30000
            val failed = p?.getLong(K_FAILED, -1L) == version(context)
            val crashed = (p?.getInt(K_ATTEMPTS, 0) ?: 0) >= 3 && p?.getLong(K_ATTEMPTS_FOR, -1L) == version(context)
            if (crashed) Log.w(TAG, "The real sky did not start three times: using the 0.9 sky")
            unusable.intValue = if (!es3 || failed || crashed || p == null) 1 else 0
        }
        return unusable.intValue == 0
    }

    /**
     * (0.18) The app is starting on the home screen: the renderer gets ready behind the launch screen (its shaders,
     * the scenery's pictures). Nothing happens where the real sky is not used.
     */
    fun prewarm(context: Context, settings: com.noor.app.data.AppSettings) {
        if (forceOff) return
        runCatching {
            if (SkyLevels.resolve(context, settings.skyGraphics) != SkyLevel.HIGH || !usable(context, settings.skyGraphics)) return
            val place = com.noor.app.data.PrayerProvider.place(settings)
            val biome = place?.let { Biome.of(settings.scenery) }
            engine(context).prewarm(biome)
        }
    }

    /**
     * (15 December 2026) The ringing screen is opening on [scenery] at the graphics [choice]: the renderer gets ready
     * while the screen is made (from the alarms' own copy of the look, readable before the settings are). Nothing
     * happens where the real sky is not used.
     */
    fun prewarm(context: Context, scenery: com.noor.app.data.Scenery, choice: SkyGraphics) {
        if (forceOff) return
        runCatching {
            if (SkyLevels.resolve(context, choice) != SkyLevel.HIGH || !usable(context, choice)) return
            engine(context).prewarm(Biome.of(scenery))
        }
    }

    /** 0.18: Android is short of memory: the sky lets go of what it keeps for the next pictures. */
    fun trimMemory() { engine?.trimMemory() }

    internal fun engine(context: Context): RealSkyEngine = engine ?: synchronized(this) {
        engine ?: RealSkyEngine(context.applicationContext).also { engine = it }
    }

    internal fun beginAttempt(context: Context) {
        runCatching {
            val p = context.getSharedPreferences(PREFS, 0)
            val v = version(context)
            val n = if (p.getLong(K_ATTEMPTS_FOR, -1L) == v) p.getInt(K_ATTEMPTS, 0) else 0
            p.edit().putInt(K_ATTEMPTS, n + 1).putLong(K_ATTEMPTS_FOR, v).commit()
        }
    }

    /** The home screen was left before the first picture: that start does not count against the renderer. */
    internal fun cancelAttempt(context: Context) {
        runCatching { context.getSharedPreferences(PREFS, 0).let { it.edit().putInt(K_ATTEMPTS, (it.getInt(K_ATTEMPTS, 0) - 1).coerceAtLeast(0)).apply() } }
    }

    internal fun succeeded(context: Context) {
        runCatching { context.getSharedPreferences(PREFS, 0).edit().putInt(K_ATTEMPTS, 0).apply() }
    }

    internal fun fail(context: Context, why: String) {
        Log.w(TAG, "Real sky unavailable: $why")
        runCatching { context.getSharedPreferences(PREFS, 0).edit().putLong(K_FAILED, version(context)).putInt(K_ATTEMPTS, 0).apply() }
        android.os.Handler(android.os.Looper.getMainLooper()).post { unusable.intValue = 1 }
    }

    private val skylines = HashMap<String, FloatArray>()

    /**
     * (0.18) The scenery's whole skyline: for equal strips across its picture, the tangent of the angle over the
     * horizon of the highest point of land in each (tools/scenery/skyline.py writes it into land.json as `skyline`).
     * The Sun's path is drawn behind it, so it passes behind a mountain or a tree as the Sun does, and never runs down
     * over the land to the level horizon (until 0.17 it was cut at the level horizon only, and lay over the mountains
     * and trees of the higher sceneries). Null when the scenery has none: the path is then cut at the level horizon.
     */
    fun skyline(context: Context, biome: Biome): FloatArray? = synchronized(skylines) {
        skylines.getOrPut(biome.id) {
            runCatching {
                val meta = org.json.JSONObject(context.assets.open("sky2/land/${biome.id}/land.json").bufferedReader().use { it.readText() })
                val a = meta.optJSONArray("skyline") ?: return@runCatching FloatArray(0)
                FloatArray(a.length()) { a.optDouble(it, 0.0).toFloat() }
            }.getOrElse { FloatArray(0) }
        }.takeIf { it.isNotEmpty() }
    }

    /**
     * The step to draw at: the one that suits this phone and has not proved too slow (0.19: chosen by the real sky
     * itself; Settings chooses only between the levels of graphics, SkyLevels).
     */
    /**
     * (0.37, set only by the debug builds' SKY hook, --es tier) The step to draw at, whatever the phone, for pictures of
     * a phone's own step on an emulator; null in every release build: chosen as always.
     */
    @Volatile var debugTier: Tier? = null

    internal fun tierFor(context: Context, renderer: String): Tier {
        debugTier?.let { return it }
        val p = context.getSharedPreferences(PREFS, 0)
        // (0.21: a step down holds until the app is updated, as automatic's level does; until 0.20 it held for good,
        // so a phone once slow for a while (the first start, a hot afternoon) drew the coarser sky ever after.)
        val saved = if (p.getLong(K_TIER_FOR, -1L) == version(context)) p.getInt(K_TIER, -1) else -1
        if (saved in Tier.entries.indices) return Tier.entries[saved]
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }.totalMem / (1024.0 * 1024 * 1024)
        return guess(renderer, mem)
    }

    /** A first guess from the GPU's name and the phone's memory (GB); the frame timer corrects it. */
    internal fun guess(renderer: String, mem: Double): Tier {
        val r = renderer.lowercase()
        fun num(prefix: String): Int = Regex("$prefix\\s*(?:\\(tm\\)\\s*)?(\\d{3,4})").find(r)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val adreno = num("adreno")
        val mali = Regex("mali-g(\\d{2,3})").find(r)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val xclipse = num("xclipse")
        val immortalis = r.contains("immortalis")
        val top = adreno >= 730 || xclipse >= 920 || immortalis || mali in intArrayOf(710, 715, 720, 725) || r.contains("apple")
        val good = adreno in 640..729 || xclipse in 500..919 || mali in intArrayOf(76, 77, 78, 610, 615, 620) || r.contains("swiftshader") || r.contains("angle")
        val fair = adreno in 610..639 || mali in intArrayOf(52, 57, 68, 72, 310, 510)
        return when {
            top && mem >= 7.0 -> Tier.ULTRA
            top || (good && mem >= 5.5) -> Tier.HIGH
            good || fair -> Tier.MEDIUM
            else -> if (mem >= 7.0) Tier.MEDIUM else Tier.LOW
        }
    }

    /**
     * Frames keep taking too long: draw less. False when already at the lowest step: then, where the graphics are
     * automatic, the home screen goes down to the medium graphics (SkyLevels.lower).
     */
    internal fun stepDown(context: Context, from: Tier): Boolean {
        if (debugTier != null) return false
        if (from == Tier.LOW) { SkyLevels.lower(context, SkyLevel.HIGH); return false }
        val next = Tier.entries[from.ordinal + 1]
        context.getSharedPreferences(PREFS, 0).edit().putInt(K_TIER, next.ordinal).putLong(K_TIER_FOR, version(context)).apply()
        Log.i(TAG, "Pictures take too long at ${from.name}: stepping down to ${next.name}")
        return true
    }
}

/** What the home screen's layout gives the real sky: which scenery, the size of the layer it fills (px), where the
 *  frosted glass under the day's times begins and how it is tinted. */
internal class RealSkySetup(
    val bridge: RealSkyBridge, val biome: Biome, val w: Float, val h: Float, val panelTop: Float, val radius: Float,
    val lightGlass: Boolean, val tint: FloatArray,
    /** The scenery follows the real season of the place (Settings; off unless asked). */
    val seasons: Boolean = false,
    /** The stars stand where they truly are for the place and time (Settings; off unless asked). */
    val trueStars: Boolean = false,
) {
    /** (10 December 2026, the owner's recording) How far the weather is open (0..1): its cards stand on the scene itself,
     *  as Samsung's do, so the glass under the day's times goes down out of the view as it opens. Read at each frame. */
    var weatherOpen: () -> Float = { 0f }
    /** (10 December 2026, the owner's Samsung recording) How far the scene behind the weather's cards is out of focus, 0..1. */
    var weatherBlur: () -> Float = { 0f }
}

/** How the home screen hands the scene of the moment to the renderer behind it. */
internal class RealSkyBridge {
    /** Makes the frame for the current state; replaced whenever the home screen's state changes. */
    val frame = mutableStateOf<(() -> RealSkyFrame?)?>(null)
}

/**
 * The real sky as a layer of the screen: a view the renderer draws into. [frame] is read in a snapshot, so the renderer
 * is told whenever anything it shows has changed, and only then.
 */
@Composable
internal fun RealSkyLayer(modifier: Modifier, hidden: Boolean = false,
                          /** (0.37) Called once, on the main thread, when the scene's first whole picture is on this layer's view. */
                          onPicture: (() -> Unit)? = null, frame: () -> RealSkyFrame?) {
    val context = LocalContext.current
    val engine = remember { RealSky.engine(context) }
    // (0.37) This layer, to the engine: the home screen's and the ringing screen's each draw only on their own view.
    val me = remember { Any() }
    val frameNow = rememberUpdatedState(frame)
    // (Bug hunt, 10 December 2026) [hidden]: something opaque covers the whole sky (the weather map). The engine is told
    // it is out of sight, as on pause, so it stops drawing pictures nobody sees (it went on at the tier's pace under the map).
    val hiddenNow = rememberUpdatedState(hidden)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = true
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    // (Bug hunt, 10 December 2026) attach() sets the engine visible: kept out of sight while hidden.
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        engine.attach(st, w, h, me)
                        if (hiddenNow.value) engine.setVisible(false, me)
                        runCatching { frameNow.value() }.getOrNull()?.let { engine.submit(it, me) }
                    }
                    // (0.36) A new size only: the same texture, and whether the sky is drawn stays the lifecycle's
                    // (LifecycleResumeEffect below). Until 0.35 this attached again, which also set the engine visible: a
                    // size change while the app was paused (a fold, a window resized in the background) drew it unseen.
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = engine.resize(w, h)
                    // False: the engine releases the texture itself, once its render thread has let go of it, so the
                    // main thread never waits for a picture in progress (RealSkyEngine.detach).
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { engine.detach(st); return false }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
        },
    )
    LaunchedEffect(engine) { snapshotFlow { frame() }.collect { f -> if (f != null) engine.submit(f, me) } }
    if (onPicture != null) LaunchedEffect(engine) {
        while (engine.drawnFor !== me) kotlinx.coroutines.delay(32)
        onPicture()
    }
    // (Bug hunt, 10 December 2026) Keyed on [hidden] too: hiding pauses the engine at once (onPauseOrDispose), and showing
    // again draws only while the app is resumed (the effect starts again on the next resume, or at once if resumed).
    LifecycleResumeEffect(engine, hidden) {
        engine.setVisible(!hidden, me)
        onPauseOrDispose { engine.setVisible(false, me) }
    }
}
