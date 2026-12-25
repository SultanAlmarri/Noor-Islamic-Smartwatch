package com.noor.app.ui.support

import android.app.Activity
import android.app.Application
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.support.Support
import com.noor.app.support.SupportProduct
import com.noor.app.support.SupportTiers
import com.noor.app.support.SupportUi
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.IconTile
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.theme.tight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The Support page's store and logic, for as long as the page is open: the store is connected when the page opens and
 * let go when it closes ([onCleared]); nothing of it exists otherwise.
 */
class SupportViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Support.storeFor(app)
    private val book = Support.book(app)
    private val machine = com.noor.app.support.SupportMachine(store, book)
    val ui = machine.ui
    /** The digits chosen in Minhad: the prices are written in them. */
    val numerals = (app as NoorApplication).container.settings.settings.map { it.numerals }
    /**
     * (0.35 bug hunt) Whether this build was installed by Google Play (found off the main thread). One that was not (the
     * owner's own test builds, from GitHub) cannot be paid for through Play: the page said "Support needs the internet
     * and Google Play" with a "Try again" that could never work, on a phone that was online.
     */
    val playBuild = kotlinx.coroutines.flow.MutableStateFlow(true)

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { playBuild.value = Support.fromStore(app) }
        viewModelScope.launch {
            // The page has been opened: the person knows it is there, and the card has done its work.
            runCatching { Support.recordNow = book.update { it.copy(pageOpened = true, cardClosed = it.cardClosed || it.cardShownDay != 0L) } }
            machine.run()
        }
    }

    fun buy(activity: Activity, product: SupportProduct) { viewModelScope.launch { machine.buy(activity, product) } }
    fun retry() { viewModelScope.launch { machine.load() } }
    fun resumed() { viewModelScope.launch { machine.resumed() } }

    override fun onCleared() { store.close() }
}

/**
 * (0.34) Settings → Support Minhad. The owner, 30 November 2026: "the process of donation should be extremely easy ...
 * very quick and easy ... I want the design to be very good, Apple-like." One page on the sky of the moment: a sign,
 * four plain words, one sentence, and the amounts in the person's own money as the store gives them. One touch on an
 * amount opens the store's own sheet, where they pay with whatever their account already has. Nothing else to do.
 */
@Composable
fun SupportScreen(contentPadding: PaddingValues, onBack: () -> Unit, vm: SupportViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val numerals by vm.numerals.collectAsStateWithLifecycle(Numerals.WESTERN)
    val playBuild by vm.playBuild.collectAsStateWithLifecycle()
    val activity = androidx.activity.compose.LocalActivity.current
    // (The store's sheet is a screen of its own: when it goes, the page is in front again.)
    LifecycleResumeEffect(Unit) { vm.resumed(); onPauseOrDispose { } }
    SupportPage(ui, numerals, contentPadding, onBack, onBuy = { p -> activity?.let { vm.buy(it, p) } }, onRetry = vm::retry, playBuild = playBuild)
}

/**
 * The page itself, from its state alone (so that every state can be drawn in a test). [momentAt]: for renders, the
 * thank-you moment held at a point of its course (0..1).
 */
@Composable
fun SupportPage(
    ui: SupportUi, numerals: Numerals, contentPadding: PaddingValues, onBack: () -> Unit,
    onBuy: (SupportProduct) -> Unit, onRetry: () -> Unit, momentAt: Float? = null,
    /** False: this build was not installed by Google Play (the page then says where support can be given). */
    playBuild: Boolean = true,
) {
    val motion = LocalAmbientMotion.current
    val view = LocalView.current

    // The thank-you moment: once for each time support has just been given (not again when the page is rebuilt).
    var seen by rememberSaveable { mutableIntStateOf(0) }
    val moment = remember { Animatable(momentAt ?: 1f) }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(ui.thanks) {
        if (ui.thanks > seen) {
            seen = ui.thanks
            // A confirming tap under the finger, with animations on or off.
            com.noor.app.ui.components.Haptics.play(view, com.noor.app.ui.components.Feel.CONFIRM)
            if (motion && momentAt == null) {
                moment.snapTo(0f)
                launch { pulse.animateTo(1.16f, spring(dampingRatio = 0.9f, stiffness = 900f)); pulse.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 260f)) }
                moment.animateTo(1f, tween(SupportMoment.MS, easing = androidx.compose.animation.core.LinearEasing))
            }
        }
    }

    // What is on the page arrives in the order it is read: the sign, the words, the amounts (each a spring; none when
    // animations are off).
    val arrive = remember { List(4) { Animatable(if (motion && momentAt == null) 0f else 1f) } }
    LaunchedEffect(Unit) {
        arrive.forEachIndexed { i, a -> if (a.value < 1f) launch { delay(i * 70L); a.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 170f)) } }
    }
    val rise = with(LocalDensity.current) { 14.dp.toPx() }
    fun Modifier.arrives(i: Int) = graphicsLayer { val t = arrive[i].value; alpha = t.coerceIn(0f, 1f); translationY = (1f - t) * rise }

    val thanked = ui.thanks > 0 || ui.supporter
    androidx.compose.runtime.SideEffect { SupportProbe.pageCompositions++ }
    NoorPage(stringResource(R.string.support_title), contentPadding, onBack = onBack, spacing = 28.dp) {
        // (Room over the sign: the light of the thank-you moment goes out from it and must stay clear of the bar's title.
        // On a short screen the sign is smaller and closer, so the first amounts are in sight without scrolling.)
        val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 640
        Column(Modifier.fillMaxWidth().padding(top = if (short) 14.dp else 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SupportHeart(lit = thanked, moment = { moment.value }, pulse = { pulse.value }, modifier = Modifier.arrives(0), side = if (short) 68.dp else 88.dp)
            Spacer(Modifier.height(if (short) 14.dp else 20.dp))
            AnimatedContent(thanked, Modifier.arrives(1), label = "supportWords",
                transitionSpec = { fadeIn(tween(if (motion) 420 else 0, delayMillis = if (motion) 120 else 0)) togetherWith fadeOut(tween(if (motion) 160 else 0)) }) { said ->
                // (The thanks are said to TalkBack when they come.)
                Words(stringResource(if (said) R.string.support_thanks_title else R.string.support_headline),
                    stringResource(if (said) R.string.support_thanks_body else R.string.support_body),
                    if (said) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            }
        }

        Column(Modifier.arrives(2), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ui.pending) Notice(Icons.Rounded.Schedule, stringResource(R.string.support_pending))
            // (Polish hunt, 15 December 2026) A copy not installed by Google Play says so at once: it showed six grey
            // placeholders for up to 15 s (the store's wait) before saying that it cannot take a payment.
            when (if (!playBuild && ui.phase == SupportUi.Phase.LOADING) SupportUi.Phase.UNAVAILABLE else ui.phase) {
                SupportUi.Phase.UNAVAILABLE -> Unavailable(onRetry, playBuild)
                else -> {
                    if (thanked && ui.phase == SupportUi.Phase.READY) Text(stringResource(R.string.support_again), style = FootnoteStyle, color = SupportInk.quiet(NoorTheme.colors),
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
                    Amounts(ui, numerals, onBuy)
                }
            }
            // One calm line, said to TalkBack when it appears; nothing in red.
            if (ui.failed) Text(stringResource(R.string.support_failed), style = MaterialTheme.typography.bodyMedium, color = SupportInk.sentence(NoorTheme.colors),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }

        if (ui.phase != SupportUi.Phase.UNAVAILABLE) Text(stringResource(R.string.support_note), style = FootnoteStyle.copy(lineBreak = Balanced), color = SupportInk.quiet(NoorTheme.colors), textAlign = TextAlign.Center,
            modifier = Modifier.arrives(3).fillMaxWidth().padding(horizontal = 12.dp))
    }
}

/** The page's few words: what it is in a line, and one sentence. Centred, a readable width. */
@Composable
private fun Words(headline: String, body: String, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val arabic = headline.any { it in '؀'..'ۿ' || it in '\u0980'..'\u09FF' } // (0.34: Bengali's stacked letters too)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(headline, color = c.textPrimary, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp * limitedGrowth(1.3f), lineHeight = 38.sp * limitedGrowth(1.3f), fontWeight = FontWeight.Bold,
                lineBreak = Balanced).tight(headline, (-0.5).sp),
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(10.dp))
        Text(body, color = SupportInk.sentence(c), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = if (arabic) 28.sp else 24.sp, lineBreak = Balanced),
            modifier = Modifier.widthIn(max = 340.dp).padding(horizontal = 8.dp))
    }
}

/**
 * The amounts: large, calm panes of glass with the store's own price on each and nothing else. Two side by side (three
 * on a wide screen); one under another when a price would not fit whole (large text, a narrow phone). The second
 * smallest wears a gold edge, quietly. While the store's sheet is open the others stand back.
 */
@Composable
private fun Amounts(ui: SupportUi, numerals: Numerals, onBuy: (SupportProduct) -> Unit) {
    val loading = ui.phase == SupportUi.Phase.LOADING
    val c = NoorTheme.colors
    val prices = ui.products.map { SupportPrice.shown(it.price, numerals) }
    val style = MaterialTheme.typography.titleLarge.merge(Tabular).copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
    // The figure is what is read; the money's name beside it is said more quietly (six "AED"s in a grid were noise).
    val quiet = remember(c) { androidx.compose.ui.text.SpanStyle(color = c.textSecondary, fontWeight = FontWeight.Normal, fontSize = 15.sp) }
    val written = remember(prices, quiet) { prices.map { SupportPrice.written(it, quiet) } }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = remember(written, style, density) { written.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0 }
    val loadingLabel = stringResource(R.string.support_loading)
    BoxWithConstraints(Modifier.fillMaxWidth().then(if (loading) Modifier.clearAndSetSemantics { contentDescription = loadingLabel } else Modifier)) {
        val gap = 12.dp
        val need = with(density) { widest.toDp() } + TilePad * 2
        fun fits(n: Int) = (maxWidth - gap * (n - 1)) / n >= need
        val columns = when { maxWidth >= 520.dp && fits(3) -> 3; fits(2) -> 2; else -> 1 }
        val count = if (loading) SupportTiers.COUNT else ui.products.size
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in 0 until (count + columns - 1) / columns) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (col in 0 until columns) {
                        val i = row * columns + col
                        if (i >= count) { Spacer(Modifier.weight(1f)); continue }
                        if (loading) Tile(Modifier.weight(1f), suggested = false, look = TileLook.WAITING, onClick = null) { Skeleton() }
                        else {
                            val p = ui.products[i]
                            val label = stringResource(R.string.support_give, prices[i])
                            Tile(Modifier.weight(1f).semantics { contentDescription = label }, suggested = p.id == SupportTiers.SUGGESTED,
                                look = when (ui.buying) { null -> TileLook.OPEN; p.id -> TileLook.CHOSEN; else -> TileLook.BACK },
                                onClick = { onBuy(p) }) {
                                Text(written[i], style = style, maxLines = 1, softWrap = false,
                                    // (The pane says "Give AED 18.99" itself; the tag is for the layout tests.)
                                    modifier = Modifier.clearAndSetSemantics { testTag = PRICE_TAG })
                            }
                        }
                    }
                }
            }
        }
    }
}

private val TilePad = 14.dp
/** Lines of centred text of even length: never one word alone on the last line. */
private val Balanced = androidx.compose.ui.text.style.LineBreak.Heading
internal const val PRICE_TAG = "supportPrice"
private enum class TileLook { OPEN, CHOSEN, BACK, WAITING }

@Composable
private fun Tile(modifier: Modifier, suggested: Boolean, look: TileLook, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(22.dp)
    val source = remember { MutableInteractionSource() }
    val gold = suggested || look == TileLook.CHOSEN
    val back by androidx.compose.animation.core.animateFloatAsState(if (look == TileLook.BACK) 0.38f else 1f, tween(if (LocalAmbientMotion.current) 220 else 0), label = "tileBack")
    Box(
        modifier.pressScale(source).graphicsLayer { alpha = back }.heightIn(min = 72.dp).clip(shape)
            // (The suggested amount: the same glass with a gold edge, nothing more. A fill of its own read as "chosen".
            // The amount whose sheet is open is on lighter glass with a full gold edge, while the others stand back.)
            .background(if (look == TileLook.CHOSEN) c.glassRaised else c.glass)
            .then(if (gold) Modifier.border(1.25.dp, c.gold.copy(alpha = if (look == TileLook.CHOSEN) 0.95f else 0.72f), shape) else Modifier.glassEdge(shape, c.glassEdge, c.glassEdgeLow))
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = ripple(color = c.gold), enabled = look == TileLook.OPEN, role = Role.Button, onClick = withTick(onClick)) else Modifier)
            .padding(horizontal = TilePad, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Where a price will stand, while the store is asked: a quiet bar that breathes (still when animations are off). No spinner. */
@Composable
private fun Skeleton() {
    val c = NoorTheme.colors
    val a = if (LocalAmbientMotion.current) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "supportWait")
        t.animateFloat(0.16f, 0.30f, androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "wait")
    } else null
    Box(Modifier.size(width = 76.dp, height = 14.dp).graphicsLayer { alpha = a?.value ?: 0.22f }.clip(RoundedCornerShape(50)).background(c.textPrimary))
}

/**
 * The store cannot be reached, or is not on this phone: said calmly, with a way to ask again. The rest of the app is
 * untouched. (0.35 bug hunt) In a build not installed by Google Play ([playBuild] false) no payment can be taken here at
 * all: it says that support is given in the Google Play version, and offers no "Try again" that could never work.
 */
@Composable
private fun Unavailable(onRetry: () -> Unit, playBuild: Boolean) {
    val c = NoorTheme.colors
    GlassCard(Modifier.fillMaxWidth(), corner = 24.dp, padding = 20.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(if (playBuild) Icons.Rounded.CloudOff else Icons.Rounded.Info)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(if (playBuild) R.string.support_unavailable_title else R.string.support_play_only_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineBreak = Balanced), color = c.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(if (playBuild) R.string.support_unavailable_body else R.string.support_play_only_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
            if (playBuild) {
                Spacer(Modifier.height(12.dp))
                NoorButton(stringResource(R.string.support_retry), onRetry, kind = ButtonKind.Tonal, compact = true)
            }
        }
    }
}

/** A line the person should know and need not act on (a payment that is waiting). */
@Composable
private fun Notice(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    GlassCard(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, corner = 22.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = NoorTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * The store's price, as the store wrote it, in the digits chosen in Minhad (as every number of the app is). Only the
 * digits' own signs change: the amount, the money and the marks between the digits are the store's. (A "." between
 * Western digits is a decimal point in one country and a thousands mark in another, so it is never rewritten; the
 * Arabic decimal and thousands marks mean one thing only, and become "." and "," beside Western digits.)
 */
object SupportPrice {
    /**
     * A price for the eye: the figure (its digits and the marks and spaces between them) in the text's own style, and
     * whatever else the store wrote (the money's sign or name) in [quiet]. Not a character is changed or moved.
     */
    fun written(price: String, quiet: androidx.compose.ui.text.SpanStyle): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
        append(price)
        fun figure(i: Int): Boolean {
            val ch = price[i]
            if (Character.isDigit(ch)) return true
            // A mark or a space is part of the figure only between two digits ("1,599.00", "1 234,50").
            return i > 0 && i < price.length - 1 && Character.isDigit(price[i - 1]) && Character.isDigit(price[i + 1]) && (ch in ".,\u066B\u066C'" || ch == ' ' || ch == '\u00A0' || ch == '\u202F')
        }
        var start = -1
        for (i in price.indices) {
            val q = !figure(i) && !price[i].isWhitespace()
            if (q && start < 0) start = i
            if (!q && start >= 0) { addStyle(quiet, start, i); start = -1 }
        }
        if (start >= 0) addStyle(quiet, start, price.length)
    }

    fun shown(price: String, numerals: Numerals): String {
        val indic = numerals == Numerals.ARABIC_INDIC
        val out = StringBuilder(price.length)
        for (ch in price) {
            val d = if (Character.isDigit(ch)) Character.digit(ch, 10) else -1
            out.append(when {
                d >= 0 -> if (indic) ('\u0660' + d) else ('0' + d)
                !indic && ch == '\u066B' -> '.'
                !indic && ch == '\u066C' -> ','
                else -> ch
            })
        }
        return out.toString()
    }
}

/** For tests: how many times the page itself was composed (the thank-you moment and the arrival must not add to it per frame). */
internal object SupportProbe { @Volatile var pageCompositions = 0 }

/**
 * The inks of what is written straight on the page's sky, not on glass (the sentence, the small print). The app's
 * secondary and muted greys are made for glass; by day's theme the sky at the foot of a page can be a mid grey-violet
 * (the light theme kept on at night), where they fall under 3:1. On the sky the light theme's ink is halfway to the
 * text's own black: 4.9:1 at the worst hour and place. By night the greys already stand at 6.9:1 and more.
 * `SupportLookTest` checks both at every height of the Sun.
 */
internal object SupportInk {
    fun sentence(c: com.noor.app.ui.theme.NoorColors): androidx.compose.ui.graphics.Color =
        if (c.isDark) c.textSecondary else androidx.compose.ui.graphics.lerp(c.textSecondary, c.textPrimary, 0.5f)
    fun quiet(c: com.noor.app.ui.theme.NoorColors): androidx.compose.ui.graphics.Color = if (c.isDark) c.textMuted else sentence(c)
}
