package com.noor.app.adhan

import com.noor.alerts.AdhanService.Playing
import com.noor.alerts.AdhanService.Progress
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (16 December 2026, the owner: "after he's finished saying it, that's when the person hearing the adhan says it ...
 * the section that says 'say this' appeared for only a short period of time that is not even enough to read it ... When
 * the adhan is finished is when you show this dua.") When the reply ("Say") comes and goes ([AdhanSay]), what it says
 * (Sahih Muslim 385: the same words, and «لا حول ولا قوة إلا بالله» at both «حي على»; at Fajr's «الصلاة خير من النوم»
 * the same words), and when the du'a may come ([RingState]: only once the sound has stopped by itself).
 */
class AdhanSayTest {
    private val assets = File("src/main/assets").takeIf { it.isDirectory } ?: File("app/src/main/assets")
    private val langs = listOf("en", "ar", "in", "ms", "tr", "fr", "de", "es", "ru", "ur", "bn")

    private fun phr(text: String) = AdhanPhrases.parse(text)!!

    @Test fun theReplyComesWhenHeHasFinishedThePhrase() {
        val p = AdhanSay.plan(phr("1000 9000 T+T\n14000 22000 S1\n23000 30000 S2"), "en")
        assertEquals("nothing before the first", -1, p.replyAt(500))
        assertEquals("not while he says it", -1, p.replyAt(5_000))
        assertEquals("not a moment before its end", -1, p.replyAt(8_999))
        assertEquals("from its end", 0, p.replyAt(9_000))
        // A long pause: the reply stays until he starts the next phrase.
        assertTrue("his pause (5 s) is longer than the reading time", 9_000 + p.hold[0] < 14_000)
        assertEquals("all through his pause", 0, p.replyAt(13_999))
        assertEquals("gone as he begins the next", -1, p.replyAt(14_000))
        assertEquals(14_000, p.until(0))
        // A short pause (1 s): the reply stays its reading time, over his next words, then the next reply takes its place.
        assertEquals(1, p.replyAt(22_000))
        assertEquals("still there as he begins the next phrase", 1, p.replyAt(23_500))
        assertEquals("its whole reading time", 22_000 + p.hold[1], p.until(1))
        assertEquals(1, p.replyAt(p.until(1) - 1))
        assertEquals(-1, p.replyAt(p.until(1)))
        assertEquals(2, p.replyAt(30_000))
        // The phrase itself from its start (a breath early, its fade done as his voice begins), until the next begins.
        assertEquals(-1, p.phraseAt(1_000 - AdhanPhrases.LEAD_MS - 1))
        assertEquals(0, p.phraseAt(1_000 - AdhanPhrases.LEAD_MS))
        assertEquals(0, p.phraseAt(13_000))
        assertEquals(1, p.phraseAt(14_000))
    }

    @Test fun theReplyIsReadable() {
        // Never under 2.5 s however short; more for more words; never long beyond reason.
        assertEquals(AdhanSay.LEAST_MS, AdhanSay.holdMs(0))
        assertEquals(AdhanSay.LEAST_MS, AdhanSay.holdMs(2))
        assertTrue(AdhanSay.holdMs(14) > AdhanSay.holdMs(8))
        assertEquals(AdhanSay.MOST_MS, AdhanSay.holdMs(100))
        assertTrue(AdhanSay.LEAST_MS >= 2_500)
        // What is counted is what the pane shows: in Arabic the Arabic reply; in English its spelling and its meaning.
        val s1 = AdhanPhrases.Breath(0, 1000, listOf("S2"))
        assertEquals(5, AdhanSay.shownWords(s1, "ar")) // أشهد أن محمدا رسول الله
        assertEquals(4 + 10, AdhanSay.shownWords(s1, "en"))
        // The fades are soft: about a quarter of a second, never a flash.
        assertTrue(AdhanSay.FADE_MS in 200..400)
    }

    @Test fun whatTheListenerSays() {
        for (lang in langs) {
            for (u in listOf("H1", "H2")) {
                val s = AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf(u)), lang)
                assertEquals("$lang $u: «لا حول ولا قوة إلا بالله»", AdhanWords.HAWL.ar, s.replyAr)
                assertEquals("$lang $u", AdhanWords.HAWL.latin, s.replyLatin)
            }
            // Fajr's «الصلاة خير من النوم»: the listener says the same words (nothing else is made up).
            val f = AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf("F")), lang)
            assertEquals(AdhanWords.units.getValue("F").ar, f.replyAr)
            assertEquals(AdhanWords.units.getValue("F").latin, f.replyLatin)
            assertEquals("$lang: its meaning, where shown, is the phrase's own", f.meaning, f.replyMeaning)
            // Every other phrase: the same words as his.
            for (u in listOf("T", "S1", "S2", "L")) {
                val s = AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf(u)), lang)
                assertEquals(s.ar, s.replyAr); assertEquals(s.latin, s.replyLatin); assertEquals(s.meaning, s.replyMeaning)
            }
        }
        // Two takbirs in one breath: both, after him.
        val tt = AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf("T", "T")), "en")
        assertEquals("Allāhu akbar, Allāhu akbar", tt.replyLatin)
    }

    /** Every bundled Adhan, in every language: each reply from its phrase's end, for its reading time or to the next phrase, in one piece. */
    @Test fun everyBundledAdhanFollowsThePlan() {
        val files = File(assets, "voice").listFiles { f -> f.name.endsWith(".phr") }!!.sortedBy { it.name }
        assertEquals("all twenty Adhans have their phrases", 20, files.size)
        // (The bounds are in whole 10 ms, tools/sounds/phrase_bounds.py: the walk below steps 10 ms and meets each exactly.)
        assertTrue(files.all { f -> AdhanPhrases.parse(f.readText())!!.breaths.all { it.startMs % 10 == 0L && it.endMs % 10 == 0L } })
        var fajr = 0
        for (file in files) {
            val phrases = AdhanPhrases.parse(file.readText())!!
            val b = phrases.breaths
            if (b.any { "F" in it.units }) {
                fajr++
                assertEquals("${file.name}: Fajr's phrase twice", 2, b.count { it.units == listOf("F") })
            }
            for (lang in langs) {
                val p = AdhanSay.plan(phrases, lang)
                val shown = LongArray(b.size); val first = LongArray(b.size) { -1 }; val last = LongArray(b.size) { -1 }
                var prev = -1
                var t = 0L
                val end = b.last().endMs + 10_000
                while (t < end) {
                    val k = p.replyAt(t)
                    if (k >= 0) {
                        assertTrue("${file.name} $lang: reply $k at $t ms, before he finished it (${b[k].endMs})", t >= b[k].endMs)
                        if (first[k] < 0) first[k] = t
                        else assertEquals("${file.name} $lang: reply $k comes once, in one piece (no flicker)", prev, k)
                        last[k] = t; shown[k] += 10
                    }
                    prev = k; t += 10
                }
                for (k in b.indices) {
                    assertEquals("${file.name} $lang: reply $k starts as he ends the phrase", b[k].endMs, first[k])
                    val until = maxOf(b.getOrNull(k + 1)?.startMs ?: 0L, b[k].endMs + p.hold[k])
                    // (Cut short only by the next reply, never by anything else.)
                    val nextReplyFrom = b.getOrNull(k + 1)?.endMs ?: Long.MAX_VALUE
                    assertEquals("${file.name} $lang: reply $k stays to ${minOf(until, nextReplyFrom)}", minOf(until, nextReplyFrom), last[k] + 10)
                    assertTrue("${file.name} $lang: reply $k on screen ${shown[k]} ms, at least its reading time or until the next reply",
                        shown[k] >= minOf(p.hold[k], nextReplyFrom - b[k].endMs) - 10)
                    assertTrue("${file.name} $lang: at least 2.5 s or until the next reply", shown[k] >= minOf(AdhanSay.LEAST_MS, nextReplyFrom - b[k].endMs) - 10)
                }
            }
        }
        assertEquals("the five whole Fajr Adhans say it (their openings are the first takbirs only)", 5, fajr)
    }

    @Test fun afterTheSoundHasStopped() {
        val p = AdhanSay.plan(phr("1000 9000 T+T\n14000 22000 S1\n26000 34000 S2"), "en")
        // Played to its end, 0.3 s after his last word: the last reply keeps its time, then the du'a.
        val end = 34_300L
        assertEquals(2, p.replyAt(34_000, end))
        assertEquals(2, p.replyAt(35_000, end))
        assertEquals(34_000 + p.hold[2], p.duaFrom(end))
        assertTrue("the du'a never before the sound has stopped", p.duaFrom(end) >= end)
        // "Stop after" in the middle of the second phrase: no reply for a phrase he did not finish, nothing after it, and
        // the du'a as the sound stops (the first reply's time had run out long before).
        val cut = 18_000L
        assertEquals(1, p.phraseAt(20_000, cut))
        assertEquals("no phrase that had not begun", 1, p.phraseAt(27_000, cut))
        assertEquals("no reply to a phrase cut short", -1, p.replyAt(22_500, cut))
        assertEquals(cut, p.duaFrom(cut))
        // Stopped just after he finished a phrase: its reply keeps its time.
        assertEquals(22_000 + p.hold[1], p.duaFrom(22_200))
        assertEquals(1, p.replyAt(23_000, 22_200))
        // Stopped before a word (a short opening cut in its first breath): the du'a as it stops.
        assertEquals(500L, p.duaFrom(500))
    }

    /** [RingState]'s clock for the words: the player's place while it rings; after it has stopped by itself, on from where it stopped. */
    @Test fun theSoundsClockRunsOnAfterItsEnd() {
        val fajr = Playing("Time for Fajr", "5:12 AM · Dubai", 0L, prayer = Prayer.FAJR, asset = "sounds/adhan_makkah_fajr.ogg")
        var r = RingState()
        r.onNow(fajr, 0L, 249_200L)
        assertEquals(Long.MAX_VALUE, r.soundEnd())
        r.sample(Progress(248_900, 249_200), 249_000L)
        assertEquals(248_900L, r.soundClockAt(249_000L))
        r.onNow(null, 249_250L, 249_200L)
        assertEquals(RingPhase.ENDED, r.phase)
        assertEquals("where it stopped: its last place moved on by the time since", 249_150L, r.soundEnd())
        assertEquals(249_150L + 2_000, r.soundClockAt(249_250L + 2_000))
        // (Never past the recording's end.)
        r = RingState()
        r.onNow(fajr, 0L, 249_200L)
        r.sample(Progress(248_900, 249_200), 249_000L)
        r.onNow(null, 249_900L, 249_200L)
        assertEquals(249_200L, r.soundEnd())
        // "Stop after" (the player's own fade after the limit): where it stopped.
        r = RingState()
        r.onNow(fajr.copy(maxSeconds = 60), 0L, 249_200L)
        r.sample(Progress(61_300, 249_200), 61_400L)
        r.onNow(null, 61_600L, 249_200L)
        assertEquals(RingPhase.ENDED, r.phase)
        assertEquals(61_500L, r.soundEnd())
        // Stopped (Stop, the notification, a call): the screen goes; nothing to follow.
        r = RingState()
        r.onNow(fajr, 0L, 249_200L)
        r.sample(Progress(90_000, 249_200), 90_000L)
        r.onNow(null, 90_200L, 249_200L)
        assertEquals(RingPhase.LEAVING, r.phase)
        assertEquals(-1L, r.soundClockAt(91_000L))
        assertEquals(Long.MAX_VALUE, r.soundEnd())
        assertFalse(r.phase == RingPhase.ENDED)
    }

    /**
     * (16 December 2026, the coordinator: on an emulator the player ran 4-8 % slow) The words follow the player's own
     * position, never the time since the Adhan began: a player 8 % slow, frozen for 3 s on the way, is followed to within
     * one reading (250 ms) all through a whole Adhan, and no reply comes before the muezzin has finished his phrase.
     */
    @Test fun theWordsFollowTheSlowPlayer() {
        val makkah = AdhanPhrases.parse(File(assets, "voice/adhan_makkah.phr").readText())!!
        val plan = AdhanSay.plan(makkah, "en")
        val dhuhr = Playing("Time for Dhuhr", "12:28 PM · Dubai", 0L, prayer = Prayer.DHUHR, asset = "sounds/adhan_makkah.ogg")
        val r = RingState()
        r.onNow(dhuhr, 0L, 200_400L)
        // The player: 8 % slow, and stalled from 100 to 103 s of wall time.
        fun player(wall: Long): Long = (0.92 * (if (wall < 100_000) wall else if (wall < 103_000) 100_000 else wall - 3_000)).toLong()
        var last = -1L
        var worst = 0L
        var wall = 0L
        var at200 = -1L
        while (wall < 220_000L) {
            if (wall % 250 == 0L && wall > 0) r.sample(Progress(player(wall).toInt(), 200_400), wall)
            val t = AdhanSay.forward(last, r.soundClockAt(wall))
            if (t >= 0) {
                val truth = player(wall)
                worst = maxOf(worst, kotlin.math.abs(t - truth))
                // Never behind the player; ahead by at most one reading's guess.
                assertTrue("at $wall ms: words at $t, player at $truth", t >= truth - 1 && t - truth <= 250)
                val k = plan.replyAt(t)
                if (k >= 0) assertTrue("reply ${k + 1} at player $truth before his end ${makkah.breaths[k].endMs}",
                    truth >= makkah.breaths[k].endMs - 250)
            }
            last = t
            if (wall == 200_000L) at200 = t
            wall += 10
        }
        assertTrue("followed within $worst ms", worst <= 250)
        // After 200 s of wall time the words are where the player is (about 181 s), not at 200 s.
        assertTrue("$at200", at200 in 181_000L..181_500L)
    }
}
