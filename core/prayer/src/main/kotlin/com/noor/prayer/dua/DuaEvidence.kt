package com.noor.prayer.dua

/**
 * (0.27) The evidence the app shows for each time of du'a: the hadith in Arabic exactly as two independent checks
 * copied it (with its harakat), the reference, the grading and its grader, and, where one exists, a published English
 * translation quoted as published (never written or reworded by Minhad: the owner, 28 November 2026). Every item, its
 * sources and what was left out are in docs/DUA_TIMES.md, the owner's review document; change the two together.
 */

/**
 * (25 December 2026, approved by the owner) The scholars who compiled the books and who graded the hadiths. Their names in
 * the nine languages besides English and Arabic, and the grades' words ([GradeWord]), are those printed there by Islamic
 * publishers and reference works, for the man himself (not inside his book's title: "أبو داود", "Abu Dawud"), each
 * compared letter by letter with its page (docs/DUA_TIMES.md, section 9). None is Minhad's own.
 */
enum class Scholar(val en: String, val ar: String, private vararg val names: Pair<String, String>) {
    BUKHARI("al-Bukhari", "البخاري",
        "bn" to "বুখারী", "de" to "al-Bukhari", "es" to "al-Bujari", "fr" to "Al Bukhârî", "in" to "al-Bukhari",
        "ms" to "al-Bukhari", "ru" to "аль-Бухари", "tr" to "Buhârî", "ur" to "بخاری"),
    MUSLIM("Muslim", "مسلم",
        "bn" to "মুসলিম", "de" to "Muslim", "es" to "Muslim", "fr" to "Muslim", "in" to "Muslim", "ms" to "Muslim",
        "ru" to "Муслим", "tr" to "Müslim", "ur" to "مسلم"),
    ABU_DAWUD("Abu Dawud", "أبو داود",
        "bn" to "আবু দাউদ", "de" to "Abu Dawud", "es" to "Abu Dawud", "fr" to "Abû Dâwud", "in" to "Abu Dawud",
        "ms" to "Abu Daud", "ru" to "Абу Дауд", "tr" to "Ebû Dâvûd", "ur" to "ابو داود"),
    TIRMIDHI("at-Tirmidhi", "الترمذي",
        "bn" to "তিরমিযী", "de" to "at-Tirmidhi", "es" to "at-Tirmidhi", "fr" to "At-Tirmidhî", "in" to "Tirmidzi",
        "ms" to "al-Tirmizi", "ru" to "ат-Тирмизи", "tr" to "Tirmizî", "ur" to "ترمذی"),
    NASAI("an-Nasa’i", "النسائي",
        "bn" to "নাসাঈ", "de" to "an-Nasai", "es" to "an-Nasa’i", "fr" to "An-Nassâ'î", "in" to "Nasa’i",
        "ms" to "al-Nasa’i", "ru" to "ан-Насаи", "tr" to "Nesâî", "ur" to "نسائی"),
    /** (Malay: the English spelling, unchanged; the Malay page read prints it with the scholars' marks, "Al-Albānī".) */
    ALBANI("al-Albani", "الألباني",
        "bn" to "আলবানী", "de" to "al-Albani", "es" to "al-Albani", "fr" to "Al Albânî", "in" to "Al-Albani",
        "ms" to "al-Albani", "ru" to "аль-Альбани", "tr" to "Elbânî", "ur" to "البانی"),
    ;

    /** The scholar's name in the language [tag] (`Lang.tag`), as it stands inside a sentence there ("al-Bukhari"). */
    fun name(tag: String): String = published(tag, en, ar, names) ?: en
}

/** A name in the language [tag]: English, Arabic, or the published one among [names]; null where no page confirmed one. */
private fun published(tag: String, en: String, ar: String, names: Array<out Pair<String, String>>): String? = when (tag) {
    "en" -> en
    "ar" -> ar
    else -> names.firstOrNull { it.first == tag }?.second
}

/**
 * The book a hadith is in, and who compiled it. (The owner, 25 December 2026: "don't mention the book name, but keep the
 * stuff like al-Bukhari and Muslim, stuff like that, and of course the number.") No screen shows or speaks the book's title
 * ([en], [ar]): a hadith is "Al-Bukhari 614", by its compiler ([by]) and its number. The titles stay here and in
 * docs/DUA_TIMES.md, so that every text can still be traced to its book.
 */
enum class Book(val en: String, val ar: String, val by: Scholar) {
    BUKHARI("Sahih al-Bukhari", "صحيح البخاري", Scholar.BUKHARI),
    MUSLIM("Sahih Muslim", "صحيح مسلم", Scholar.MUSLIM),
    ABU_DAWUD("Sunan Abi Dawud", "سنن أبي داود", Scholar.ABU_DAWUD),
    TIRMIDHI("Jami’ at-Tirmidhi", "جامع الترمذي", Scholar.TIRMIDHI),
    NASAI("Sunan an-Nasa’i", "سنن النسائي", Scholar.NASAI),
    /** al-Albani's Sahih al-Jami' as-Saghir: no published English translation. */
    SAHIH_JAMI("Sahih al-Jami’", "صحيح الجامع", Scholar.ALBANI),
}

/** A hadith's place: the book and its number as sunnah.com numbers it ([letter]: Muslim's sub-numbers, 758a). */
data class Source(val book: Book, val number: Int, val letter: String = "")

/**
 * Who made the published English translation (as sunnah.com and the open hadith dataset carry it). (25 December 2026) [ur]:
 * the name as Urdu pages print it (docs/DUA_TIMES.md, section 9); the other languages name them as their books do.
 */
enum class Translator(val en: String, private val ur: String? = null) {
    MUHSIN_KHAN("Muhsin Khan", "محسن خان"),
    SIDDIQUI("Abdul Hamid Siddiqui", "عبد الحمید صدیقی"),
    /** (No Urdu page was found that ties an Urdu spelling to this translator: his credit stays, as his book has it.) */
    AHMAD_HASAN("Ahmad Hasan"),
    DARUSSALAM("Darussalam", "دار السلام"),
    ;

    /** The translator's name on a screen in the language [tag] (`Lang.tag`). */
    fun name(tag: String): String = if (tag == "ur") ur ?: en else en
}

/** A grade's word, as it stands inside a line (its first letter small where the language writes it so). */
enum class GradeWord(val en: String, val ar: String, private vararg val names: Pair<String, String>) {
    AGREED("Agreed upon", "متفق عليه",
        "in" to "Muttafaq 'alaih", "ms" to "Muttafaqun ‘Alaih", "tr" to "Muttefekun aleyh", "ur" to "متفق علیہ"),
    SAHIH("Sahih", "صحيح",
        "bn" to "সহীহ", "de" to "authentisch (sahih)", "es" to "auténtico", "fr" to "authentique", "in" to "shahih",
        "ms" to "sahih", "ru" to "достоверный", "tr" to "sahih", "ur" to "صحیح"),
    HASAN("Hasan", "حسن",
        "bn" to "হাসান", "de" to "gut (hasan)", "es" to "bueno (hasan)", "fr" to "bon", "in" to "hasan", "ms" to "hasan",
        "ru" to "хороший", "tr" to "hasen", "ur" to "حسن"),
    HASAN_SAHIH("Hasan sahih", "حسن صحيح",
        "bn" to "হাসান সহীহ", "de" to "hasan sahih", "es" to "hasan sahih", "ms" to "hasan sahih", "ur" to "حسن صحیح"),
    ;

    /** The word in the language [tag] (`Lang.tag`), or null where no page confirmed one. */
    fun name(tag: String): String? = published(tag, en, ar, names)
}

/**
 * The grading and who gave it, in English and Arabic; in the other languages put together from its [word] and the [scholars]
 * who gave it. (IN_BUKHARI and IN_MUSLIM are not shown: the reference already says it.)
 */
enum class Grade(val en: String, val ar: String, private val word: GradeWord? = null, private vararg val scholars: Scholar) {
    AGREED("Agreed upon", "متفق عليه", GradeWord.AGREED),
    IN_BUKHARI("In Sahih al-Bukhari", "رواه البخاري"),
    IN_MUSLIM("In Sahih Muslim", "رواه مسلم"),
    SAHIH_ALBANI("Sahih: al-Albani", "صحيح: الألباني", GradeWord.SAHIH, Scholar.ALBANI),
    HASAN_SAHIH_ALBANI("Hasan sahih: al-Albani", "حسن صحيح: الألباني", GradeWord.HASAN_SAHIH, Scholar.ALBANI),
    HASAN_ALBANI("Hasan: al-Albani", "حسن: الألباني", GradeWord.HASAN, Scholar.ALBANI),
    HASAN_TIRMIDHI_ALBANI("Hasan: at-Tirmidhi, al-Albani", "حسن: الترمذي، الألباني", GradeWord.HASAN, Scholar.TIRMIDHI, Scholar.ALBANI),
    /** Abu Dawud 2540: al-Albani graded it sahih except its addition on rain, which the app leaves out. */
    SAHIH_WITHOUT_RAIN("Sahih, without its addition on rain: al-Albani", "صحيح دون «ووقت المطر»: الألباني"),
    /** Tirmidhi 3513: shown without «كريم», which al-Albani showed is a copyist's addition (as-Silsilah as-Sahihah). */
    SAHIH_WITHOUT_KARIM("Sahih: al-Albani, without “karīm” as he established", "صحيح: الألباني، دون «كريم» كما بيّن"),
    ;

    /**
     * (25 December 2026) The grading in the language [tag] (`Lang.tag`): "Sahih: al-Albani", "Authentique : Al Albânî"; without
     * the scholar the line has already [named] ("Al-Albani 3030 · Sahih"). Always wholly in one language: where no page
     * confirmed its word, and for the two that say what the grading leaves out (no publisher words them), all of it is in
     * English; in Urdu, whose screens have no Latin letters, in Minhad's own Arabic wording, unchanged.
     */
    fun name(tag: String, named: Scholar? = null): String {
        val rtl = tag == "ar" || tag == "ur"
        val said = word?.name(tag) ?: return if (rtl) ar else en
        val by = scholars.filter { it != named }.joinToString(if (rtl) "، " else ", ") { it.name(tag) }
        // (It begins its part of the line: a capital, where the script has them. French sets a no-break space before its colon.)
        return said.replaceFirstChar { it.titlecase() } + if (by.isEmpty()) "" else (if (tag == "fr") "\u00A0: " else ": ") + by
    }
}

/** How a text stands among the item's evidence. */
enum class Role {
    /** The evidence. */
    TEXT,
    /** Another wording of the same hadith. */
    WORDING,
    /** Another view of the scholars, with its text. */
    VIEW,
}

/**
 * One text. [chainAr] says whose words they are (a label written by Minhad, not part of the hadith); [arabic] is the
 * text as the checks copied it; [english] the published translation ([translator]), or null where there is none.
 * [excerpt]: only part of the hadith is quoted in Arabic, its beginning left out (the app shows "…" before it);
 * [englishExcerpt]: and in English. (0.30) [trails], [englishTrails]: its end is left out (the app shows "…" after it).
 */
data class Evidence(
    val sources: List<Source>,
    val chainAr: String,
    val arabic: String,
    val english: String?,
    val translator: Translator?,
    val grade: Grade,
    val role: Role = Role.TEXT,
    val excerpt: Boolean = false,
    val englishExcerpt: Boolean = excerpt,
    val trails: Boolean = false,
    val englishTrails: Boolean = trails,
)

/** What the page shows, each with its evidence. */
enum class DuaItem {
    LAST_THIRD, MIDNIGHT, DAWUD, FRIDAY, ARAFAH, LAST_TEN, FASTING, ADHAN, AFTER_PRAYER, PROSTRATION,
    /** (0.37) The du'a after the Adhan, shown on the Adhan's ringing screen as the Adhan ends ([DuaEvidence.adhanDua]). */
    AFTER_ADHAN;

    val evidence: List<Evidence> get() = DuaEvidence.of(this)

    companion object {
        fun of(kind: DuaTime): DuaItem = when (kind) {
            DuaTime.LAST_THIRD -> LAST_THIRD
            DuaTime.FRIDAY_AFTER_ASR -> FRIDAY
            DuaTime.ARAFAH -> ARAFAH
            DuaTime.LAST_TEN_NIGHT -> LAST_TEN
            DuaTime.FASTING -> FASTING
        }
    }
}

object DuaEvidence {
    private val descent = Evidence(
        listOf(Source(Book.BUKHARI, 1145), Source(Book.MUSLIM, 758, "a")),
        "عن أبي هريرة رضي الله عنه، عن النبي ﷺ",
        "يَنْزِلُ رَبُّنَا تَبَارَكَ وَتَعَالَى كُلَّ لَيْلَةٍ إِلَى السَّمَاءِ الدُّنْيَا حِينَ يَبْقَى ثُلُثُ اللَّيْلِ الآخِرُ يَقُولُ مَنْ يَدْعُونِي فَأَسْتَجِيبَ لَهُ مَنْ يَسْأَلُنِي فَأُعْطِيَهُ مَنْ يَسْتَغْفِرُنِي فَأَغْفِرَ لَهُ",
        "Narrated Abu Huraira: Allah's Messenger (ﷺ) said, \"Our Lord, the Blessed, the Superior, comes every night down on the nearest Heaven to us when the last third of the night remains, saying: \"Is there anyone to invoke Me, so that I may respond to invocation? Is there anyone to ask Me, so that I may grant him his request? Is there anyone seeking My forgiveness, so that I may forgive him?\"\"",
        Translator.MUHSIN_KHAN, Grade.AGREED,
    )

    private val heardMost = Evidence(
        listOf(Source(Book.TIRMIDHI, 3499)),
        "عن أبي أمامة رضي الله عنه",
        "قِيلَ يَا رَسُولَ اللَّهِ أَىُّ الدُّعَاءِ أَسْمَعُ قَالَ \u200F\"\u200F جَوْفُ اللَّيْلِ الآخِرُ وَدُبُرَ الصَّلَوَاتِ الْمَكْتُوبَاتِ \u200F\"\u200F",
        "Abu Umamah narrated: “It was said: ‘O Messenger of Allah, which supplication is most likely to be listened to?’ He said: ‘(During) the last part of the night, and at the end of the obligatory prayers.’”",
        Translator.DARUSSALAM, Grade.HASAN_TIRMIDHI_ALBANI,
    )

    private val ishaToMidnight = Evidence(
        listOf(Source(Book.MUSLIM, 612, "e")),
        "عن عبد الله بن عمرو رضي الله عنهما، عن النبي ﷺ",
        "وَوَقْتُ صَلاَةِ الْعِشَاءِ إِلَى نِصْفِ اللَّيْلِ",
        "and the time for the night prayer is up to the midnight",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, excerpt = true,
    )

    private val dawud = Evidence(
        listOf(Source(Book.BUKHARI, 1131), Source(Book.MUSLIM, 1159, "k")),
        "عن عبد الله بن عمرو رضي الله عنهما، عن النبي ﷺ",
        "أَحَبُّ الصَّلاَةِ إِلَى اللَّهِ صَلاَةُ دَاوُدَ عَلَيْهِ السَّلاَمُ وَأَحَبُّ الصِّيَامِ إِلَى اللَّهِ صِيَامُ دَاوُدَ وَكَانَ يَنَامُ نِصْفَ اللَّيْلِ وَيَقُومُ ثُلُثَهُ وَيَنَامُ سُدُسَهُ وَيَصُومُ يَوْمًا وَيُفْطِرُ يَوْمًا",
        "Narrated `Abdullah bin `Amr bin Al-`As: Allah's Messenger (ﷺ) told me, \"The most beloved prayer to Allah is that of David and the most beloved fasts to Allah are those of David. He used to sleep for half of the night and then pray for one third of the night and again sleep for its sixth part and used to fast on alternate days.\"",
        Translator.MUHSIN_KHAN, Grade.AGREED,
    )

    private val dawudOrder = Evidence(
        listOf(Source(Book.MUSLIM, 1159, "l")),
        "وفي رواية لمسلم",
        "كَانَ يَرْقُدُ شَطْرَ اللَّيْلِ ثُمَّ يَقُومُ ثُمَّ يَرْقُدُ آخِرَهُ يَقُومُ ثُلُثَ اللَّيْلِ بَعْدَ شَطْرِهِ",
        "for he slept for half of the night and then stood for prayer and then again slept. He prayed for one-third of the night after midnight.",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, Role.WORDING, excerpt = true,
    )

    private val fridayHour = Evidence(
        listOf(Source(Book.BUKHARI, 935), Source(Book.MUSLIM, 852, "a")),
        "عن أبي هريرة رضي الله عنه، عن النبي ﷺ، في يوم الجمعة",
        "فِيهِ سَاعَةٌ لاَ يُوَافِقُهَا عَبْدٌ مُسْلِمٌ، وَهْوَ قَائِمٌ يُصَلِّي، يَسْأَلُ اللَّهَ تَعَالَى شَيْئًا إِلاَّ أَعْطَاهُ إِيَّاهُ \u200F\"\u200F\u200F.\u200F وَأَشَارَ بِيَدِهِ يُقَلِّلُهَا",
        "Narrated Abu Huraira: Allah's Messenger (ﷺ) talked about Friday and said, \"There is an hour (opportune time) on Friday and if a Muslim gets it while praying and asks something from Allah, then Allah will definitely meet his demand.\" And he (the Prophet) pointed out the shortness of that time with his hands.",
        Translator.MUHSIN_KHAN, Grade.AGREED, excerpt = true, englishExcerpt = false,
    )

    private val fridayAfterAsr = Evidence(
        listOf(Source(Book.NASAI, 1389), Source(Book.ABU_DAWUD, 1048)),
        "عن جابر بن عبد الله رضي الله عنهما، عن النبي ﷺ",
        "يَوْمُ الْجُمُعَةِ اثْنَتَا عَشْرَةَ سَاعَةً لاَ يُوجَدُ فِيهَا عَبْدٌ مُسْلِمٌ يَسْأَلُ اللَّهَ شَيْئًا إِلاَّ آتَاهُ إِيَّاهُ فَالْتَمِسُوهَا آخِرَ سَاعَةٍ بَعْدَ الْعَصْرِ",
        "It was narrated from Jabir bin 'Abdullah that: The Messenger of Allah (ﷺ) said: \"Friday is twelve hours in which there is no Muslim slave who asks Allah (SWT) for something but He will give it to him, so seek it in the last hour after 'Asr.\"",
        Translator.DARUSSALAM, Grade.SAHIH_ALBANI,
    )

    private val fridayImam = Evidence(
        listOf(Source(Book.MUSLIM, 853)),
        "عن أبي موسى الأشعري رضي الله عنه، عن النبي ﷺ، في ساعة الجمعة",
        "هِيَ مَا بَيْنَ أَنْ يَجْلِسَ الإِمَامُ إِلَى أَنْ تُقْضَى الصَّلاَةُ",
        "It is between the time when the Imam sits down and the end of the prayer.",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, Role.VIEW,
    )

    private val arafah = Evidence(
        listOf(Source(Book.TIRMIDHI, 3585)),
        "عن عمرو بن شعيب، عن أبيه، عن جده، عن النبي ﷺ",
        "خَيْرُ الدُّعَاءِ دُعَاءُ يَوْمِ عَرَفَةَ وَخَيْرُ مَا قُلْتُ أَنَا وَالنَّبِيُّونَ مِنْ قَبْلِي لاَ إِلَهَ إِلاَّ اللَّهُ وَحْدَهُ لاَ شَرِيكَ لَهُ لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
        "Amr bin Shu`aib narrated from his father, from his grandfather, that the Prophet (ﷺ) said: “The best of supplication is the supplication of the Day of `Arafah. And the best of what I and the Prophets before me have said is: None has the right to be worshipped but Allah, Alone, without partner, to Him belongs all that exists, and to Him belongs the Praise, and He is powerful over all things.”",
        Translator.DARUSSALAM, Grade.HASAN_ALBANI,
    )

    private val qadr = Evidence(
        listOf(Source(Book.BUKHARI, 2017)),
        "عن عائشة رضي الله عنها، عن النبي ﷺ",
        "تَحَرَّوْا لَيْلَةَ الْقَدْرِ فِي الْوِتْرِ مِنَ الْعَشْرِ الأَوَاخِرِ مِنْ رَمَضَانَ",
        "Narrated `Aisha: Allah's Messenger (ﷺ) said, \"Search for the Night of Qadr in the odd nights of the last ten days of Ramadan.\"",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI,
    )

    private val qadrDua = Evidence(
        listOf(Source(Book.TIRMIDHI, 3513)),
        "عن عائشة رضي الله عنها",
        "قُلْتُ يَا رَسُولَ اللَّهِ أَرَأَيْتَ إِنْ عَلِمْتُ أَىُّ لَيْلَةٍ لَيْلَةُ الْقَدْرِ مَا أَقُولُ فِيهَا قَالَ \u200F\"\u200F قُولِي اللَّهُمَّ إِنَّكَ عَفُوٌّ تُحِبُّ الْعَفْوَ فَاعْفُ عَنِّي \u200F\"\u200F",
        "Aishah narrated: “I said: ‘O Messenger of Allah, what is your view if I know when the Night of Al-Qadr is, then what should I say in it?” He said: ‘Say: “O Allah, indeed You are Pardoning, You love pardon, so pardon me.’”",
        Translator.DARUSSALAM, Grade.SAHIH_WITHOUT_KARIM,
    )

    private val fasting = Evidence(
        listOf(Source(Book.SAHIH_JAMI, 3030)),
        "عن أبي هريرة رضي الله عنه، عن النبي ﷺ",
        "ثلاثُ دَعَواتٍ مُستجاباتٍ : دعوةُ الصائِمِ ، ودعوةُ المظلُومِ ، ودعوةُ المسافِرِ",
        null, null, Grade.SAHIH_ALBANI,
    )

    private val adhanIqamah = Evidence(
        listOf(Source(Book.ABU_DAWUD, 521), Source(Book.TIRMIDHI, 212)),
        "عن أنس بن مالك رضي الله عنه، عن النبي ﷺ",
        "لاَ يُرَدُّ الدُّعَاءُ بَيْنَ الأَذَانِ وَالإِقَامَةِ",
        "Narrated Anas ibn Malik: The supplication made between the adhan and the iqamah is not rejected.",
        Translator.AHMAD_HASAN, Grade.SAHIH_ALBANI,
    )

    private val atTheCall = Evidence(
        listOf(Source(Book.ABU_DAWUD, 2540)),
        "عن سهل بن سعد رضي الله عنه، عن النبي ﷺ",
        "ثِنْتَانِ لاَ تُرَدَّانِ، أَوْ قَلَّمَا تُرَدَّانِ \u200F:\u200F الدُّعَاءُ عِنْدَ النِّدَاءِ، وَعِنْدَ الْبَأْسِ حِينَ يُلْحِمُ بَعْضُهُمْ بَعْضًا",
        "Narrated Sahl ibn Sa'd: The Prophet (ﷺ) said: Two (prayers) are not rejected, or seldom rejected: Prayer at the time of the call to prayer, and (the prayer) at the time of fighting, when the people grapple with each other.",
        Translator.AHMAD_HASAN, Grade.SAHIH_WITHOUT_RAIN,
    )

    private val answerTheCaller = Evidence(
        listOf(Source(Book.ABU_DAWUD, 524)),
        "عن عبد الله بن عمرو رضي الله عنهما، عن النبي ﷺ",
        "قُلْ كَمَا يَقُولُونَ فَإِذَا انْتَهَيْتَ فَسَلْ تُعْطَهْ",
        "The Messenger of Allah (ﷺ) said: Say (the same words) as they say, and when you come to the end, make a petition and that will be granted to you.",
        Translator.AHMAD_HASAN, Grade.HASAN_SAHIH_ALBANI, excerpt = true,
    )

    private val prostration = Evidence(
        listOf(Source(Book.MUSLIM, 482)),
        "عن أبي هريرة رضي الله عنه، عن النبي ﷺ",
        "أَقْرَبُ مَا يَكُونُ الْعَبْدُ مِنْ رَبِّهِ وَهُوَ سَاجِدٌ فَأَكْثِرُوا الدُّعَاءَ",
        "Abu Huraira reported: The Messenger of Allah (ﷺ) said: The nearest a servant comes to his Lord is when he is prostrating himself, so make supplication (in this state).",
        Translator.SIDDIQUI, Grade.IN_MUSLIM,
    )


    /**
     * (0.37) The du'a after the Adhan and its two hadiths, read from sunnah.com's own pages on 11 December 2026
     * (https://sunnah.com/bukhari:614, https://sunnah.com/muslim:384): the Arabic of the matn exactly as the page has it
     * (its harakat, its order of marks), the published English translation the page carries. docs/DUA_TIMES.md, section 8.
     */
    private val adhanDuaHadith = Evidence(
        listOf(Source(Book.BUKHARI, 614)),
        "عن جابر بن عبد الله رضي الله عنهما، عن النبي ﷺ",
        "مَنْ قَالَ حِينَ يَسْمَعُ النِّدَاءَ اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ وَالصَّلاَةِ الْقَائِمَةِ آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ، حَلَّتْ لَهُ شَفَاعَتِي يَوْمَ الْقِيَامَةِ",
        "Narrated Jabir bin `Abdullah: Allah's Messenger (ﷺ) said, \"Whoever after listening to the Adhan says, 'Allahumma Rabba hadhihi-dda`watit-tammah, was-salatil qa'imah, ati Muhammadan al-wasilata wal-fadilah, wa b`ath-hu maqaman mahmudan-il-ladhi wa`adtahu' [O Allah! Lord of this perfect call (perfect by not ascribing partners to You) and of the regular prayer which is going to be established, give Muhammad the right of intercession and illustriousness, and resurrect him to the best and the highest place in Paradise that You promised him (of)], then my intercession for him will be allowed on the Day of Resurrection\".",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI,
    )

    private val repeatAfterTheMuezzin = Evidence(
        listOf(Source(Book.MUSLIM, 384)),
        "عن عبد الله بن عمرو رضي الله عنهما، عن النبي ﷺ",
        "إِذَا سَمِعْتُمُ الْمُؤَذِّنَ فَقُولُوا مِثْلَ مَا يَقُولُ ثُمَّ صَلُّوا عَلَىَّ فَإِنَّهُ مَنْ صَلَّى عَلَىَّ صَلاَةً صَلَّى اللَّهُ عَلَيْهِ بِهَا عَشْرًا ثُمَّ سَلُوا اللَّهَ لِيَ الْوَسِيلَةَ فَإِنَّهَا مَنْزِلَةٌ فِي الْجَنَّةِ لاَ تَنْبَغِي إِلاَّ لِعَبْدٍ مِنْ عِبَادِ اللَّهِ وَأَرْجُو أَنْ أَكُونَ أَنَا هُوَ فَمَنْ سَأَلَ لِيَ الْوَسِيلَةَ حَلَّتْ لَهُ الشَّفَاعَةُ",
        "'Abdullah b. Amr b. al-As reported Allah's Messenger (ﷺ) as saying: When you hear the Mu'adhdhin, repeat what he says, then invoke a blessing on me, for everyone who invokes a blessing on me will receive ten blessings from Allah; then beg from Allah al-Wasila for me, which is a rank in Paradise fitting for only one of Allah's servants, and I hope that I may be that one. If anyone who asks that I be given the Wasila, he will be assured of my intercession.",
        Translator.SIDDIQUI, Grade.IN_MUSLIM,
    )

    /** (0.37) The du'a itself, the words of Bukhari 614 that are said (a part of its Arabic, letter for letter: `DuaEvidenceTest`). */
    const val adhanDua = "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ وَالصَّلاَةِ الْقَائِمَةِ آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ"

    /** Their meaning, as the published English translation of Bukhari 614 (Muhsin Khan) gives it, in its brackets (a part of it, letter for letter). */
    const val adhanDuaMeaning = "O Allah! Lord of this perfect call (perfect by not ascribing partners to You) and of the regular prayer which is going to be established, give Muhammad the right of intercession and illustriousness, and resurrect him to the best and the highest place in Paradise that You promised him (of)"

    /** How the published English translation of Bukhari 614 spells the du'a in Latin letters (a part of it, letter for letter). */
    const val adhanDuaLatin = "Allahumma Rabba hadhihi-dda`watit-tammah, was-salatil qa'imah, ati Muhammadan al-wasilata wal-fadilah, wa b`ath-hu maqaman mahmudan-il-ladhi wa`adtahu"

    fun of(item: DuaItem): List<Evidence> = when (item) {
        DuaItem.LAST_THIRD -> listOf(descent, heardMost)
        DuaItem.MIDNIGHT -> listOf(ishaToMidnight)
        DuaItem.DAWUD -> listOf(dawud, dawudOrder)
        DuaItem.FRIDAY -> listOf(fridayHour, fridayAfterAsr, fridayImam)
        DuaItem.ARAFAH -> listOf(arafah)
        DuaItem.LAST_TEN -> listOf(qadr, qadrDua)
        DuaItem.FASTING -> listOf(fasting)
        DuaItem.ADHAN -> listOf(adhanIqamah, atTheCall, answerTheCaller)
        DuaItem.AFTER_PRAYER -> listOf(heardMost)
        DuaItem.PROSTRATION -> listOf(prostration)
        DuaItem.AFTER_ADHAN -> listOf(adhanDuaHadith, repeatAfterTheMuezzin)
    }
}
