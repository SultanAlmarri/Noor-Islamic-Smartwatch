package com.noor.app.adhan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.dua.DuaHands
import com.noor.app.ui.dua.EvidenceTexts
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Sky
import com.noor.app.util.Formatter
import com.noor.prayer.dua.DuaEvidence
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.Evidence
import com.noor.prayer.dua.Translator
import com.noor.prayer.dua.Typeset
import kotlinx.coroutines.delay

/**
 * (0.37, the owner, 11 December 2026: "Maybe put the dua for the end of the adhan ... put the 2 hadith, authentic hadiths
 * of course") The du'a after the Adhan, on the Adhan's ringing screen: it unfolds over the sky as the Adhan ends and
 * stays with Done.
 *
 * The du'a is the card's one large thing: its Arabic (the words of Sahih al-Bukhari 614), centred, with room round it.
 * Outside Arabic, its Latin spelling waits behind "Transliteration" (a tap shows it), then its meaning as the published
 * translation gives it (Muhsin Khan's; in the nine other languages that English, said to be one: Minhad never translates
 * a hadith, docs/DUA_TIMES.md), and its reference. Under "From the Sunnah" the two hadiths, each a section of its own that
 * opens under its reference ("Sahih al-Bukhari 614", "Sahih Muslim 384") to the whole text as the Du'a page shows it
 * ([EvidenceTexts]): Bukhari 614 (whoever says it when he hears the call, the Prophet's intercession is his) and Muslim 384
 * (repeat after the muezzin, send blessings on the Prophet, ask Allah for al-wasilah for him). An opened section is
 * scrolled into view.
 *
 * A pane of the night's glass, dark enough for its words over the brightest light of any hour (`RingContrastTest`); it
 * scrolls when it is taller than its room, its words fading at its foot. [unfold] (0..1, read while drawing): how far it
 * has unfolded; what is under the du'a comes a little after it.
 */
@Composable
internal fun RingDuaCard(numerals: Numerals, modifier: Modifier = Modifier, unfold: () -> Float = { 1f }) {
    val arabic = isArabicUi()
    val words = uiWords()
    val f = remember(arabic, numerals, words) { Formatter(arabic, numerals, TimeFormat.H12, words) }
    val shape = RoundedCornerShape(30.dp)
    val scroll = rememberScrollState()
    val bukhari = DuaItem.AFTER_ADHAN.evidence[0]
    Box(modifier.clip(shape).background(RingInk.Card).border(1.dp, RingInk.CardEdge, shape)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (scroll.value < scroll.maxValue) {
                val h = 40.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = size.height - h, endY = size.height), topLeft = Offset(0f, size.height - h), blendMode = BlendMode.DstOut)
            }
        }) {
        Column(Modifier.verticalScroll(scroll).padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 26.dp).testTag("ring_dua"), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(18.dp)) {
                    // (The sign of du'a, two raised hands, in the app's gold: its 24-unit drawing made 18 dp.)
                    val k = size.minDimension / 24f
                    scale(k, k, Offset.Zero) { drawPath(DuaHands.path, Sky.GoldOnSky) }
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.dua_after_adhan), style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
                    color = Sky.GoldOnSky, modifier = Modifier.semantics { heading() })
            }
            // The du'a: large, right to left whatever the screen's language, the card's one large thing.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(DuaEvidence.adhanDua, style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 50.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                    color = Sky.OnSky, modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp).testTag("ring_dua_text"))
            }
            val below = Modifier.graphicsLayer { alpha = ((unfold() - 0.25f) / 0.6f).coerceIn(0f, 1f) }
            Column(below, horizontalAlignment = Alignment.CenterHorizontally) {
                if (!arabic) {
                    // Its Latin spelling, the published translation's, for who cannot read the Arabic: behind a tap.
                    var latin by rememberSaveable { mutableStateOf(false) }
                    Disclosure(stringResource(R.string.ring_dua_transliteration), latin, { latin = !latin }, Modifier.padding(top = 6.dp).testTag("ring_dua_latin"), small = true)
                    AnimatedVisibility(latin, enter = fadeIn(tween(260)) + expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)), exit = fadeOut(tween(160)) + shrinkVertically(tween(220))) {
                        Text(Typeset.english(DuaEvidence.adhanDuaLatin), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp, fontStyle = FontStyle.Italic),
                            color = RingInk.Quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp))
                    }
                    Text(Typeset.english(DuaEvidence.adhanDuaMeaning) + ".", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp),
                        color = Sky.OnSkySecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
                val credit = when {
                    arabic -> ""
                    f.other != null -> " · " + stringResource(R.string.dua_english_translation_by, Translator.MUHSIN_KHAN.en)
                    else -> " · " + stringResource(R.string.dua_translated_by, Translator.MUHSIN_KHAN.en)
                }
                Text(reference(bukhari, f) + credit, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = RingInk.Quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))

                // The two hadiths, each a section of its own.
                Spacer(Modifier.height(26.dp))
                Text(stringResource(R.string.ring_dua_hadiths), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
                    color = Sky.GoldOnSky, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).semantics { heading() })
                DuaItem.AFTER_ADHAN.evidence.forEachIndexed { i, e ->
                    if (i > 0) Spacer(Modifier.height(10.dp))
                    HadithSection(e, f, Modifier.testTag("ring_dua_hadith_$i"))
                }
            }
        }
    }
}

/** "Sahih al-Bukhari 614", "صحيح البخاري ٦١٤": a text's first reference. */
private fun reference(e: Evidence, f: Formatter): String = e.sources.first().let { s -> if (f.arabic) "${s.book.ar} ${f.number(s.number)}" else "${s.book.en} ${s.number}${s.letter}" }

/** One of the two hadiths: its reference, a tap away from its whole text. */
@Composable
private fun HadithSection(e: Evidence, f: Formatter, modifier: Modifier) {
    var open by rememberSaveable(e.sources.first().book, e.sources.first().number) { mutableStateOf(false) }
    val into = remember { BringIntoViewRequester() }
    LaunchedEffect(open) { if (open) { delay(340); into.bringIntoView() } }
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(into).clip(shape).background(RingInk.Section).border(0.5.dp, RingInk.CardEdge, shape)) {
        Disclosure(reference(e, f), open, { open = !open }, modifier.fillMaxWidth())
        AnimatedVisibility(open, enter = fadeIn(tween(300, 80)) + expandVertically(spring(dampingRatio = 0.92f, stiffness = 300f)), exit = fadeOut(tween(150)) + shrinkVertically(tween(240))) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { EvidenceTexts(listOf(e), f) }
        }
    }
}

/**
 * A row that opens what is under it: its words and a chevron that turns; 48 dp high, a button to a screen reader that
 * says whether it is open. [small]: a quiet capsule (the transliteration's), else a section's head.
 */
@Composable
private fun Disclosure(label: String, open: Boolean, onClick: () -> Unit, modifier: Modifier, small: Boolean = false) {
    val turn by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.8f, stiffness = 420f), label = "chevron")
    val shape = if (small) CircleShape else RoundedCornerShape(20.dp)
    Row(modifier.heightIn(min = 48.dp).clip(shape)
        .then(if (small) Modifier.background(RingInk.Section) else Modifier)
        .semantics { if (open) collapse { onClick(); true } else expand { onClick(); true } }
        .clickable(role = Role.Button, onClick = onClick)
        .padding(start = if (small) 14.dp else 16.dp, end = if (small) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (small) Arrangement.Center else Arrangement.Start) {
        Text(label, style = if (small) MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
            else MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            color = if (small) RingInk.Quiet else Sky.OnSky, modifier = if (small) Modifier else Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (small) RingInk.Quiet else Sky.GoldOnSky, modifier = Modifier.size(if (small) 18.dp else 22.dp).rotate(turn))
    }
}
