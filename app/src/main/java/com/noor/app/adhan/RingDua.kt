package com.noor.app.adhan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.theme.Plex
import com.noor.app.util.Formatter
import com.noor.prayer.dua.Book
import com.noor.prayer.dua.DuaEvidence
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.Evidence
import com.noor.prayer.text.Langs

/**
 * (0.37, the owner, 11 December 2026: "Maybe put the dua for the end of the adhan ... authentic hadiths of course") The
 * du'a after the Adhan, on the Adhan's ringing screen: it unfolds as the Adhan ends and stays with Done.
 *
 * One hadith, Sahih al-Bukhari 614, on a pane of the night's glass standing on the buttons, under half the screen. The
 * owner's own design (the approved preview, dua-card-en-v5): in English, the published translation's own words (Muhsin
 * Khan's, as sunnah.com carries it) in four parts, each centred on lines of its own: what the Prophet ﷺ said before the
 * du'a; the du'a in its Latin spelling, larger, bold and in gold, no word of it ever broken at its hyphens; its meaning in
 * the translation's brackets; the rest of the hadith; then only "Sahih al-Bukhari 614" (no translator, no narrator). In
 * Arabic, the same, in the hadith's own Arabic (its matn as sunnah.com has it, letter for letter) with the du'a in gold,
 * then «صحيح البخاري ٦١٤». In the nine other languages: the Arabic, the du'a's Latin spelling in gold, and the hadith in
 * the language as HadeethEnc publishes it ([PublishedHadith], through [RingDuaText.published]) where it does (none in
 * French or Malay: Minhad never translates a hadith), then the reference. (15 December 2026: in Urdu, no Latin letter
 * on the card: no Latin spelling, the du'a being there in Arabic, also in the published Urdu itself; and the reference
 * in Urdu, «صحیح بخاری 614», its digits as chosen in Minhad, as the Arabic card's.)
 *
 * Its words are made a little smaller (to [SMALLEST] of their size) before they would have to scroll; only past that (the
 * largest text) do they scroll inside it, fading at its foot: it does not grow. Nothing to open.
 * [unfold] (0.., read while drawing): how far it has unfolded; what is under the du'a comes a little after it.
 */
@Composable
internal fun RingDuaCard(numerals: Numerals, modifier: Modifier = Modifier, unfold: () -> Float = { 1f }) {
    val arabic = isArabicUi()
    val words = uiWords()
    val f = remember(arabic, numerals, words) { Formatter(arabic, numerals, TimeFormat.H12, words) }
    val shape = RoundedCornerShape(17.dp)
    val scroll = rememberScrollState()
    val bukhari = DuaItem.AFTER_ADHAN.evidence[0]
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    val english = !arabic && lang == "en"
    val urdu = !arabic && lang == "ur"
    val latin = !arabic && RingDuaText.showsLatin(lang)
    // (Made smaller, a step at a time, while its words would scroll; anew whenever the text's size changes.)
    val fontScale = LocalDensity.current.fontScale
    val k = remember(fontScale, lang) { mutableFloatStateOf(1f) }
    LaunchedEffect(fontScale, lang) {
        snapshotFlow { scroll.maxValue }.collect { over -> if (over > 0 && k.floatValue > SMALLEST) k.floatValue = maxOf(SMALLEST, k.floatValue - 0.04f) }
    }
    fun size(v: Float): TextUnit = (v * k.floatValue).sp
    Box(modifier.clip(shape).background(CARD).border(0.6.dp, CARD_EDGE, shape)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (scroll.value < scroll.maxValue) {
                val h = 32.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = size.height - h, endY = size.height), topLeft = Offset(0f, size.height - h), blendMode = BlendMode.DstOut)
            }
        }) {
        Column(Modifier.verticalScroll(scroll).padding(start = 19.dp, end = 19.dp, top = 17.dp, bottom = 14.dp).testTag("ring_dua"), horizontalAlignment = Alignment.CenterHorizontally) {
            val header = stringResource(R.string.dua_after_adhan)
            Text(if (arabic) header else header.uppercase(java.util.Locale.forLanguageTag(lang)),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = size(if (arabic) 13f else 10.7f), lineHeight = size(if (arabic) 20f else 14f), fontWeight = FontWeight.Bold,
                    letterSpacing = if (arabic) 0.sp else 1.5.sp),
                color = HEADER, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            val body = MaterialTheme.typography.bodyLarge.copy(fontSize = size(13.7f), lineHeight = size(19.9f), textAlign = TextAlign.Center)
            val below = Modifier.graphicsLayer { alpha = ((unfold() - 0.25f) / 0.6f).coerceIn(0f, 1f) }
            if (english) {
                val p = RingDuaText.english(bukhari)
                Text(p.said, style = body, color = SAID, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("ring_dua_said"))
                Latin(p.latin, size(17.5f), size(24.9f), Modifier.padding(top = 9.dp))
                Column(below, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(p.meaning, style = body, color = Color.White, modifier = Modifier.fillMaxWidth().padding(top = 9.dp).testTag("ring_dua_meaning"))
                    Text(p.tail, style = body, color = SAID, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("ring_dua_tail"))
                    Reference(reference(bukhari, f), size(10.7f), size(15f))
                }
            } else {
                // The hadith, right to left whatever the screen's language: the du'a in it large and in gold.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val hadith = remember(bukhari.arabic, k.floatValue) { emphasised(bukhari.arabic, DuaEvidence.adhanDua, k.floatValue) }
                    Text(hadith, style = TextStyle(fontFamily = Plex, fontSize = size(15f), lineHeight = size(24f), textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                        color = SAID, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("ring_dua_text"))
                }
                Column(below, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!arabic) {
                        if (latin) Latin("'" + DuaEvidence.adhanDuaLatin + "'", size(15f), size(21.5f), Modifier.padding(top = 8.dp))
                        RingDuaText.published(lang)?.let { t ->
                            Text(t.text, style = body, color = Color.White, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("ring_dua_translation"))
                        }
                    }
                    Reference(reference(bukhari, f, urdu), size(if (arabic || urdu) 12f else 10.7f), size(if (arabic || urdu) 19f else 15f))
                }
            }
        }
    }
}

/** The du'a's Latin spelling, in gold: balanced lines, never broken at a hyphen (each shown as one that does not break). */
@Composable
private fun Latin(latin: String, size: TextUnit, line: TextUnit, modifier: Modifier) {
    Text(RingDuaText.unbroken(latin), style = MaterialTheme.typography.titleLarge.copy(fontSize = size, lineHeight = line, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, lineBreak = LineBreak.Heading), color = DUA_GOLD, modifier = modifier.fillMaxWidth().testTag("ring_dua_latin"))
}

@Composable
private fun Reference(text: String, size: TextUnit, line: TextUnit) {
    Text(text, style = MaterialTheme.typography.bodySmall.copy(fontSize = size, lineHeight = line), color = Color.White.copy(alpha = 0.6f),
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 9.dp).testTag("ring_dua_reference"))
}

/** (0.37) The published translations of Bukhari 614 as the card shows them, apart from drawing so they can be tested. */
internal object RingDuaText {
    /**
     * (15 December 2026) The published translation of the whole hadith in the screen's language [lang] (Android's code),
     * or null where none is published (Malay): that screen shows the Arabic, the du'a's Latin spelling and the reference
     * alone. English and Arabic have their own parts ([english], the hadith's Arabic). Indonesian is found whichever code
     * Android answers, "in" or "id" (Java 17 and newer Android: "id"; until then the card found it only under "in").
     */
    /**
     * (16 December 2026) Whether the card shows the du'a's Latin spelling in gold: only in a language written in Latin
     * letters whose published hadith does not spell the du'a out itself (Turkish, German; French and Malay, which have
     * no published translation). Indonesian and Spanish publish their own spelling in the hadith (shown twice, it read
     * as a repeat); Russian (its own, in Cyrillic), Bengali and Urdu are not written in Latin letters.
     */
    fun showsLatin(lang: String): Boolean = (Langs.byTag(lang)?.tag ?: lang) in LATIN_SPELLING
    private val LATIN_SPELLING = setOf("en", "tr", "de", "fr", "ms")

    fun published(lang: String): Published? = (Langs.byTag(lang)?.tag ?: lang).let { PublishedHadith.bukhari614[it] }

    /** Its parts, each the translation's own words, letter for letter: together, the whole of it after the narrator's line. */
    class Parts(val said: String, val latin: String, val meaning: String, val tail: String)

    /**
     * "Narrated Jabir bin `Abdullah: " goes (the owner: no narrator); what is left is cut where the du'a's Latin spelling
     * begins ('Allahumma ...), where it ends (... wa`adtahu'), and after its meaning's closing bracket and comma.
     */
    fun english(e: Evidence): Parts {
        val all = e.english.orEmpty()
        val text = all.substring(all.indexOf(": ").let { if (it < 0) 0 else it + 2 })
        val a = text.indexOf("'" + DuaEvidence.adhanDuaLatin.substringBefore(' '))
        val b = text.indexOf(DuaEvidence.adhanDuaLatin).let { if (it < 0) -1 else it + DuaEvidence.adhanDuaLatin.length + 1 }
        val c = text.indexOf("],", b).let { if (it < 0) -1 else it + 2 }
        require(a > 0 && b > a && c > b) { "Bukhari 614's English is not as published" }
        return Parts(text.substring(0, a).trim(), text.substring(a, b).trim(), text.substring(b, c).trim(), text.substring(c).trim())
    }

    /**
     * The same words, no line broken after a hyphen: "hadhihi-dda`watit-tammah" stays whole. The source's own hyphen
     * stays, held to the next letter by a word joiner (U+2060, unseen). (Until 15 December 2026 it was swapped for the
     * non-breaking hyphen U+2011, which the card's font has no glyph for: on the phone every hyphen came out as a low
     * stroke, "hadhihi_dda`watit_tammah".)
     */
    fun unbroken(s: String): String = s.replace("-", "-$WORD_JOINER")

    const val WORD_JOINER = '⁠'
}

/**
 * The hadith's words exactly as they are, in three paragraphs (no letter added or taken: a paragraph's style breaks the
 * line): what comes before the du'a ([dua], a part of [hadith]), the du'a large and in gold, what comes after.
 */
private fun emphasised(hadith: String, dua: String, k: Float): AnnotatedString = buildAnnotatedString {
    val i = hadith.indexOf(dua)
    if (i < 0) { append(hadith); return@buildAnnotatedString }
    val quiet = ParagraphStyle(textAlign = TextAlign.Center, lineHeight = (24 * k).sp)
    withStyle(quiet) { append(hadith.substring(0, i)) }
    // (The mark that ends the du'a, «،», stays on its line, quiet.)
    var j = i + dua.length
    while (j < hadith.length && (hadith[j] == '،' || hadith[j] == ' ')) j++
    withStyle(ParagraphStyle(textAlign = TextAlign.Center, lineHeight = (35 * k).sp)) {
        withStyle(SpanStyle(color = DUA_GOLD, fontWeight = FontWeight.SemiBold, fontSize = (21.5f * k).sp)) { append(dua) }
        append(hadith.substring(i + dua.length, j))
    }
    if (j < hadith.length) withStyle(quiet) { append(hadith.substring(j)) }
}

/** The least its words are made before they scroll. */
private const val SMALLEST = 0.84f
/** (0.37, the approved preview) The card's glass, its edge, its heading, the hadith's words around the du'a, the du'a's gold. */
private val CARD = Color(0xBD100C1E)
private val CARD_EDGE = Color(0x24FFFFFF)
private val HEADER = Color(0xFFF3CF8A)
private val SAID = Color(0xE0FFFFFF)
private val DUA_GOLD = Color(0xFFF9E2B0)

/**
 * "Sahih al-Bukhari 614", "صحيح البخاري ٦١٤", in Urdu ([urdu]) «صحیح بخاری 614» (or «صحیح بخاری ٦١٤»: the digits chosen in
 * Minhad, as in Arabic): a text's first reference. (A book without an Urdu name here keeps its Arabic one: no Latin
 * letter on an Urdu screen.)
 */
private fun reference(e: Evidence, f: Formatter, urdu: Boolean = false): String = e.sources.first().let { s ->
    when {
        f.arabic -> "${s.book.ar} ${f.number(s.number)}"
        urdu -> "${URDU_BOOK[s.book] ?: s.book.ar} ${f.number(s.number)}"
        else -> "${s.book.en} ${s.number}${s.letter}"
    }
}

/** The books' names in Urdu, as Urdu writes them. */
private val URDU_BOOK = mapOf(Book.BUKHARI to "صحیح بخاری")
