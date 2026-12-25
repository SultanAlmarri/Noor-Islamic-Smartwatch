package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.dua.EvidenceSheetContent
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.EventSheetContent
import com.noor.app.util.Formatter
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.calendar.evidence
import com.noor.prayer.dua.DuaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) The small line under every hadith, on the sheets of the times of du'a and of the Islamic days, in all
 * eleven languages. The owner that day: "don't mention the book name, but keep the stuff like al-Bukhari and Muslim, stuff
 * like that, and of course the number": the compiler's name and the number ("Al-Bukhari 1145 · Muslim 758a"), the article
 * with a capital only where it begins the line; then the grading and who gave it by their published names
 * (com.noor.prayer.HadithNamesTest has the table), in English where none was confirmed; then the translator. No book's title
 * on these sheets or spoken by them. In Urdu no Latin letter is left on the line but the one translator's name no Urdu page
 * gives, and it reads from the right: each name, then its number. On the smallest phone (320 dp) with the text at 1.3:
 * nothing of it cut, torn inside a word or past the edge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class HadithNamesLinesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val h = RenderHarness(rule)
    private var item by mutableStateOf<DuaItem?>(DuaItem.LAST_THIRD)
    private var day by mutableStateOf<IslamicEvent?>(null)

    /** The whole lines, by language, in this order: [asked]. */
    private val lines = mapOf(
        "en" to listOf(
            "Al-Bukhari 1145 · Muslim 758a · Agreed upon · tr. Muhsin Khan", // LAST_THIRD 1
            "At-Tirmidhi 3499 · Hasan: at-Tirmidhi, al-Albani · tr. Darussalam", // LAST_THIRD 2
            "An-Nasa’i 1389 · Abu Dawud 1048 · Sahih: al-Albani · tr. Darussalam", // FRIDAY 2
            "Muslim 853 · tr. Abdul Hamid Siddiqui", // FRIDAY 3
            "At-Tirmidhi 3513 · Sahih: al-Albani, without “karīm” as he established · tr. Darussalam", // LAST_TEN 2
            "Al-Albani 3030 · Sahih", // FASTING 1
            "Abu Dawud 521 · at-Tirmidhi 212 · Sahih: al-Albani · tr. Ahmad Hasan", // ADHAN 1
            "Abu Dawud 2540 · Sahih, without its addition on rain: al-Albani · tr. Ahmad Hasan", // ADHAN 2
            "Abu Dawud 524 · Hasan sahih: al-Albani · tr. Ahmad Hasan", // ADHAN 3
        ),
        "ar" to listOf(
            "البخاري 1145 · مسلم 758 · متفق عليه", // LAST_THIRD 1
            "الترمذي 3499 · حسن: الترمذي، الألباني", // LAST_THIRD 2
            "النسائي 1389 · أبو داود 1048 · صحيح: الألباني", // FRIDAY 2
            "مسلم 853", // FRIDAY 3
            "الترمذي 3513 · صحيح: الألباني، دون «كريم» كما بيّن", // LAST_TEN 2
            "الألباني 3030 · صحيح", // FASTING 1
            "أبو داود 521 · الترمذي 212 · صحيح: الألباني", // ADHAN 1
            "أبو داود 2540 · صحيح دون «ووقت المطر»: الألباني", // ADHAN 2
            "أبو داود 524 · حسن صحيح: الألباني", // ADHAN 3
        ),
        "bn" to listOf(
            "বুখারী 1145 · মুসলিম 758a · Agreed upon · ইংরেজি অনুবাদ (Muhsin Khan)", // LAST_THIRD 1
            "তিরমিযী 3499 · হাসান: তিরমিযী, আলবানী · ইংরেজি অনুবাদ (Darussalam)", // LAST_THIRD 2
            "নাসাঈ 1389 · আবু দাউদ 1048 · সহীহ: আলবানী · ইংরেজি অনুবাদ (Darussalam)", // FRIDAY 2
            "মুসলিম 853 · ইংরেজি অনুবাদ (Abdul Hamid Siddiqui)", // FRIDAY 3
            "তিরমিযী 3513 · Sahih: al-Albani, without “karīm” as he established · ইংরেজি অনুবাদ (Darussalam)", // LAST_TEN 2
            "আলবানী 3030 · সহীহ", // FASTING 1
            "আবু দাউদ 521 · তিরমিযী 212 · সহীহ: আলবানী · ইংরেজি অনুবাদ (Ahmad Hasan)", // ADHAN 1
            "আবু দাউদ 2540 · Sahih, without its addition on rain: al-Albani · ইংরেজি অনুবাদ (Ahmad Hasan)", // ADHAN 2
            "আবু দাউদ 524 · হাসান সহীহ: আলবানী · ইংরেজি অনুবাদ (Ahmad Hasan)", // ADHAN 3
        ),
        "de" to listOf(
            "Al-Bukhari 1145 · Muslim 758a · Agreed upon · Englische Übersetzung (Muhsin Khan)", // LAST_THIRD 1
            "At-Tirmidhi 3499 · Gut (hasan): at-Tirmidhi, al-Albani · Englische Übersetzung (Darussalam)", // LAST_THIRD 2
            "An-Nasai 1389 · Abu Dawud 1048 · Authentisch (sahih): al-Albani · Englische Übersetzung (Darussalam)", // FRIDAY 2
            "Muslim 853 · Englische Übersetzung (Abdul Hamid Siddiqui)", // FRIDAY 3
            "At-Tirmidhi 3513 · Sahih: al-Albani, without “karīm” as he established · Englische Übersetzung (Darussalam)", // LAST_TEN 2
            "Al-Albani 3030 · Authentisch (sahih)", // FASTING 1
            "Abu Dawud 521 · at-Tirmidhi 212 · Authentisch (sahih): al-Albani · Englische Übersetzung (Ahmad Hasan)", // ADHAN 1
            "Abu Dawud 2540 · Sahih, without its addition on rain: al-Albani · Englische Übersetzung (Ahmad Hasan)", // ADHAN 2
            "Abu Dawud 524 · Hasan sahih: al-Albani · Englische Übersetzung (Ahmad Hasan)", // ADHAN 3
        ),
        "es" to listOf(
            "Al-Bujari 1145 · Muslim 758a · Agreed upon · Traducción al inglés (Muhsin Khan)", // LAST_THIRD 1
            "At-Tirmidhi 3499 · Bueno (hasan): at-Tirmidhi, al-Albani · Traducción al inglés (Darussalam)", // LAST_THIRD 2
            "An-Nasa’i 1389 · Abu Dawud 1048 · Auténtico: al-Albani · Traducción al inglés (Darussalam)", // FRIDAY 2
            "Muslim 853 · Traducción al inglés (Abdul Hamid Siddiqui)", // FRIDAY 3
            "At-Tirmidhi 3513 · Sahih: al-Albani, without “karīm” as he established · Traducción al inglés (Darussalam)", // LAST_TEN 2
            "Al-Albani 3030 · Auténtico", // FASTING 1
            "Abu Dawud 521 · at-Tirmidhi 212 · Auténtico: al-Albani · Traducción al inglés (Ahmad Hasan)", // ADHAN 1
            "Abu Dawud 2540 · Sahih, without its addition on rain: al-Albani · Traducción al inglés (Ahmad Hasan)", // ADHAN 2
            "Abu Dawud 524 · Hasan sahih: al-Albani · Traducción al inglés (Ahmad Hasan)", // ADHAN 3
        ),
        "fr" to listOf(
            "Al Bukhârî 1145 · Muslim 758a · Agreed upon · Traduction anglaise (Muhsin Khan)", // LAST_THIRD 1
            "At-Tirmidhî 3499 · Bon\u00A0: At-Tirmidhî, Al Albânî · Traduction anglaise (Darussalam)", // LAST_THIRD 2
            "An-Nassâ'î 1389 · Abû Dâwud 1048 · Authentique\u00A0: Al Albânî · Traduction anglaise (Darussalam)", // FRIDAY 2
            "Muslim 853 · Traduction anglaise (Abdul Hamid Siddiqui)", // FRIDAY 3
            "At-Tirmidhî 3513 · Sahih: al-Albani, without “karīm” as he established · Traduction anglaise (Darussalam)", // LAST_TEN 2
            "Al Albânî 3030 · Authentique", // FASTING 1
            "Abû Dâwud 521 · At-Tirmidhî 212 · Authentique\u00A0: Al Albânî · Traduction anglaise (Ahmad Hasan)", // ADHAN 1
            "Abû Dâwud 2540 · Sahih, without its addition on rain: al-Albani · Traduction anglaise (Ahmad Hasan)", // ADHAN 2
            "Abû Dâwud 524 · Hasan sahih: al-Albani · Traduction anglaise (Ahmad Hasan)", // ADHAN 3
        ),
        "in" to listOf(
            "Al-Bukhari 1145 · Muslim 758a · Muttafaq 'alaih · Terjemahan bahasa Inggris (Muhsin Khan)", // LAST_THIRD 1
            "Tirmidzi 3499 · Hasan: Tirmidzi, Al-Albani · Terjemahan bahasa Inggris (Darussalam)", // LAST_THIRD 2
            "Nasa’i 1389 · Abu Dawud 1048 · Shahih: Al-Albani · Terjemahan bahasa Inggris (Darussalam)", // FRIDAY 2
            "Muslim 853 · Terjemahan bahasa Inggris (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Tirmidzi 3513 · Sahih: al-Albani, without “karīm” as he established · Terjemahan bahasa Inggris (Darussalam)", // LAST_TEN 2
            "Al-Albani 3030 · Shahih", // FASTING 1
            "Abu Dawud 521 · Tirmidzi 212 · Shahih: Al-Albani · Terjemahan bahasa Inggris (Ahmad Hasan)", // ADHAN 1
            "Abu Dawud 2540 · Sahih, without its addition on rain: al-Albani · Terjemahan bahasa Inggris (Ahmad Hasan)", // ADHAN 2
            "Abu Dawud 524 · Hasan sahih: al-Albani · Terjemahan bahasa Inggris (Ahmad Hasan)", // ADHAN 3
        ),
        "ms" to listOf(
            "Al-Bukhari 1145 · Muslim 758a · Muttafaqun ‘Alaih · Terjemahan bahasa Inggeris (Muhsin Khan)", // LAST_THIRD 1
            "Al-Tirmizi 3499 · Hasan: al-Tirmizi, al-Albani · Terjemahan bahasa Inggeris (Darussalam)", // LAST_THIRD 2
            "Al-Nasa’i 1389 · Abu Daud 1048 · Sahih: al-Albani · Terjemahan bahasa Inggeris (Darussalam)", // FRIDAY 2
            "Muslim 853 · Terjemahan bahasa Inggeris (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Al-Tirmizi 3513 · Sahih: al-Albani, without “karīm” as he established · Terjemahan bahasa Inggeris (Darussalam)", // LAST_TEN 2
            "Al-Albani 3030 · Sahih", // FASTING 1
            "Abu Daud 521 · al-Tirmizi 212 · Sahih: al-Albani · Terjemahan bahasa Inggeris (Ahmad Hasan)", // ADHAN 1
            "Abu Daud 2540 · Sahih, without its addition on rain: al-Albani · Terjemahan bahasa Inggeris (Ahmad Hasan)", // ADHAN 2
            "Abu Daud 524 · Hasan sahih: al-Albani · Terjemahan bahasa Inggeris (Ahmad Hasan)", // ADHAN 3
        ),
        "ru" to listOf(
            "Аль-Бухари 1145 · Муслим 758a · Agreed upon · Английский перевод (Muhsin Khan)", // LAST_THIRD 1
            "Ат-Тирмизи 3499 · Хороший: ат-Тирмизи, аль-Альбани · Английский перевод (Darussalam)", // LAST_THIRD 2
            "Ан-Насаи 1389 · Абу Дауд 1048 · Достоверный: аль-Альбани · Английский перевод (Darussalam)", // FRIDAY 2
            "Муслим 853 · Английский перевод (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Ат-Тирмизи 3513 · Sahih: al-Albani, without “karīm” as he established · Английский перевод (Darussalam)", // LAST_TEN 2
            "Аль-Альбани 3030 · Достоверный", // FASTING 1
            "Абу Дауд 521 · ат-Тирмизи 212 · Достоверный: аль-Альбани · Английский перевод (Ahmad Hasan)", // ADHAN 1
            "Абу Дауд 2540 · Sahih, without its addition on rain: al-Albani · Английский перевод (Ahmad Hasan)", // ADHAN 2
            "Абу Дауд 524 · Hasan sahih: al-Albani · Английский перевод (Ahmad Hasan)", // ADHAN 3
        ),
        "tr" to listOf(
            "Buhârî 1145 · Müslim 758a · Muttefekun aleyh · İngilizce çeviri (Muhsin Khan)", // LAST_THIRD 1
            "Tirmizî 3499 · Hasen: Tirmizî, Elbânî · İngilizce çeviri (Darussalam)", // LAST_THIRD 2
            "Nesâî 1389 · Ebû Dâvûd 1048 · Sahih: Elbânî · İngilizce çeviri (Darussalam)", // FRIDAY 2
            "Müslim 853 · İngilizce çeviri (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Tirmizî 3513 · Sahih: al-Albani, without “karīm” as he established · İngilizce çeviri (Darussalam)", // LAST_TEN 2
            "Elbânî 3030 · Sahih", // FASTING 1
            "Ebû Dâvûd 521 · Tirmizî 212 · Sahih: Elbânî · İngilizce çeviri (Ahmad Hasan)", // ADHAN 1
            "Ebû Dâvûd 2540 · Sahih, without its addition on rain: al-Albani · İngilizce çeviri (Ahmad Hasan)", // ADHAN 2
            "Ebû Dâvûd 524 · Hasan sahih: al-Albani · İngilizce çeviri (Ahmad Hasan)", // ADHAN 3
        ),
        "ur" to listOf(
            "بخاری 1145 · مسلم 758 · متفق علیہ · انگریزی ترجمہ (محسن خان)", // LAST_THIRD 1
            "ترمذی 3499 · حسن: ترمذی، البانی · انگریزی ترجمہ (دار السلام)", // LAST_THIRD 2
            "نسائی 1389 · ابو داود 1048 · صحیح: البانی · انگریزی ترجمہ (دار السلام)", // FRIDAY 2
            "مسلم 853 · انگریزی ترجمہ (عبد الحمید صدیقی)", // FRIDAY 3
            "ترمذی 3513 · صحيح: الألباني، دون «كريم» كما بيّن · انگریزی ترجمہ (دار السلام)", // LAST_TEN 2
            "البانی 3030 · صحیح", // FASTING 1
            "ابو داود 521 · ترمذی 212 · صحیح: البانی · انگریزی ترجمہ (Ahmad Hasan)", // ADHAN 1
            "ابو داود 2540 · صحيح دون «ووقت المطر»: الألباني · انگریزی ترجمہ (Ahmad Hasan)", // ADHAN 2
            "ابو داود 524 · حسن صحیح: البانی · انگریزی ترجمہ (Ahmad Hasan)", // ADHAN 3
        ),
    )
    private val asked = listOf(DuaItem.LAST_THIRD to 0, DuaItem.LAST_THIRD to 1, DuaItem.FRIDAY to 1, DuaItem.FRIDAY to 2, DuaItem.LAST_TEN to 1, DuaItem.FASTING to 0,
        DuaItem.ADHAN to 0, DuaItem.ADHAN to 1, DuaItem.ADHAN to 2)

    private fun references(): List<SemanticsNode> = rule.onAllNodes(hasTestTag("dua_reference"), useUnmergedTree = true).fetchSemanticsNodes()
    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
    private fun SemanticsNode.laid() = mutableListOf<TextLayoutResult>().also { config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.single()

    @Test fun theLineUnderEveryHadith() {
        h.fontScale = 1.3f
        h.settings = RenderHarness.DUBAI.copy(numerals = Numerals.WESTERN)
        h.screen = {
            key(item, day, h.language, h.settings) {
                val f = Formatter(h.language == "ar", h.settings.numerals, h.settings.timeFormat, uiWords())
                Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        val pad = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp)
                        item?.let { EvidenceSheetContent(it, f, pad) }
                        day?.let { EventSheetContent(it, f, pad) }
                    }
                }
            }
        }
        h.language = "ur"
        h.start()
        val width = rule.activity.window.decorView.width.toFloat()
        val wrong = mutableListOf<String>()
        val latin = Regex("\\p{IsLatin}")
        for ((l, expected) in lines) {
            h.language = l
            for (i in DuaItem.entries) {
                item = i; day = null; rule.waitForIdle()
                val got = references()
                assertEquals("$l, $i: a line under every hadith", i.evidence.size, got.size)
                asked.forEachIndexed { n, (of, at) -> if (of == i && got[at].words() != expected[n]) wrong += "$l, $i ${at + 1}: \"${got[at].words()}\" instead of \"${expected[n]}\"" }
                wrong += look("$l, $i", got, l, width, latin); wrong += BookTitles.on(rule, "$l, $i")
            }
            for (e in IslamicEvent.entries) {
                item = null; day = e; rule.waitForIdle()
                val got = references()
                assertEquals("$l, $e: a line under every hadith", e.evidence.size, got.size)
                wrong += look("$l, $e", got, l, width, latin); wrong += BookTitles.on(rule, "$l, $e")
            }
        }
        assertTrue("${wrong.size} wrong:\n" + wrong.distinct().joinToString("\n"), wrong.isEmpty())
        // Urdu, right to left: each part begins to the right of the next, and each number stands to the left of its name.
        for (digits in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
            h.language = "ur"; h.settings = RenderHarness.DUBAI.copy(numerals = digits); item = DuaItem.LAST_THIRD; day = null; rule.waitForIdle()
            val n = references().first(); val t = n.words(); val laid = n.laid()
            val number = if (digits == Numerals.WESTERN) "1145" else "١١٤٥"
            val at = t.indexOf(number)
            assertTrue("\"$number\" in \"$t\"", at >= 0)
            val line = laid.getLineForOffset(at)
            // Where each letter of a part stands on the line that holds the number, from the left.
            fun x(s: String): List<Float> = t.indexOf(s).let { i ->
                assertTrue("\"$s\" in \"$t\"", i >= 0)
                (i until i + s.length).filter { t[it] != ' ' && laid.getLineForOffset(it) == line }.map { laid.getBoundingBox(it).center.x }
            }
            val name = x("بخاری"); val place = x(number); val next = x("مسلم")
            assertTrue("the first name stands on one line with its number: \"$t\"", name.isNotEmpty())
            if (place.max() >= name.min()) wrong += "ur, $digits: the number is not to the left of its name in \"$t\""
            if (next.isNotEmpty() && next.max() >= place.min()) wrong += "ur, $digits: the second name is not to the left of the first one's number in \"$t\""
            // The number itself reads from its first digit, at the left, to its last.
            if (place != place.sorted()) wrong += "ur, $digits: the digits of $number are out of order: $place"
        }
        assertTrue("${wrong.size} wrong:\n" + wrong.distinct().joinToString("\n"), wrong.isEmpty())
    }

    /** The lines [got] on the screen now: whole, inside the screen; in Arabic and Urdu no Latin letter but Ahmad Hasan's name. */
    private fun look(where: String, got: List<SemanticsNode>, l: String, width: Float, latin: Regex): List<String> = buildList {
        for (n in got) {
            val t = n.words(); val laid = n.laid()
            if ((l == "ur" || l == "ar") && latin.containsMatchIn(t.replace("(Ahmad Hasan)", ""))) add("$where: a Latin letter in \"$t\"")
            if (laid.multiParagraph.didExceedMaxLines || (0 until laid.lineCount).any { laid.isLineEllipsized(it) }) add("$where: cut short: \"$t\"")
            if ((0 until laid.lineCount - 1).any { i -> laid.getLineEnd(i).let { e -> e in 1 until t.length && t[e - 1].isLetterOrDigit() && t[e].isLetterOrDigit() } }) add("$where: torn inside a word: \"$t\"")
            // (The layout read here is made again over the whole width it was given, so a short line of Arabic or Urdu stands at that
            // width's right end, not at the narrower text's: a line is held to that width, and its own length to the text's.)
            if ((0 until laid.lineCount).any { i -> val from = laid.getLineLeft(i); val to = laid.getLineRight(i); from < -1f || to > laid.multiParagraph.width + 1f || to - from > n.size.width + 1f }) add("$where: past its box: \"$t\"")
            if (n.positionInRoot.x < 0f || n.positionInRoot.x + n.size.width > width) add("$where: past the screen's edge: \"$t\"")
            if (laid.size.height > n.size.height + 1) add("$where: lines cut off: \"$t\"")
        }
    }
}
