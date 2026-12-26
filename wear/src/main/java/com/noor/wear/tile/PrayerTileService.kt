package com.noor.wear.tile

import android.content.Context
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.layout.column
import androidx.wear.protolayout.layout.spacer
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.protolayout.types.LayoutString
import androidx.wear.protolayout.TypeBuilders.StringLayoutConstraint
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.noor.prayer.WatchConfig
import com.noor.wear.Interval
import com.noor.wear.Intervals
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.WearText
import com.noor.wear.localizedFor
import com.noor.wear.ui.MainActivity
import java.time.Instant

/**
 * "Prayer times" tile: the next prayer in gold with a live countdown, and the two after it. Switches at each prayer by
 * itself (one timeline entry per interval, two days ahead).
 */
class PrayerTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            val repo = (application as NoorWearApp).config
            runCatching { repo.refreshLocal() }
            repo.alarmsRight()
            val config = repo.currentOrPull()
            val device = requestParams.deviceConfiguration
            val timeline = TimelineBuilders.Timeline.Builder()
            if (config == null) {
                timeline.addTimelineEntry(entry(setupLayout(this@PrayerTileService, device), null))
            } else {
                val all = Intervals.upcoming(config, Instant.now())
                all.take(14).forEachIndexed { i, iv ->
                    val following = all.drop(i + 1).take(2)
                    timeline.addTimelineEntry(entry(prayerLayout(this@PrayerTileService, device, config, iv, following), iv))
                }
            }
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(timeline.build())
                // Two days of entries are included; this only extends them.
                .setFreshnessIntervalMillis(6 * 60 * 60 * 1000L)
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture { ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).build() }

    private fun entry(root: LayoutElement, iv: Interval?): TimelineBuilders.TimelineEntry =
        TimelineBuilders.TimelineEntry.Builder()
            .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(root).build())
            .apply {
                if (iv != null) setValidity(
                    TimelineBuilders.TimeInterval.Builder().setStartMillis(iv.start.toEpochMilli()).setEndMillis(iv.end.toEpochMilli()).build()
                )
            }
            .build()

    companion object {
        private const val RESOURCES_VERSION = "1"

        internal const val GOLD = 0xFFE3C27E.toInt()
        internal const val ON_GOLD = 0xFF241A08.toInt()
        internal const val INK = 0xFFF7F2E7.toInt()
        internal const val QUIET = 0xFF9A9AA2.toInt()
        internal const val PLATTER = 0xFF1C1C1F.toInt()

        val Scheme = ColorScheme(
            primary = GOLD.argb,
            onPrimary = ON_GOLD.argb,
            primaryContainer = 0xFF3A2E17.toInt().argb,
            onPrimaryContainer = 0xFFF4E2B8.toInt().argb,
            surfaceContainer = PLATTER.argb,
            onSurface = INK.argb,
            onSurfaceVariant = QUIET.argb,
            background = 0xFF000000.toInt().argb,
        )

        /**
         * 0.25: a line of text at an exact size and weight. The tiles' large texts are written this way rather than
         * with the Material type tokens, so the next prayer's time can be as large as the tile allows (and so the
         * test renders show them: the test renderer drops the "display" tokens).
         */
        internal fun label(text: String, sizeSp: Float, color: Int, weight: Int = LayoutElementBuilders.FONT_WEIGHT_MEDIUM, maxLines: Int = 1): LayoutElement =
            LayoutElementBuilders.Text.Builder().setText(text).setMaxLines(maxLines)
                .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
                .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(sizeSp)).setWeight(weight).setColor(ColorBuilders.argb(color)).build())
                .build()

        /**
         * (Polish hunt, 16 December 2026) True where [p]'s time at [hour] needs no AM/PM, the prayer saying it (as the
         * phone's notification has done since 0.31): Fajr and Shuruq in the morning, Dhuhr either side of noon, Asr,
         * Maghrib and Isha in the afternoon or evening. An Isha after midnight, a Fajr at 12-something: kept.
         */
        internal fun impliedBy(p: com.noor.prayer.Prayer, hour: Int): Boolean = when (p) {
            com.noor.prayer.Prayer.FAJR, com.noor.prayer.Prayer.SHURUQ -> hour in 1..11
            com.noor.prayer.Prayer.DHUHR -> true
            else -> hour >= 12
        }

        /**
         * (Polish hunt, 16 December 2026) The next prayer's time where the script's lines are tall (Arabic, Urdu): the
         * digits ([digits]) at [sizeSp], its "ص"/"صبح" ([whole] after them) smaller, as the phone writes it. Written whole
         * at [sizeSp], its letters (any Arabic-script letter: the script's line is taller than Latin's) made the line so
         * high that the two prayers after it fell off the tile (Urdu since its "AM" became "صبح"; Arabic before): where the
         * prayer says it ([impliedBy]) the time is the digits alone. A 24-hour time is the digits alone.
         */
        internal fun timeLabel(whole: String, digits: String, sizeSp: Float, color: Int): LayoutElement {
            val period = whole.removePrefix(digits).takeIf { whole.startsWith(digits) && it.isNotBlank() }
                ?: return label(whole, sizeSp, color, LayoutElementBuilders.FONT_WEIGHT_BOLD)
            fun span(t: String, size: Float, weight: Int) = LayoutElementBuilders.SpanText.Builder().setText(t)
                .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(size)).setWeight(weight).setColor(ColorBuilders.argb(color)).build())
                .build()
            return LayoutElementBuilders.Spannable.Builder().setMaxLines(1).setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
                .addSpan(span(digits, sizeSp, LayoutElementBuilders.FONT_WEIGHT_BOLD))
                .addSpan(span(period, sizeSp * 0.55f, LayoutElementBuilders.FONT_WEIGHT_MEDIUM))
                .build()
        }

        /**
         * Whether the prayer tile's lines are tall (see [prayerLayout]): Arabic script, Arabic-Indic digits, and (polish
         * hunt, 16 December 2026, seen on a 454 px round Wear OS emulator) Bengali, whose letters stand as high and reach
         * as low: "5:34 ভোর" at full size pushed the line of the next two prayers off the foot of the tile.
         */
        internal fun tallLines(tag: String, arabicDigits: Boolean): Boolean = tag in setOf("ar", "ur", "fa", "bn") || arabicDigits

        private fun openApp(context: Context) = clickable(
            ActionBuilders.LaunchAction.Builder()
                .setAndroidActivity(
                    ActionBuilders.AndroidActivity.Builder()
                        .setPackageName(context.packageName)
                        .setClassName(MainActivity::class.java.name)
                        // (Bug hunt, 11 December 2026) "All times": the home screen, not the page the app was left on.
                        .addKeyToExtraMapping(MainActivity.EXTRA_DEST, ActionBuilders.AndroidStringExtra.Builder().setValue(com.noor.wear.ui.Dest.HOME).build())
                        .build()
                )
                .build()
        )

        private fun scope(context: Context, device: DeviceParameters, layout: MaterialScope.() -> LayoutElement) =
            materialScope(context, device, allowDynamicTheme = false, defaultColorScheme = Scheme, layout = layout)

        fun prayerLayout(base: Context, device: DeviceParameters, config: WatchConfig, iv: Interval, following: List<Interval>): LayoutElement {
            val context = base.localizedFor(config)
            val t = WearText(config)
            val zone = config.zone
            // 0.25: the prayer in gold, its time very large, the countdown under it, the two after it quiet.
            val small = device.screenWidthDp < 210
            // (Bug hunt, 11 December 2026, on a 454 px round emulator) Arabic script's lines are taller than Latin's, and so
            // are Arabic-Indic digits: in Arabic the countdown and the two prayers after it fell off the tile, and in
            // Indonesian with Arabic-Indic digits the two prayers did. Then the name and the time a little smaller, and (seen
            // on that emulator: the prayers' line was squeezed to 2 px, the script's tall lines filling the column) the
            // countdown line left out where it can only say "Next" ([countdown]: no live count in those digits), so
            // the two prayers after it show.
            val tall = tallLines(t.lang.tag, config.arabicDigits)
            val liveCount = !config.arabicDigits && watchWritesWesternDigits()
            // 0.37: every line whole ([TileFit]): each at its own size where all fit, else all a little smaller, so that the
            // next two prayers are never pushed under the button (the largest text) or cut (a long French pair of names).
            val fit = TileFit(context, device)
            val bold = LayoutElementBuilders.FONT_WEIGHT_BOLD
            val name = t.name(iv.next); val nameSp = if (small) (if (tall) 16f else 18f) else (if (tall) 19f else 25f)
            val time = if (tall && impliedBy(iv.next.prayer, iv.end.atZone(zone).hour)) t.timeShort(iv.end, zone) else t.time(iv.end, zone)
            val timeSp = if (tall) (if (small) 23f else 28f) else (if (small) 29f else 40f)
            val afterSp = if (small) 12f else 13f
            val after = following.map { t.shortName(it.next) + " " + t.timeShort(it.end, zone) }
            fun nameDp(q: Float) = fit.line(name, nameSp, fit.middle, 12f, bold, q)
            fun timeDp(q: Float) = fit.line(time, timeSp, fit.middle, 16f, bold, q)
            // (Its own wide gaps if they fit, narrow ones if not.)
            fun afterLine(q: Float): Pair<String, Float> = after.joinToString("  ·  ").let { s ->
                if (fit.width(s, fit.line(s, afterSp, 10_000f, 11f, q = q)) <= fit.middle) s to fit.line(s, afterSp, 10_000f, 11f, q = q)
                else after.joinToString(" · ").let { n -> n to fit.line(n, afterSp, fit.middle, 10f, q = q) }
            }
            val gap = if (tall) 0f else if (small) 1f else 4f
            val countLine = if (small) 18f else 20f
            val place = t.placeWithFlag(config)
            val q = fit.share(fit.room(place, fit.dp(13f), LayoutElementBuilders.FONT_WEIGHT_MEDIUM)) { q ->
                fit.height(name, nameDp(q), bold) + fit.height(time, timeDp(q), bold) + gap + afterLine(q).let { (s, dp) -> fit.height(s, dp) } +
                    (if (tall && !liveCount) 0f else if (q == 1f) fit.dp(countLine) else countLine)
            }
            return scope(context, device) {
                primaryLayout(
                    titleSlot = { label(place, 13f, QUIET) },
                    mainSlot = {
                        column(*listOfNotNull(
                            label(name, fit.size(nameSp, nameDp(q)), GOLD, bold),
                            if (tall) timeLabel(time, t.timeShort(iv.end, zone), fit.size(timeSp, timeDp(q)), INK)
                            else label(time, fit.size(timeSp, timeDp(q)), INK, bold),
                            if (tall && !liveCount) null
                            else text(countdown(context, t, config, iv), typography = if (small) Typography.TITLE_SMALL else Typography.TITLE_MEDIUM, color = colorScheme.primary, scalable = q == 1f),
                            // (Polish hunt, 16 December 2026) No gap in tall lines: the tails of ق, ع and ہ in the line below
                            // were cut by the foot of the tile's middle (Arabic and Urdu, 454 px round emulator).
                            spacer(height = dp(gap)),
                            afterLine(q).let { (s, dp) -> label(s, fit.size(afterSp, dp), QUIET, maxLines = 2) },
                        ).toTypedArray())
                    },
                    bottomSlot = {
                        val all = context.getString(R.string.tile_all_times)
                        textEdgeButton(onClick = openApp(context)) { fit.button(all, 15f).let { (sp, lines) -> label(all, sp, ON_GOLD, bold, lines) } }
                    },
                    // (26 December 2026) A touch on the large time does what the button does, as on the weather's tile. It did nothing.
                    onClick = openApp(context),
                )
            }
        }

        /**
         * "in 1 h 23 min", kept current by the watch itself every minute (a dynamic expression), so the tile never
         * shows a stale countdown. Rounded up like the app. With Arabic-Indic digits chosen, the watch's renderer
         * would format numbers its own way, so the line then says only "Next" in the chosen language.
         * 0.35 (bug hunt): likewise with Western digits chosen on a watch whose own language writes other digits (Arabic,
         * Bengali, Urdu, Persian...): the renderer formats a live number in the watch's language, so the line would have
         * read "in ٢ h ٣ min" ([western], the watch's language's digits).
         */
        internal fun countdown(context: Context, t: WearText, config: WatchConfig, iv: Interval, western: Boolean = watchWritesWesternDigits()): LayoutString {
            val fallback = context.getString(R.string.next)
            if (config.arabicDigits || !western) return LayoutString(fallback)
            val until = DynamicInstant.platformTimeWithSecondsPrecision().durationUntil(DynamicInstant.withSecondsPrecision(iv.end))
            val minutes = until.toIntSeconds().plus(59).div(60)
            val h = minutes.div(60); val m = minutes.rem(60)
            val w = t.other
            if (w != null) {
                // (0.34) Another language: its own frame round the numbers ("1 sa 23 dk sonra"), in its own order, from its
                // words' templates cut at the numbers' places. (Western digits only, as above.)
                fun pieces(text: String): DynamicString {
                    var out: DynamicString? = null
                    fun add(d: DynamicString) { out = out?.concat(d) ?: d }
                    val b = StringBuilder()
                    for (ch in text) when (ch) {
                        '\u0001', '\u0002' -> { if (b.isNotEmpty()) add(DynamicString.constant(b.toString())); b.clear(); add(if (ch == '\u0001') h.format() else m.format()) }
                        else -> b.append(ch)
                    }
                    if (b.isNotEmpty()) add(DynamicString.constant(b.toString()))
                    return out ?: DynamicString.constant("")
                }
                val longest = w.inTime(w.hoursMinutes("88", "88"))
                val dyn = DynamicString.onCondition(minutes.lt(1)).use(DynamicString.constant(context.getString(R.string.now)))
                    .elseUse(DynamicString.onCondition(h.gt(0).and(m.eq(0))).use(pieces(w.inTime(w.hours("\u0001"))))   // "2 sa sonra", not "2 sa 0 dk"
                    .elseUse(DynamicString.onCondition(h.gt(0)).use(pieces(w.inTime(w.hoursMinutes("\u0001", "\u0002")))).elseUse(pieces(w.inTime(w.minutes("\u0002"))))))
                return LayoutString(fallback, dyn, StringLayoutConstraint.Builder(longest).build())
            }
            val (hu, mu, pre) = if (t.arabic) Triple(" س ", " د", "بعد ") else Triple(" h ", " min", "in ")
            val withHours = DynamicString.constant(pre).concat(h.format()).concat(DynamicString.constant(hu)).concat(m.format()).concat(DynamicString.constant(mu))
            val onlyMinutes = DynamicString.constant(pre).concat(m.format()).concat(DynamicString.constant(mu))
            // (16 December 2026) A whole hour: "in 2 h", "بعد 2 س", not "in 2 h 0 min".
            val onlyHours = DynamicString.constant(pre).concat(h.format()).concat(DynamicString.constant(hu.trimEnd()))
            // Past the time (the tile not yet switched to the next entry): "Now", never a negative countdown.
            val dynamic = DynamicString.onCondition(minutes.lt(1)).use(DynamicString.constant(context.getString(R.string.now)))
                .elseUse(DynamicString.onCondition(h.gt(0).and(m.eq(0))).use(onlyHours)
                    .elseUse(DynamicString.onCondition(h.gt(0)).use(withHours).elseUse(onlyMinutes)))
            return LayoutString(fallback, dynamic, StringLayoutConstraint.Builder(pre + "88" + hu + "88" + mu).build())
        }

        /**
         * Whether the watch's own language ([locale]: the system's, which the tile renderer formats live numbers in, not
         * the app's) writes numbers in Western digits.
         */
        internal fun watchWritesWesternDigits(locale: java.util.Locale = android.content.res.Resources.getSystem().configuration.locales[0]): Boolean =
            runCatching { android.icu.text.DecimalFormatSymbols.getInstance(locale).zeroDigit == '0' }.getOrDefault(true)

        fun setupLayout(context: Context, device: DeviceParameters): LayoutElement = scope(context, device) {
            primaryLayout(
                titleSlot = { label(context.getString(R.string.app_name), 14f, GOLD, LayoutElementBuilders.FONT_WEIGHT_BOLD) },
                mainSlot = {
                    text(context.getString(R.string.setup_title).layoutString, typography = Typography.TITLE_MEDIUM, maxLines = 3)
                },
                bottomSlot = {
                    textEdgeButton(onClick = openApp(context)) { label(context.getString(R.string.open), 15f, ON_GOLD, LayoutElementBuilders.FONT_WEIGHT_BOLD) }
                },
                onClick = openApp(context),
            )
        }
    }
}
