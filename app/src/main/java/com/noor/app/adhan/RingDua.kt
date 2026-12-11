package com.noor.app.adhan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Sky
import com.noor.app.util.Formatter
import com.noor.prayer.dua.DuaEvidence
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.Evidence
import com.noor.prayer.dua.Translator
import com.noor.prayer.dua.Typeset

/**
 * (0.37, the owner, 11 December 2026: "Maybe put the dua for the end of the adhan ... authentic hadiths of course") The
 * du'a after the Adhan, on the Adhan's ringing screen: it unfolds as the Adhan ends and stays with Done.
 *
 * (0.37 review: compact, one hadith; the owner: "in Arabic, it should just be the hadith, and the actual dua is more
 * clear. It should just be one hadith.") A small card standing on the buttons, about a third of the screen at most, the
 * sky and the words in sight above it. It holds the one hadith, Sahih al-Bukhari 614, and says whose words they are: its
 * chain's line («عن جابر بن عبد الله رضي الله عنهما، عن النبي ﷺ»; in every other language over it the published
 * translation's own opening, "Narrated Jabir bin ʿAbdullah: Allah's Messenger (ﷺ) said,"), small, then the hadith's own
 * words, centred, in which the du'a itself stands out, larger and brighter, so that it is what reads first.
 * In Arabic, under it, only its reference («صحيح البخاري ٦١٤»). In every other language, under it, the du'a's Latin
 * spelling, small, then its meaning as the published translation gives it (Muhsin Khan's; in the nine other languages
 * that English, said to be one: Minhad never translates a hadith, docs/DUA_TIMES.md), and its reference. Nothing to open.
 * When its words need more room than that (the largest text), they scroll inside it, fading at its foot; it does not
 * grow. A pane of the night's glass, dark enough for its words over the brightest light of any hour (`RingContrastTest`).
 * [unfold] (0.., read while drawing): how far it has unfolded; what is under the du'a comes a little after it.
 */
@Composable
internal fun RingDuaCard(numerals: Numerals, modifier: Modifier = Modifier, unfold: () -> Float = { 1f }) {
    val arabic = isArabicUi()
    val words = uiWords()
    val f = remember(arabic, numerals, words) { Formatter(arabic, numerals, TimeFormat.H12, words) }
    val shape = RoundedCornerShape(28.dp)
    val scroll = rememberScrollState()
    val bukhari = DuaItem.AFTER_ADHAN.evidence[0]
    Box(modifier.clip(shape).background(RingInk.Card).border(1.dp, RingInk.CardEdge, shape)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (scroll.value < scroll.maxValue) {
                val h = 32.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = size.height - h, endY = size.height), topLeft = Offset(0f, size.height - h), blendMode = BlendMode.DstOut)
            }
        }) {
        Column(Modifier.verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp).testTag("ring_dua"), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(16.dp)) {
                    // (The sign of du'a, two raised hands, in the app's gold: its 24-unit drawing made 16 dp.)
                    val k = size.minDimension / 24f
                    scale(k, k, Offset.Zero) { drawPath(DuaHands.path, Sky.GoldOnSky) }
                }
                Spacer(Modifier.width(7.dp))
                Text(stringResource(R.string.dua_after_adhan), style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
                    color = Sky.GoldOnSky, modifier = Modifier.semantics { heading() })
            }
            // Whose words: outside Arabic, the published translation's own opening (Muhsin Khan's, as on sunnah.com).
            if (!arabic) Text(Typeset.english(said(bukhari.english.orEmpty())), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = RingInk.Quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("ring_dua_said"))
            // The hadith, right to left whatever the screen's language: its chain's line, then its words, the du'a in them
            // larger and brighter than the rest.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(bukhari.chainAr, style = TextStyle(fontFamily = Plex, fontSize = 13.sp, lineHeight = 20.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                    color = RingInk.Quiet, modifier = Modifier.fillMaxWidth().padding(top = if (arabic) 10.dp else 4.dp).testTag("ring_dua_chain"))
                val hadith = remember(bukhari.arabic) { emphasised(bukhari.arabic, DuaEvidence.adhanDua) }
                Text(hadith, style = TextStyle(fontFamily = Plex, fontSize = 17.sp, lineHeight = 36.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                    color = Sky.OnSkySecondary, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("ring_dua_text"))
            }
            val below = Modifier.graphicsLayer { alpha = ((unfold() - 0.25f) / 0.6f).coerceIn(0f, 1f) }
            Column(below, horizontalAlignment = Alignment.CenterHorizontally) {
                if (!arabic) {
                    // Its Latin spelling, the published translation's, for who cannot read the Arabic: smaller, shown.
                    Text(Typeset.english(DuaEvidence.adhanDuaLatin), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp, fontStyle = FontStyle.Italic),
                        color = RingInk.Quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("ring_dua_latin"))
                    Text(Typeset.english(DuaEvidence.adhanDuaMeaning) + ".", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
                        color = Sky.OnSkySecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                }
                val credit = when {
                    arabic -> ""
                    f.other != null -> " · " + stringResource(R.string.dua_english_translation_by, Translator.MUHSIN_KHAN.en)
                    else -> " · " + stringResource(R.string.dua_translated_by, Translator.MUHSIN_KHAN.en)
                }
                Text(reference(bukhari, f) + credit, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = RingInk.Quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("ring_dua_reference"))
            }
        }
    }
}

/** The translation's opening, to its first "said," ("Narrated Jabir bin `Abdullah: Allah's Messenger (ﷺ) said,"). */
private fun said(english: String): String = english.indexOf("said,").let { if (it < 0) "" else english.substring(0, it + 5) }

/** The hadith's words in its quotation marks, the du'a in them ([dua], a part of [hadith]) larger and brighter. */
private fun emphasised(hadith: String, dua: String): AnnotatedString = buildAnnotatedString {
    val i = hadith.indexOf(dua)
    append("«")
    if (i < 0) append(hadith) else {
        append(hadith.substring(0, i))
        withStyle(SpanStyle(color = Sky.OnSky, fontWeight = FontWeight.Medium, fontSize = 22.sp)) { append(dua) }
        append(hadith.substring(i + dua.length))
    }
    append("»")
}

/** "Sahih al-Bukhari 614", "صحيح البخاري ٦١٤": a text's first reference. */
private fun reference(e: Evidence, f: Formatter): String = e.sources.first().let { s -> if (f.arabic) "${s.book.ar} ${f.number(s.number)}" else "${s.book.en} ${s.number}${s.letter}" }
