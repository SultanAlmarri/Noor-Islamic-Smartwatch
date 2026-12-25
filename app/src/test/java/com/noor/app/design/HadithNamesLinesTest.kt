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
 * (25 December 2026, approved by the owner) The small line under every hadith, on the sheets of the times of du'a and of the
 * Islamic days, in the nine languages besides English and Arabic: the books, the grades and the graders by their published
 * names ([com.noor.prayer.HadithNamesTest] has the table), in English where none was confirmed. In Urdu no Latin letter is
 * left on it but the one translator's name no Urdu page gives, and it reads from the right: each book, then its number.
 * On the smallest phone (320 dp) with the text at 1.3: nothing of it cut, torn inside a word or past the edge.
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
        "bn" to listOf(
            "সহীহ বুখারী 1145 · সহীহ মুসলিম 758a · Agreed upon · ইংরেজি অনুবাদ (Muhsin Khan)", // LAST_THIRD 1
            "সুনানে তিরমিযী 3499 · হাসান: তিরমিযী, আলবানী · ইংরেজি অনুবাদ (Darussalam)", // LAST_THIRD 2
            "সুনান নাসায়ী 1389 · সুনান আবু দাউদ 1048 · সহীহ: আলবানী · ইংরেজি অনুবাদ (Darussalam)", // FRIDAY 2
            "সহীহ মুসলিম 853 · ইংরেজি অনুবাদ (Abdul Hamid Siddiqui)", // FRIDAY 3
            "সুনানে তিরমিযী 3513 · Sahih: al-Albani, without “karīm” as he established · ইংরেজি অনুবাদ (Darussalam)", // LAST_TEN 2
            "সহীহুল জামে‘ 3030 · সহীহ: আলবানী", // FASTING 1
            "সুনান আবু দাউদ 521 · সুনানে তিরমিযী 212 · সহীহ: আলবানী · ইংরেজি অনুবাদ (Ahmad Hasan)", // ADHAN 1
            "সুনান আবু দাউদ 2540 · Sahih, without its addition on rain: al-Albani · ইংরেজি অনুবাদ (Ahmad Hasan)", // ADHAN 2
            "সুনান আবু দাউদ 524 · হাসান সহীহ: আলবানী · ইংরেজি অনুবাদ (Ahmad Hasan)", // ADHAN 3
        ),
        "de" to listOf(
            "Sahih al-Bukhari 1145 · Sahih Muslim 758a · Agreed upon · Englische Übersetzung (Muhsin Khan)", // LAST_THIRD 1
            "Sunan at-Tirmidhi 3499 · Gut (hasan): at-Tirmidhi, al-Albani · Englische Übersetzung (Darussalam)", // LAST_THIRD 2
            "Sunan an-Nasai 1389 · Sunan Abi Dawud 1048 · Authentisch (sahih): al-Albani · Englische Übersetzung (Darussalam)", // FRIDAY 2
            "Sahih Muslim 853 · Englische Übersetzung (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Sunan at-Tirmidhi 3513 · Sahih: al-Albani, without “karīm” as he established · Englische Übersetzung (Darussalam)", // LAST_TEN 2
            "Sahih al-Jami’ 3030 · Authentisch (sahih): al-Albani", // FASTING 1
            "Sunan Abi Dawud 521 · Sunan at-Tirmidhi 212 · Authentisch (sahih): al-Albani · Englische Übersetzung (Ahmad Hasan)", // ADHAN 1
            "Sunan Abi Dawud 2540 · Sahih, without its addition on rain: al-Albani · Englische Übersetzung (Ahmad Hasan)", // ADHAN 2
            "Sunan Abi Dawud 524 · Hasan sahih: al-Albani · Englische Übersetzung (Ahmad Hasan)", // ADHAN 3
        ),
        "es" to listOf(
            "Sahih al-Bujari 1145 · Sahih Muslim 758a · Agreed upon · Traducción al inglés (Muhsin Khan)", // LAST_THIRD 1
            "Jami’ at-Tirmidhi 3499 · Bueno (hasan): at-Tirmidhi, al-Albani · Traducción al inglés (Darussalam)", // LAST_THIRD 2
            "Sunan An-Nasa’i 1389 · Sunan Abi Dawud 1048 · Auténtico: al-Albani · Traducción al inglés (Darussalam)", // FRIDAY 2
            "Sahih Muslim 853 · Traducción al inglés (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Jami’ at-Tirmidhi 3513 · Sahih: al-Albani, without “karīm” as he established · Traducción al inglés (Darussalam)", // LAST_TEN 2
            "Sahih al-Jami’ 3030 · Auténtico: al-Albani", // FASTING 1
            "Sunan Abi Dawud 521 · Jami’ at-Tirmidhi 212 · Auténtico: al-Albani · Traducción al inglés (Ahmad Hasan)", // ADHAN 1
            "Sunan Abi Dawud 2540 · Sahih, without its addition on rain: al-Albani · Traducción al inglés (Ahmad Hasan)", // ADHAN 2
            "Sunan Abi Dawud 524 · Hasan sahih: al-Albani · Traducción al inglés (Ahmad Hasan)", // ADHAN 3
        ),
        "fr" to listOf(
            "Sahîh Al Bukhârî 1145 · Sahîh Muslim 758a · Agreed upon · Traduction anglaise (Muhsin Khan)", // LAST_THIRD 1
            "Sunan At-Tirmidhî 3499 · Bon\u00A0: At-Tirmidhî, Al Albânî · Traduction anglaise (Darussalam)", // LAST_THIRD 2
            "Sunan an-Nasa’i 1389 · Sunan Abû Dâwud 1048 · Authentique\u00A0: Al Albânî · Traduction anglaise (Darussalam)", // FRIDAY 2
            "Sahîh Muslim 853 · Traduction anglaise (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Sunan At-Tirmidhî 3513 · Sahih: al-Albani, without “karīm” as he established · Traduction anglaise (Darussalam)", // LAST_TEN 2
            "Sahîh Al Jâmi' 3030 · Authentique\u00A0: Al Albânî", // FASTING 1
            "Sunan Abû Dâwud 521 · Sunan At-Tirmidhî 212 · Authentique\u00A0: Al Albânî · Traduction anglaise (Ahmad Hasan)", // ADHAN 1
            "Sunan Abû Dâwud 2540 · Sahih, without its addition on rain: al-Albani · Traduction anglaise (Ahmad Hasan)", // ADHAN 2
            "Sunan Abû Dâwud 524 · Hasan sahih: al-Albani · Traduction anglaise (Ahmad Hasan)", // ADHAN 3
        ),
        "in" to listOf(
            "Shahih Bukhari 1145 · Shahih Muslim 758a · Muttafaq 'alaih · Terjemahan bahasa Inggris (Muhsin Khan)", // LAST_THIRD 1
            "Sunan At-Tirmidzi 3499 · Hasan: Tirmidzi, Al-Albani · Terjemahan bahasa Inggris (Darussalam)", // LAST_THIRD 2
            "Sunan an-Nasa'i 1389 · Sunan Abi Dawud 1048 · Shahih: Al-Albani · Terjemahan bahasa Inggris (Darussalam)", // FRIDAY 2
            "Shahih Muslim 853 · Terjemahan bahasa Inggris (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Sunan At-Tirmidzi 3513 · Sahih: al-Albani, without “karīm” as he established · Terjemahan bahasa Inggris (Darussalam)", // LAST_TEN 2
            "Sahih al-Jami’ 3030 · Shahih: Al-Albani", // FASTING 1
            "Sunan Abi Dawud 521 · Sunan At-Tirmidzi 212 · Shahih: Al-Albani · Terjemahan bahasa Inggris (Ahmad Hasan)", // ADHAN 1
            "Sunan Abi Dawud 2540 · Sahih, without its addition on rain: al-Albani · Terjemahan bahasa Inggris (Ahmad Hasan)", // ADHAN 2
            "Sunan Abi Dawud 524 · Hasan sahih: al-Albani · Terjemahan bahasa Inggris (Ahmad Hasan)", // ADHAN 3
        ),
        "ms" to listOf(
            "Sahih al-Bukhari 1145 · Sahih Muslim 758a · Muttafaqun ‘Alaih · Terjemahan bahasa Inggeris (Muhsin Khan)", // LAST_THIRD 1
            "Sunan al-Tirmidhi 3499 · Hasan: al-Tirmizi, al-Albani · Terjemahan bahasa Inggeris (Darussalam)", // LAST_THIRD 2
            "Sunan an-Nasa’i 1389 · Sunan Abi Dawud 1048 · Sahih: al-Albani · Terjemahan bahasa Inggeris (Darussalam)", // FRIDAY 2
            "Sahih Muslim 853 · Terjemahan bahasa Inggeris (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Sunan al-Tirmidhi 3513 · Sahih: al-Albani, without “karīm” as he established · Terjemahan bahasa Inggeris (Darussalam)", // LAST_TEN 2
            "Sahih al-Jami’ 3030 · Sahih: al-Albani", // FASTING 1
            "Sunan Abi Dawud 521 · Sunan al-Tirmidhi 212 · Sahih: al-Albani · Terjemahan bahasa Inggeris (Ahmad Hasan)", // ADHAN 1
            "Sunan Abi Dawud 2540 · Sahih, without its addition on rain: al-Albani · Terjemahan bahasa Inggeris (Ahmad Hasan)", // ADHAN 2
            "Sunan Abi Dawud 524 · Hasan sahih: al-Albani · Terjemahan bahasa Inggeris (Ahmad Hasan)", // ADHAN 3
        ),
        "ru" to listOf(
            "«Сахих» аль-Бухари 1145 · «Сахих» Муслима 758a · Agreed upon · Английский перевод (Muhsin Khan)", // LAST_THIRD 1
            "«Сунан» ат-Тирмизи 3499 · Хороший: ат-Тирмизи, аль-Альбани · Английский перевод (Darussalam)", // LAST_THIRD 2
            "«Сунан» ан-Насаи 1389 · «Сунан» Абу Дауда 1048 · Достоверный: аль-Альбани · Английский перевод (Darussalam)", // FRIDAY 2
            "«Сахих» Муслима 853 · Английский перевод (Abdul Hamid Siddiqui)", // FRIDAY 3
            "«Сунан» ат-Тирмизи 3513 · Sahih: al-Albani, without “karīm” as he established · Английский перевод (Darussalam)", // LAST_TEN 2
            "Sahih al-Jami’ 3030 · Достоверный: аль-Альбани", // FASTING 1
            "«Сунан» Абу Дауда 521 · «Сунан» ат-Тирмизи 212 · Достоверный: аль-Альбани · Английский перевод (Ahmad Hasan)", // ADHAN 1
            "«Сунан» Абу Дауда 2540 · Sahih, without its addition on rain: al-Albani · Английский перевод (Ahmad Hasan)", // ADHAN 2
            "«Сунан» Абу Дауда 524 · Hasan sahih: al-Albani · Английский перевод (Ahmad Hasan)", // ADHAN 3
        ),
        "tr" to listOf(
            "Sahih-i Buhârî 1145 · Sahih-i Müslim 758a · Muttefekun aleyh · İngilizce çeviri (Muhsin Khan)", // LAST_THIRD 1
            "Sünen-i Tirmizî 3499 · Hasen: Tirmizî, Elbânî · İngilizce çeviri (Darussalam)", // LAST_THIRD 2
            "Sünen-i Nesâî 1389 · Sünen-i Ebî Dâvûd 1048 · Sahih: Elbânî · İngilizce çeviri (Darussalam)", // FRIDAY 2
            "Sahih-i Müslim 853 · İngilizce çeviri (Abdul Hamid Siddiqui)", // FRIDAY 3
            "Sünen-i Tirmizî 3513 · Sahih: al-Albani, without “karīm” as he established · İngilizce çeviri (Darussalam)", // LAST_TEN 2
            "Sahîhu'l-Câmi' 3030 · Sahih: Elbânî", // FASTING 1
            "Sünen-i Ebî Dâvûd 521 · Sünen-i Tirmizî 212 · Sahih: Elbânî · İngilizce çeviri (Ahmad Hasan)", // ADHAN 1
            "Sünen-i Ebî Dâvûd 2540 · Sahih, without its addition on rain: al-Albani · İngilizce çeviri (Ahmad Hasan)", // ADHAN 2
            "Sünen-i Ebî Dâvûd 524 · Hasan sahih: al-Albani · İngilizce çeviri (Ahmad Hasan)", // ADHAN 3
        ),
        "ur" to listOf(
            "صحیح بخاری 1145 · صحیح مسلم 758 · متفق علیہ · انگریزی ترجمہ (محسن خان)", // LAST_THIRD 1
            "جامع ترمذی 3499 · حسن: ترمذی، البانی · انگریزی ترجمہ (دار السلام)", // LAST_THIRD 2
            "سنن نسائی 1389 · سنن ابی داود 1048 · صحیح: البانی · انگریزی ترجمہ (دار السلام)", // FRIDAY 2
            "صحیح مسلم 853 · انگریزی ترجمہ (عبد الحمید صدیقی)", // FRIDAY 3
            "جامع ترمذی 3513 · صحيح: الألباني، دون «كريم» كما بيّن · انگریزی ترجمہ (دار السلام)", // LAST_TEN 2
            "صحیح الجامع 3030 · صحیح: البانی", // FASTING 1
            "سنن ابی داود 521 · جامع ترمذی 212 · صحیح: البانی · انگریزی ترجمہ (Ahmad Hasan)", // ADHAN 1
            "سنن ابی داود 2540 · صحيح دون «ووقت المطر»: الألباني · انگریزی ترجمہ (Ahmad Hasan)", // ADHAN 2
            "سنن ابی داود 524 · حسن صحیح: البانی · انگریزی ترجمہ (Ahmad Hasan)", // ADHAN 3
        ),
    )
    private val asked = listOf(DuaItem.LAST_THIRD to 0, DuaItem.LAST_THIRD to 1, DuaItem.FRIDAY to 1, DuaItem.FRIDAY to 2, DuaItem.LAST_TEN to 1, DuaItem.FASTING to 0,
        DuaItem.ADHAN to 0, DuaItem.ADHAN to 1, DuaItem.ADHAN to 2)

    private fun references(): List<SemanticsNode> = rule.onAllNodes(hasTestTag("dua_reference"), useUnmergedTree = true).fetchSemanticsNodes()
    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
    private fun SemanticsNode.laid() = mutableListOf<TextLayoutResult>().also { config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.single()

    @Test fun theLineUnderEveryHadith() {
        h.fontScale = 1.3f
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
                wrong += look("$l, $i", got, l, width, latin)
            }
            for (e in IslamicEvent.entries) {
                item = null; day = e; rule.waitForIdle()
                val got = references()
                assertEquals("$l, $e: a line under every hadith", e.evidence.size, got.size)
                wrong += look("$l, $e", got, l, width, latin)
            }
        }
        // Urdu, right to left: each part begins to the right of the next, and each number stands to the left of its book.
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
            val book = x("صحیح بخاری"); val place = x(number); val next = x("صحیح مسلم")
            assertTrue("the first book stands on one line with its number: \"$t\"", book.isNotEmpty())
            if (place.max() >= book.min()) wrong += "ur, $digits: the number is not to the left of its book in \"$t\""
            if (next.isNotEmpty() && next.max() >= place.min()) wrong += "ur, $digits: the second book is not to the left of the first one's number in \"$t\""
            // The number itself reads from its first digit, at the left, to its last.
            if (place != place.sorted()) wrong += "ur, $digits: the digits of $number are out of order: $place"
        }
        assertTrue("${wrong.size} wrong:\n" + wrong.distinct().joinToString("\n"), wrong.isEmpty())
    }

    /** The lines [got] on the screen now: whole, inside the screen; in Urdu no Latin letter but Ahmad Hasan's name. */
    private fun look(where: String, got: List<SemanticsNode>, l: String, width: Float, latin: Regex): List<String> = buildList {
        for (n in got) {
            val t = n.words(); val laid = n.laid()
            if (l == "ur" && latin.containsMatchIn(t.replace("(Ahmad Hasan)", ""))) add("$where: a Latin letter in \"$t\"")
            if (laid.multiParagraph.didExceedMaxLines || (0 until laid.lineCount).any { laid.isLineEllipsized(it) }) add("$where: cut short: \"$t\"")
            if ((0 until laid.lineCount - 1).any { i -> laid.getLineEnd(i).let { e -> e in 1 until t.length && t[e - 1].isLetterOrDigit() && t[e].isLetterOrDigit() } }) add("$where: torn inside a word: \"$t\"")
            if ((0 until laid.lineCount).any { laid.getLineLeft(it) < -1f || laid.getLineRight(it) > n.size.width + 1f }) add("$where: past its box: \"$t\"")
            if (n.positionInRoot.x < 0f || n.positionInRoot.x + n.size.width > width) add("$where: past the screen's edge: \"$t\"")
            if (laid.size.height > n.size.height + 1) add("$where: lines cut off: \"$t\"")
        }
    }
}
