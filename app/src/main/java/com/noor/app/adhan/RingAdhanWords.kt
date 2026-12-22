package com.noor.app.adhan

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.Plex
import kotlinx.coroutines.delay

/**
 * (0.37, the owner approved the preview on 11 December 2026) Where each phrase of one of Minhad's own Adhans is in its
 * file: the breaths `tools/sounds/phrases.py` found in that very recording (`voice/<name>.phr`), each "<start ms> <end ms>
 * <units>". A recording whose phrases could not be found with confidence has no file, and then no words are shown, never
 * wrong ones (19 of the 20 have them; adhan_dubai_fajr does not). A sound of the user's, and the alert sounds, never do.
 */
internal class AdhanPhrases(val breaths: List<Breath>) {
    class Breath(val startMs: Long, val endMs: Long, val units: List<String>)

    /** The breath being said at [ms], or the last one said (until the next begins); -1 before the first. */
    fun indexAt(ms: Long): Int {
        if (ms < 0) return -1
        var i = -1
        for ((k, b) in breaths.withIndex()) if (ms >= b.startMs - LEAD_MS) i = k else break
        return i
    }

    /** The end of the call: its last breath's end. */
    val endMs: Long get() = breaths.lastOrNull()?.endMs ?: 0L

    companion object {
        /** A phrase comes up a little before its voice does, as the breath is drawn. */
        const val LEAD_MS = 250L

        fun assetFor(sound: String): String = "voice/" + sound.substringAfterLast('/').substringBeforeLast('.') + ".phr"

        fun parse(text: String): AdhanPhrases? {
            val out = text.lines().filter { it.isNotBlank() }.map { line ->
                val p = line.trim().split(' ')
                if (p.size != 3) return null
                val units = p[2].split('+')
                if (units.any { it !in AdhanWords.UNITS }) return null
                val a = p[0].toLongOrNull() ?: return null; val b = p[1].toLongOrNull() ?: return null
                if (b <= a) return null
                Breath(a, b, units)
            }
            if (out.isEmpty() || out.zipWithNext().any { (x, y) -> y.startMs < x.endMs }) return null
            return AdhanPhrases(out)
        }

        /** The phrases of the bundled sound [asset] ("sounds/adhan_makkah.ogg"), if it has them; null for anything else. */
        fun load(context: Context, asset: String?): AdhanPhrases? {
            if (asset == null || !asset.startsWith("sounds/adhan_")) return null
            return runCatching { context.assets.open(assetFor(asset)).bufferedReader().use { parse(it.readText()) } }.getOrNull()
        }
    }
}

/**
 * (16 December 2026, the owner: "when the muezzin says Allahu Akbar, after he finished saying Allahu Akbar, then you say
 * Allahu Akbar, not as he's saying it ... why is the section that says 'say this' appeared for only a short period of
 * time that is not even enough to read it?") When each thing shows, as a plan over the sound's own time (ms):
 * - the phrase he is saying: from its start ([AdhanPhrases.LEAD_MS] early, so its fade is done as his voice begins)
 *   until the next phrase starts;
 * - "Say" (the listener's reply, Sahih Muslim 385): from the moment he has FINISHED the phrase (its end: the end of his
 *   voice, measured in the recording, docs/SOUNDS.md) until he starts the next one, and never for less than the time
 *   it takes to read ([holdMs]). If he starts the next phrase sooner, the reply stays over his next words until that
 *   time, and the next reply takes its place in a cross-fade.
 * After the sound has stopped ([Plan]'s `soundEnd`: where it stopped, by itself or by "Stop after"), no phrase that had
 * not begun shows; a phrase cut short has no reply (he did not finish it); the reply on screen keeps its time; and only
 * then the du'a after the Adhan ([Plan.duaFrom]).
 */
internal object AdhanSay {
    /** The fades of the reply and of the phrase: soft, never a flash. */
    const val FADE_MS = 250L
    /** The least a reply stays, however short: time to see it, read it and say it. */
    const val LEAST_MS = 2_500L
    /** The most the reading time asks for (the reply also stays until the next phrase, whatever this is). */
    const val MOST_MS = 6_000L
    /** (A design choice: about three words a second, the pace subtitles are usually timed to, after a moment to find it.) */
    const val PER_WORD_MS = 330L
    const val FIND_MS = 600L

    /** How long a reply of [words] words needs on the screen. */
    fun holdMs(words: Int): Long = (FIND_MS + PER_WORD_MS * words).coerceIn(LEAST_MS, MOST_MS)

    /**
     * The words' clock: [ms], the sound's place now ([RingState.soundClockAt]: the player's own position, read four times
     * a second, carried on between readings), but never back by less than 2 s from [last], where the words already are.
     * Between two readings the guess runs on at the wall clock's pace; a player running slow is then read a little
     * behind it, and the words wait for it rather than take a reply away and bring it back (a flicker). A real jump back
     * (the sound begun again) is followed. Below 0: not known.
     */
    fun forward(last: Long, ms: Long): Long = if (ms < 0) -1L else if (last >= 0 && ms in last - 2_000 until last) last else ms

    /** The words the reply's pane shows for [b] in [lang] (as [SayBox] draws them): its reply, and its meaning where shown. */
    fun shownWords(b: AdhanPhrases.Breath, lang: String): Int {
        val s = AdhanWords.said(b, lang)
        fun count(t: String?) = t?.split(' ', ' ')?.count { w -> w.any { it.isLetter() } } ?: 0
        return when (lang) {
            "ar" -> count(s.replyAr)
            "ur" -> count(s.replyAr) + count(s.replyMeaning)
            else -> count(s.replyLatin) + count(s.replyMeaning)
        }
    }

    fun plan(phrases: AdhanPhrases, lang: String): Plan = Plan(phrases, phrases.breaths.map { holdMs(shownWords(it, lang)) })

    /** [hold]: each breath's reply's least time on screen (ms). */
    class Plan(val phrases: AdhanPhrases, val hold: List<Long>) {
        private val b get() = phrases.breaths

        /** Until when breath [k]'s reply stays: the next phrase's start, or its reading time if that is later. */
        fun until(k: Int, soundEnd: Long = Long.MAX_VALUE): Long {
            val next = b.getOrNull(k + 1)?.startMs?.takeIf { it < soundEnd }
            return maxOf(next ?: 0L, b[k].endMs + hold[k])
        }

        /** The phrase on screen at [t] (the sound's time; past its end the clock runs on), -1 before the first. */
        fun phraseAt(t: Long, soundEnd: Long = Long.MAX_VALUE): Int {
            if (t < 0) return -1
            var i = -1
            for ((k, x) in b.withIndex()) if (t >= x.startMs - AdhanPhrases.LEAD_MS && x.startMs < soundEnd) i = k else break
            return i
        }

        /** The breath whose reply shows at [t], -1: none. Only a phrase he finished; the latest of them. */
        fun replyAt(t: Long, soundEnd: Long = Long.MAX_VALUE): Int {
            if (t < 0) return -1
            var k = -1
            for ((i, x) in b.withIndex()) if (x.endMs <= t && x.endMs <= soundEnd) k = i else if (x.startMs > t) break
            return if (k >= 0 && t < until(k, soundEnd)) k else -1
        }

        /** When (the sound's time) the du'a may come, the sound having stopped at [soundEnd]: then, or once the reply on screen has had its time. */
        fun duaFrom(soundEnd: Long): Long {
            val k = b.indexOfLast { it.endMs <= soundEnd }
            return if (k < 0) soundEnd else maxOf(soundEnd, until(k, soundEnd))
        }
    }
}

/**
 * (0.37) The Adhan's words, as the ringing screen shows them: each phrase's Arabic, its Latin spelling, and, where a
 * published translation gives it, its meaning; and what the listener says back (Sahih Muslim 384 and 385: the same
 * words, and at both «حي على» «لا حول ولا قوة إلا بالله»).
 *
 * The meanings are never Minhad's own. English: HadeethEnc's published translation of Muslim 385
 * ([PublishedHadith.muslim385], each a part of it), except two: the reply at «حي على» in the owner's chosen words (11
 * December 2026: "Lā ḥawla wa lā quwwata illā billāh" / "There is no might nor power except with Allah"), and Fajr's
 * «الصلاة خير من النوم», which Muslim 385 does not have: "Prayer is better than sleep", Sunan Abi Dawud 500 as sunnah.com
 * publishes it (tr. Ahmad Hasan). German: every phrase is in HadeethEnc's German Muslim 385 (Fajr's is not). Russian: the
 * reply «لا حول ولا قوة إلا بالله» is translated in the hadith itself.
 *
 * (15 December 2026) Where a language's translation of the hadith spells the phrases out (Bengali, Spanish, Indonesian,
 * Russian, Turkish, Urdu), HadeethEnc's explanation on the same page often gives a phrase's meaning
 * ([PublishedExplanation]): a meaning is taken from there ([explained]) only where it is published as the translation of
 * that very phrase, copied exactly (only the quotation marks or brackets around it and a closing full stop or "!" left
 * out); never where the explanation says it in other, longer words (most of the takbir, the testimonies and the reply
 * there), and never moved from one phrase to another. Each language's gaps stay without a meaning (docs/DUA_TIMES.md
 * section 8 lists them). French and Malay: HadeethEnc has no Muslim 385 in either; they have no meaning. Fajr's phrase:
 * English only. `AdhanWordsTest` holds every meaning to its published text.
 */
internal object AdhanWords {
    class Unit(val ar: String, val latin: String)

    private const val TAKBIR = "اللَّهُ أَكْبَرُ"
    val units: Map<String, Unit> = mapOf(
        "T" to Unit(TAKBIR, "Allāhu akbar"),
        "S1" to Unit("أَشْهَدُ أَنْ لَا إِلٰهَ إِلَّا اللَّهُ", "Ashhadu an lā ilāha illā-llāh"),
        "S2" to Unit("أَشْهَدُ أَنَّ مُحَمَّدًا رَسُولُ اللَّهِ", "Ashhadu anna Muḥammadan rasūlu-llāh"),
        "H1" to Unit("حَيَّ عَلَى الصَّلَاةِ", "Ḥayya ʿala-ṣ-ṣalāh"),
        "H2" to Unit("حَيَّ عَلَى الْفَلَاحِ", "Ḥayya ʿala-l-falāḥ"),
        "F" to Unit("الصَّلَاةُ خَيْرٌ مِنَ النَّوْمِ", "Aṣ-ṣalātu khayrun mina-n-nawm"),
        "L" to Unit("لَا إِلٰهَ إِلَّا اللَّهُ", "Lā ilāha illā-llāh"),
    )
    val UNITS: Set<String> get() = units.keys
    /** The reply at both «حي على» (Muslim 385). */
    val HAWL = Unit("لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", "Lā ḥawla wa lā quwwata illā billāh")

    /** The meanings, by language (Android's code) and unit ("HAWL": the reply at «حي على»). See the class's note. */
    val meanings: Map<String, Map<String, String>> = mapOf(
        "en" to mapOf(
            "T" to "Allah is the Greatest",
            "S1" to "I bear witness that there is no god but Allah",
            "S2" to "I bear witness that Muhammad is the Messenger of Allah",
            "H1" to "Come to prayer",
            "H2" to "Come to success",
            "L" to "There is no god but Allah",
            "HAWL" to "There is no might nor power except with Allah",
            "F" to "Prayer is better than sleep",
        ),
        "de" to mapOf(
            "T" to "Allah ist der Größte",
            "S1" to "Ich bezeuge, dass es keinen anbetungswürdigen Gott außer Allah gibt",
            "S2" to "Ich bezeuge, dass Muhammad der Gesandte Allahs ist",
            "H1" to "Kommt zum Gebet",
            "H2" to "Kommt zum Erfolg",
            "L" to "Es gibt keinen anbetungswürdigen Gott außer Allah",
            "HAWL" to "Es gibt keine Macht und keine Kraft außer bei Allah",
        ),
        "ru" to mapOf(
            "T" to "Аллах велик",
            "S2" to "Свидетельствую, что Мухаммад — посланник Аллаха",
            "H1" to "Спешите на молитву",
            "H2" to "Спешите к успеху",
            "L" to "Нет божества, достойного поклонения, кроме Аллаха",
            "HAWL" to "Нет силы и мощи, кроме как у Аллаха",
        ),
        "in" to mapOf(
            "T" to "Allah Maha Besar",
            "S1" to "Aku bersaksi bahwa tidak ada tuhan yang benar kecuali Allah",
            "S2" to "Aku bersaksi bahwa Muḥammad adalah utusan Allah",
            "H1" to "Mari melaksanakan salat",
            "H2" to "Mari menyambut sebab-sebab kemenangan",
        ),
        "tr" to mapOf(
            "T" to "Allah en büyüktür",
            "H1" to "Haydi namaza",
            "H2" to "Haydi felaha",
            "HAWL" to "Allah'tan başka hiçbir güç ve kuvvet sahibi yoktur",
        ),
        "es" to mapOf(
            "H1" to "vengan a la oración",
            "H2" to "vengan a lo que es causa del éxito",
        ),
        "bn" to mapOf(
            "H1" to "তোমরা সালাতে আসো",
            "H2" to "সফলতার উপকরণের দিকে আসো",
        ),
        "ur" to mapOf(
            "H1" to "نماز کی طرف آؤ",
            "H2" to "کام یابی کے سبب کی جانب آؤ",
        ),
    )
    /**
     * (15 December 2026) The meanings taken from HadeethEnc's explanation of Muslim 385 ([PublishedExplanation]), by
     * language; every other is a part of the hadith's translation itself ([PublishedHadith.muslim385]) or, in English,
     * from [ownSources]. (Russian's «لا حول»: the hadith's own translation; Russian's first testimony «أشهد أن لا إله إلا
     * الله» has none: the explanation gives only «لا إله إلا الله» its meaning.)
     */
    val explained: Map<String, Set<String>> = mapOf(
        "ru" to setOf("T", "S2", "H1", "H2", "L"),
        "in" to setOf("T", "S1", "S2", "H1", "H2"),
        "tr" to setOf("T", "H1", "H2", "HAWL"),
        "es" to setOf("H1", "H2"),
        "bn" to setOf("H1", "H2"),
        "ur" to setOf("H1", "H2"),
    )
    /** The English meanings that are not parts of Muslim 385's published translation (see the class's note). */
    val ownSources = mapOf("HAWL" to "the owner's chosen wording, 11 December 2026", "F" to "Sunan Abi Dawud 500, tr. Ahmad Hasan (sunnah.com)")

    private fun meaningOf(lang: String, key: String): String? = meanings[if (lang == "id") "in" else lang]?.get(key)

    /** What one breath says and what is said back, in [lang] ("ar": the Arabic only). */
    class Said(val ar: String, val latin: String, val meaning: String?, val replyAr: String, val replyLatin: String, val replyMeaning: String?)

    fun said(b: AdhanPhrases.Breath, lang: String): Said {
        val w = b.units.map { units.getValue(it) }
        val r = b.units.map { if (it == "H1" || it == "H2") HAWL else units.getValue(it) }
        val rk = b.units.map { if (it == "H1" || it == "H2") "HAWL" else it }
        // (Urdu's meanings are joined with the Arabic comma «، », as the Arabic is: no Latin comma on an Urdu screen.)
        fun join(xs: List<String?>): String? = if (xs.any { it == null }) null else xs.joinToString(if (lang == "ur") "، " else ", ")
        return Said(
            w.joinToString("، ") { it.ar }, w.joinToString(", ") { it.latin }, join(b.units.map { meaningOf(lang, it) }),
            r.joinToString("، ") { it.ar }, r.joinToString(", ") { it.latin }, join(rk.map { meaningOf(lang, it) }),
        )
    }
}

/**
 * (0.37, the owner approved the preview: "this level of quality") The phrase being said, over the sky: its Arabic,
 * large, in the light of the sky (on one line, smaller only if it must be); under it its meaning (in Arabic nothing: it is
 * the Arabic; where no published meaning is known, its Latin spelling, but never in Urdu, which reads the Arabic); and,
 * once the muezzin has finished it, a pane of glass with "Say" and the reply: its Latin spelling, bold, and its meaning
 * (in Arabic, the Arabic reply). Each line keeps to one line, drawn smaller only when it must be: a single word never
 * goes onto a line of its own.
 * (16 December 2026) The phrase and the reply each follow [AdhanSay]'s plan, each with its own soft fade: the reply comes
 * when he has finished the phrase and stays until he begins the next (never less than its reading time), so it may
 * still stand under his next words for a moment. The phrase and the reply each keep the same place whatever they say.
 * [position]: where the sound is, ms (below 0: not known); after it has stopped, its clock running on from where it
 * stopped ([soundEnd]: there; [Long.MAX_VALUE] while it plays). [lang]: the screen's language.
 */
@Composable
internal fun LiveAdhanWords(phrases: AdhanPhrases, position: () -> Long, lang: String, modifier: Modifier = Modifier,
                            soundEnd: () -> Long = { Long.MAX_VALUE }) {
    val motion = LocalAmbientMotion.current
    val arabic = lang == "ar"
    // (15 December 2026, the coordinator: Urdu readers read the Arabic script) Urdu as Arabic: no Latin spelling ever;
    // under the Arabic, the Urdu meaning where one is published; the reply in Arabic, with its Urdu meaning if any.
    val urdu = lang == "ur"
    val plan = remember(phrases, lang) { AdhanSay.plan(phrases, lang) }
    // (A dozen times a second: only which phrase and which reply change what is drawn. The clock only goes forward: a
    // reading of the player a little behind the last guess must not take a reply away and bring it back, a flicker.)
    val now by produceState(-1 to -1, plan) {
        var last = -1L
        while (true) {
            val t = AdhanSay.forward(last, position())
            last = t
            val end = soundEnd()
            val v = plan.phraseAt(t, end) to plan.replyAt(t, end)
            // (16 December 2026) Each change, with the sound's place it was decided at (the player's own position), for
            // the device tests: they compare it with the phrase table, whatever the screen's frame rate.
            if (v != value) android.util.Log.i("NoorSay", "phrase=${v.first + 1} say=${v.second + 1} at=$t")
            value = v
            delay(80)
        }
    }
    val (index, reply) = now
    val fade = if (motion) AdhanSay.FADE_MS.toInt() else 0
    Column(modifier.testTag("ring_live_words").fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // (Fades only: no size animation, which would clip the words open from their middle, late.)
        AnimatedContent(targetState = index, label = "phrase", contentAlignment = Alignment.TopCenter,
            transitionSpec = { (fadeIn(tween(fade)) togetherWith fadeOut(tween(fade))) using null }) { i ->
            if (i < 0) { Spacer(Modifier.fillMaxWidth().height(PHRASE_BOX + if (arabic) 0.dp else UNDER_ROOM)); return@AnimatedContent }
            val s = AdhanWords.said(phrases.breaths[i], lang)
            val under = if (arabic) null else if (urdu) s.meaning else s.meaning ?: s.latin
            Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite; contentDescription = listOfNotNull(s.ar, under).joinToString(". ") },
                horizontalAlignment = Alignment.CenterHorizontally) {
                // The Arabic: in a box of its own height, standing on its foot, so the lines under it keep their places.
                Box(Modifier.fillMaxWidth().height(PHRASE_BOX).padding(horizontal = 26.dp), contentAlignment = Alignment.BottomCenter) {
                    val most = if (s.ar.length > 26) 38f else 45f
                    val d = LocalDensity.current.density
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        // (16 December 2026, the coordinator: the words on near-white cloud at Asr, and the owner refused a dark
                        // blotch behind them) The words carry their own shade, as Apple Weather's do on a bright sky: a wide, very
                        // soft one under a close one (a dark copy of the words with the wide shadow, the words themselves with the
                        // close one), so the sky behind them is barely touched. About 3:1 against the sky right round the
                        // letters on the brightest skies (the real sky's bench); until now a warm glow, which on a white sky
                        // only made the white round the letters whiter.
                        fun style(color: Color, shadow: Shadow) = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = most.sp,
                            lineHeight = (most * 1.5f).sp, color = color, textAlign = TextAlign.Center, textDirection = TextDirection.Rtl, shadow = shadow)
                        val size = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = most.sp, stepSize = 1.sp)
                        BasicText(s.ar, Modifier.fillMaxWidth().clearAndSetSemantics { }, maxLines = 1, softWrap = false,
                            style = style(NIGHT, Shadow(Color(0x8C14081E), Offset(0f, 1f * d), 16f * d)), autoSize = size)
                        BasicText(s.ar, Modifier.fillMaxWidth().testTag("ring_live_ar"), maxLines = 1, softWrap = false,
                            style = style(Color.White, Shadow(Color(0xBF14081E), Offset.Zero, 3f * d)), autoSize = size)
                    }
                }
                // (The line under it keeps its room even where a phrase has none, so the reply's pane never moves.)
                if (!arabic) Box(Modifier.fillMaxWidth().height(UNDER_ROOM), contentAlignment = Alignment.BottomCenter) {
                    if (under != null) {
                        val d = LocalDensity.current.density
                        OneLine(under, 19f, FontWeight.Medium, Color.White.copy(alpha = 0.97f), Shadow(Color(0xCC14081E), Offset.Zero, 2.5f * d),
                            Modifier.testTag("ring_live_meaning"), back = Shadow(Color(0x8014081E), Offset(0f, 1f * d), 12f * d), outer = Modifier.padding(horizontal = 12.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(if (arabic) 22.dp else 30.dp))
        // What the listener says, once he has finished the phrase (Muslim 385).
        // (16 December 2026: seen on the emulator) A fade, in its place, and nothing else: with AnimatedContent's own size
        // animation the pane grew out of nothing, clipped, and was whole only a few tenths of a second after he finished.
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.TopCenter) {
            AnimatedContent(targetState = reply, modifier = Modifier.fillMaxWidth(), label = "say", contentAlignment = Alignment.TopCenter,
                transitionSpec = { (fadeIn(tween(fade)) togetherWith fadeOut(tween(fade))) using null }) { k ->
                if (k < 0) Spacer(Modifier.fillMaxWidth().height(1.dp)) else SayBox(AdhanWords.said(phrases.breaths[k], lang), arabic, urdu)
            }
        }
    }
}

/** The pane of glass with "Say" and the reply ([urdu]: its Arabic, as in Arabic, then its Urdu meaning if one is published). */
@Composable
private fun SayBox(s: AdhanWords.Said, arabic: Boolean, urdu: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.padding(horizontal = 12.dp).widthIn(max = 366.dp).background(Color(0x4D140C20), shape).border(0.6.dp, Color(0x47FFE1B4), shape)
        .padding(horizontal = 15.dp, vertical = 11.dp).testTag("ring_say"), horizontalAlignment = Alignment.CenterHorizontally) {
        Text1(stringResource(R.string.ring_say), TextStyle(fontSize = 12.sp, letterSpacing = 2.3.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFD58F),
            shadow = Shadow(Color(0x80000000), Offset(0f, 1f), 3f)))
        // (22 December 2026, the coordinator: the label sat almost on the marks over the line below it, the shadda and
        // fatha of the Arabic and the macrons of its Latin) A little more room: more over the Arabic, whose marks stand
        // higher. In dp and the box free to grow, so nothing is cut at the largest text sizes.
        Spacer(Modifier.height(if (arabic || urdu) 9.dp else 6.dp))
        if (arabic || urdu) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BasicText(s.replyAr, Modifier.testTag("ring_say_reply"), maxLines = 1, softWrap = false,
                    style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 40.sp, color = Color(0xFFFFF6E4),
                        textAlign = TextAlign.Center, textDirection = TextDirection.Rtl, shadow = SAY_SHADOW),
                    autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = 26.sp, stepSize = 1.sp))
            }
            if (urdu) s.replyMeaning?.let {
                Spacer(Modifier.height(4.dp))
                OneLine(it, 15.2f, FontWeight.SemiBold, Color.White, SAY_SHADOW, Modifier.testTag("ring_say_meaning"))
            }
        } else {
            OneLine(s.replyLatin, 23.6f, FontWeight.Bold, Color(0xFFFFF6E4), SAY_SHADOW, Modifier.testTag("ring_say_reply"))
            s.replyMeaning?.let {
                Spacer(Modifier.height(4.dp))
                OneLine(it, 15.2f, FontWeight.SemiBold, Color.White, SAY_SHADOW, Modifier.testTag("ring_say_meaning"))
            }
        }
    }
}

@Composable
private fun Text1(text: String, style: TextStyle) = BasicText(text, style = style, maxLines = 1)

/**
 * One line, drawn smaller (to [LEAST_SP] at most) rather than broken. [back]: a second, wider shadow, under a dark copy
 * of the line (the words over the sky); [outer]: the place of both copies, [modifier] the line's own (its tag).
 */
@Composable
private fun OneLine(text: String, size: Float, weight: FontWeight, color: Color, shadow: Shadow, modifier: Modifier = Modifier,
                    back: Shadow? = null, outer: Modifier = Modifier) {
    // (At the largest text sizes the line is still one line: its size is held in dp.)
    val sp = with(LocalDensity.current) { size.dp.toSp() }
    fun style(c: Color, sh: Shadow) = TextStyle(fontSize = sp, lineHeight = sp * 1.25f, fontWeight = weight, color = c, textAlign = TextAlign.Center,
        textDirection = TextDirection.Ltr, shadow = sh)
    val auto = TextAutoSize.StepBased(minFontSize = with(LocalDensity.current) { LEAST_SP.dp.toSp() }, maxFontSize = sp, stepSize = 0.5.sp)
    if (back == null) { BasicText(text, outer.then(modifier), maxLines = 1, softWrap = false, style = style(color, shadow), autoSize = auto); return }
    Box(outer, contentAlignment = Alignment.Center) {
        BasicText(text, Modifier.clearAndSetSemantics { }, maxLines = 1, softWrap = false, style = style(NIGHT, back), autoSize = auto)
        BasicText(text, modifier, maxLines = 1, softWrap = false, style = style(color, shadow), autoSize = auto)
    }
}

private val PHRASE_BOX = 126.dp
/** The room of the line under the phrase (its meaning or its Latin spelling: 19 dp, one line). */
private val UNDER_ROOM = 32.dp
private const val LEAST_SP = 11.4f
/** The dark of the words' shade (their copy under them). */
private val NIGHT = Color(0xFF14081E)
private val SAY_SHADOW = Shadow(Color(0x8C000000), Offset(0f, 1f), 3f)
