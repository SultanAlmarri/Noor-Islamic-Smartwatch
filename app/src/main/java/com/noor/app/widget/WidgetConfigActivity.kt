package com.noor.app.widget

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.rememberSun
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.editor.WidgetEditor
import kotlinx.coroutines.launch

/**
 * A widget's settings (0.23; 0.24 every part of it can be chosen; 0.33 redesigned: [WidgetEditor]): opened by the home
 * screen when the widget is placed (before Android 12) or from its menu (long press, Settings; Android 12 and later),
 * and from Minhad's Settings → Widgets. At the top, the widget itself, always in view, redrawn as each option changes
 * and touchable; under it, four tabs. Each change is kept at once for this widget and the home screen updated, so
 * there is nothing to save: Done and the phone's Back both simply leave, and Undo takes back what was changed on this
 * visit. With no widget id the page edits the defaults for new widgets of the kind.
 *
 * Leaving never takes the widget away (the result is OK from the start): before Android 12, where this page opens as
 * the widget is placed, Back leaves the widget placed with its defaults, exactly as Android 12 and later place it
 * without opening the page at all. So a cancelled visit leaves a whole, working widget, never an empty one.
 */
class WidgetConfigActivity : AppCompatActivity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    /** (25 December 2026) The widget added from this page, once Android has said that it is on the home screen: the page is its own from then on. */
    private var added = AppWidgetManager.INVALID_APPWIDGET_ID
    private var placedWord: BroadcastReceiver? = null
    /** The size the page shows the widget at. */
    internal var shownSize: Pair<Int, Int> = 0 to 0
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        // (25 December 2026) See-through, with no plate of Android's own under the buttons, whatever the phone's theme; the
        // icons' colour is the page's (below). Bare, both followed the phone: with Minhad dark on a phone in light the clock
        // was black on black, and a light plate stood under the page.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // (Polish hunt, 16 December 2026) Upright on a phone, as the app ([com.noor.app.orientationFor]); this page is rebuilt
        // at a change of size, so a foldable opened or closed asks again here.
        requestedOrientation = com.noor.app.orientationFor(resources.configuration.smallestScreenWidthDp)
        added = savedInstanceState?.getInt(STATE_ADDED, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        id = added.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            ?: intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // The widget is placed whatever the page's end (its defaults are good): leaving it never takes the widget away.
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val manager = AppWidgetManager.getInstance(this)
        val provider = runCatching { manager.getAppWidgetInfo(id)?.provider?.className }.getOrNull()
        val defaultsFor = intent?.getStringExtra(EXTRA_DEFAULTS_KIND)?.let { n -> WidgetKind.entries.firstOrNull { it.name == n } }
        val kind = WidgetKind.ofClassName(provider) ?: defaultsFor ?: run { finish(); return }
        val editingDefaults = provider == null
        if (editingDefaults) hearPlaced(kind)
        val container = (application as NoorApplication).container
        val size = if (editingDefaults) kind.previewDp else Widgets.sizeDp(manager, id, kind)
        shownSize = size
        // (0.27) A placed widget shows the layout it has (one not yet settled: the one for its size).
        val saved = if (editingDefaults) null else Widgets.withLayout(this, manager, id, kind, WidgetOptionsStore.load(this, id, kind))
        val start = saved?.let { o -> if (o.layout in kind.layouts) o else o.copy(layout = WidgetRender.autoLayout(kind, size.first, size.second), layoutBy = LayoutBy.RULE) }
            ?: WidgetOptionsStore.defaults(this, kind)
        // (0.35 bug hunt C7) A widget whose home screen has not said its size yet (before Android 12 this page opens as it
        // is placed, and some launchers report the size only after): the shape shown is a guess from the kind's usual
        // size, and is not kept unless chosen; the widget settles its own from its real size at its first update. Until
        // 0.34 the first change of anything kept the guess for good (a 2×2 Today could stay "Columns" for ever).
        val guessed = saved != null && saved.layout !in kind.layouts && Widgets.reportedSize(manager, id) == null
        // (0.33) A widget just placed is drawn at once, with what it has: before Android 12 the home screen does not
        // update a widget whose settings page it opens (that is the page's work), so one left by Back before any change
        // stood empty until the next minute's update.
        if (!editingDefaults && savedInstanceState == null) Widgets.refreshAsync(this)
        // (25 December 2026) The place's name in the widget's own language, asked for where there is none yet as the language
        // is chosen, as when the app's own is ([com.noor.app.data.LocationRepository.nameIn]).
        var named = start.language
        val then = WidgetOptionsStore.putBack.value
        setContent {
            val settings by container.settings.settings.collectAsState(initial = null)
            val s = settings ?: AppSettings()
            // (26 December 2026) What a full phone did not take is put back: this page, still open, is made again on what stands.
            val back by WidgetOptionsStore.putBack.collectAsState()
            NoorTheme(s.theme, rememberSun(s)) {
                val dark = NoorTheme.colors.isDark
                SideEffect {
                    val bars = WindowCompat.getInsetsController(window, window.decorView)
                    bars.isAppearanceLightStatusBars = !dark
                    bars.isAppearanceLightNavigationBars = !dark
                }
                NoorBackground {
                    if (settings != null) key(back) { WidgetEditor(kind, remember { if (back == then) start else standing(id, kind, editingDefaults, start) }, size,
                        onChange = { o ->
                            if (o.language != named) {
                                named = o.language
                                o.language.language?.lang?.let { l -> container.scope.launch { runCatching { container.location.nameIn(l) } } }
                            }
                            if (editingDefaults) WidgetOptionsStore.saveDefaults(this@WidgetConfigActivity, kind, o)
                            // (Bug hunt, 10 December 2026) Not for a widget removed while this page was open: its options
                            // were written back after Android had them cleared, and stayed for good.
                            else if (runCatching { manager.getAppWidgetInfo(id) }.getOrNull() == null) Unit
                            else WidgetOptionsStore.save(this@WidgetConfigActivity, id,
                                if (guessed && o.layoutBy != LayoutBy.USER && o.layout == start.layout && Widgets.reportedSize(manager, id) == null) o.copy(layout = WidgetLayout.AUTO, layoutBy = LayoutBy.UNSAID) else o)
                            Widgets.refreshAsync(this@WidgetConfigActivity)
                        },
                        onDone = { finish() },
                        onApplyAll = if (editingDefaults) null else { o -> applyToAll(this@WidgetConfigActivity, o) },
                        own = !editingDefaults,
                        onAdd = if (editingDefaults) pinner(this@WidgetConfigActivity, kind) else null,
                        added = !editingDefaults && added == id,
                    ) }
                }
            }
        }
    }

    /**
     * (25 December 2026) Waits for Android's word that the widget asked for ([pinner]) is placed. Until then nothing said that
     * it was, and the page went on editing the defaults, which a widget once drawn no longer follows: a colour chosen after
     * "Add to home screen" reached nothing there. Now the page is made again as that widget's own. Without the word (the
     * person said no; a home screen that sends none, or no id) the page stays as it is.
     */
    private fun hearPlaced(kind: WidgetKind) {
        val word = object : BroadcastReceiver() {
            override fun onReceive(context: Context, i: Intent) {
                val new = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val provider = runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(new)?.provider?.className }.getOrNull()
                if (isFinishing || WidgetKind.ofClassName(provider) != kind) return
                added = new
                recreate()
            }
        }
        ContextCompat.registerReceiver(this, word, IntentFilter(ACTION_PLACED), ContextCompat.RECEIVER_NOT_EXPORTED)
        placedWord = word
    }

    /** The home screen may say a new widget's size only once it shows it: seen again, the page takes the size it has there. */
    override fun onResume() {
        super.onResume()
        if (added == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val now = Widgets.reportedSize(AppWidgetManager.getInstance(this), added) ?: return
        if (now != shownSize) recreate()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt(STATE_ADDED, added) }

    /** (25 December 2026) The page left: what was chosen and could not be saved is said ([WidgetOptionsStore.written]). */
    override fun onStop() {
        super.onStop()
        val container = (application as NoorApplication).container
        container.scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (WidgetOptionsStore.written(application)) return@launch
            Widgets.refreshAsync(application)
            container.settings.sayNotSaved()
        }
    }

    /** The options as they stand now, in the arrangement the page opened with where they have none of their own. */
    private fun standing(id: Int, kind: WidgetKind, defaults: Boolean, start: WidgetOptions): WidgetOptions =
        if (defaults) WidgetOptionsStore.defaults(this, kind)
        else WidgetOptionsStore.load(this, id, kind).let { o -> if (o.layout in kind.layouts) o else o.copy(layout = start.layout, layoutBy = start.layoutBy) }

    override fun onDestroy() { placedWord?.let { unregisterReceiver(it) }; placedWord = null; super.onDestroy() }

    companion object {
        private const val STATE_ADDED = "added"

        /** Opens the page for the defaults of new widgets of a kind (its name), with no widget id. */
        const val EXTRA_DEFAULTS_KIND = "com.noor.app.widget.DEFAULTS_KIND"

        /** Android's word that the widget asked for is on the home screen, with its id ([pinner]). */
        internal const val ACTION_PLACED = "com.noor.app.widget.PLACED"

        /**
         * These options for every Minhad widget on the home screen, and as the defaults for new ones; (0.27) each keeps
         * its own layout (an arrangement belongs to its kind and its place on the screen, not to a look).
         */
        fun applyToAll(context: Context, o: WidgetOptions) {
            val manager = AppWidgetManager.getInstance(context)
            for (k in WidgetKind.entries) {
                val ids = runCatching { manager.getAppWidgetIds(android.content.ComponentName(context, k.provider)) }.getOrNull() ?: IntArray(0)
                for (i in ids) WidgetOptionsStore.save(context, i, WidgetOptionsStore.load(context, i, k).let { own -> o.copy(layout = own.layout, layoutBy = own.layoutBy) })
                WidgetOptionsStore.saveDefaults(context, k, WidgetOptionsStore.defaults(context, k).let { own -> o.copy(layout = own.layout, layoutBy = own.layoutBy) })
            }
            Widgets.refreshAsync(context)
        }

        /** (0.27) Asks the home screen to place a widget of [kind] (with the defaults just chosen), where it can; else null. Placed: [ACTION_PLACED]. */
        fun pinner(context: Context, kind: WidgetKind): (() -> Unit)? {
            if (android.os.Build.VERSION.SDK_INT < 26) return null
            val manager = AppWidgetManager.getInstance(context)
            if (!runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)) return null
            return {
                // Android adds the new widget's id to the word, so the word must be open to that.
                val open = if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val word = PendingIntent.getBroadcast(context, 0, Intent(ACTION_PLACED).setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or open)
                runCatching { manager.requestPinAppWidget(android.content.ComponentName(context, kind.provider), null, word) }
            }
        }
    }
}

/**
 * (0.27) The size the page shows the widget at: a placed widget's own ([own]), or (the defaults for new widgets) the
 * base size of the layout chosen, as a new widget of it is placed.
 */
internal fun previewSize(kind: WidgetKind, o: WidgetOptions, own: Pair<Int, Int>?): Pair<Int, Int> {
    if (own != null) return own
    val l = o.layout.takeIf { it in kind.layouts } ?: kind.layouts.first()
    return l.baseW to l.baseH
}

/**
 * (0.32) The facts of a widget before it is first drawn (a moment after the page opens): its layout as it will be,
 * 12 hours, every text size; corrected as soon as the widget is drawn.
 */
internal fun provisionalFacts(kind: WidgetKind, o: WidgetOptions, size: Pair<Int, Int>) = WidgetFacts(
    layout = o.layout.takeIf { it in kind.layouts } ?: WidgetRender.autoLayout(kind, size.first, size.second),
    h12 = o.timeFormat != TimeChoice.H24, appElapsed = true, wheel = android.os.Build.VERSION.SDK_INT >= 31, minOpacity = 20,
    textMin = 80, textMax = 130, datesCut = false, markAccent = true, backAccent = true, accentShown = true)

/** Twelve colours to choose from, and one's own (hue, saturation, brightness). */
internal val SWATCHES = listOf(0xFF2F7FD8, 0xFF1C4E8C, 0xFF0B1430, 0xFF3A4F9A, 0xFF6A4C9C, 0xFF8A6AA0, 0xFFE0896A, 0xFFB5523B,
    0xFF2E7D5B, 0xFF14524A, 0xFF1C1C1E, 0xFFF2F2F7).map { it.toInt() }

/**
 * The context to apply a widget's views in, here in the app (0.27): the application's, whose inflater makes the
 * platform's own views. A page's own context would not do: an AppCompatActivity's inflater makes AppCompat's
 * ImageView, whose setImageBitmap RemoteViews refuses ("can't use method with RemoteViews"), so 0.24 to 0.26 showed no
 * preview on the phone and Settings → Widgets a generic sign for each widget (WidgetPreviewDrawTest).
 */
internal fun plain(context: Context): Context = context.applicationContext

/** [views] applied (as a home screen would: [plain]), laid out at [sizeDp] and drawn into a picture. */
internal fun draw(context: Context, views: RemoteViews, sizeDp: Pair<Int, Int>): android.graphics.Bitmap {
    val app = plain(context)
    val d = app.resources.displayMetrics.density
    val w = (sizeDp.first * d).toInt(); val h = (sizeDp.second * d).toInt()
    val frame = FrameLayout(app)
    frame.addView(views.apply(app, frame), FrameLayout.LayoutParams(w, h))
    frame.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
    frame.layout(0, 0, w, h)
    return android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { frame.draw(android.graphics.Canvas(it)) }
}

