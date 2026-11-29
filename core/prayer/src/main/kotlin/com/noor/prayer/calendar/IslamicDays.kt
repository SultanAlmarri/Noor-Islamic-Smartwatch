package com.noor.prayer.calendar

import com.noor.prayer.dua.Book
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.Evidence
import com.noor.prayer.dua.Grade
import com.noor.prayer.dua.Role
import com.noor.prayer.dua.Source
import com.noor.prayer.dua.Translator

/**
 * (0.30) The evidence the app shows for each of the Islamic days ([IslamicEvent]): the hadith in Arabic exactly as the
 * open hadith dataset (fawazahmed0/hadith-api, sunnah.com's text) carries it, checked a second time against a second
 * dataset taken from sunnah.com (AhmedBaset/hadith-json) and against hadithunlocked.com (sunnah.com's numbers with
 * their sub-letters, and the gradings); the reference with its grading and grader; and the published English
 * translation that sunnah.com carries, quoted as published (never written or reworded by Minhad). The texts the times
 * of du'a already show (0.27, [DuaItem]) are reused as they are. Every text, its sources and what was left out are in
 * docs/ISLAMIC_DAYS_030.md, the owner's review document; change the two together.
 */
object IslamicDays {
    /** Muslim 1134b (Ibn 'Abbas): "If I live till next year, I will fast the ninth." */
    private val ninth = Evidence(
        listOf(Source(Book.MUSLIM, 1134, "b")),
        "عن ابن عباس رضي الله عنهما، عن النبي ﷺ",
        "لَئِنْ بَقِيتُ إِلَى قَابِلٍ لأَصُومَنَّ التَّاسِعَ",
        "Abdullah b 'Abbas reported that the Messenger of Allah (ﷺ) had said: If I live till the next (year), I would definitely observe fast on the 9th",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, trails = true,
    )

    /** Muslim 1162a (Abu Qatadah), the part on Ashura. */
    private val ashuraFast = Evidence(
        listOf(Source(Book.MUSLIM, 1162, "a")),
        "عن أبي قتادة رضي الله عنه، عن النبي ﷺ",
        "وَصِيَامُ يَوْمِ عَاشُورَاءَ أَحْتَسِبُ عَلَى اللَّهِ أَنْ يُكَفِّرَ السَّنَةَ الَّتِي قَبْلَهُ",
        "and I seek from Allah that fasting on the day of Ashura may atone for the sins of the preceding year.",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, excerpt = true,
    )

    /** Bukhari 2004 (Ibn 'Abbas): he fasted it and ordered it to be fasted. Agreed upon (Muslim 1130). */
    private val ashuraMoses = Evidence(
        listOf(Source(Book.BUKHARI, 2004)),
        "عن ابن عباس رضي الله عنهما",
        "قَدِمَ النَّبِيُّ صلى الله عليه وسلم الْمَدِينَةَ، فَرَأَى الْيَهُودَ تَصُومُ يَوْمَ عَاشُورَاءَ، فَقَالَ \u200F\"\u200F مَا هَذَا \u200F\"\u200F\u200F.\u200F قَالُوا هَذَا يَوْمٌ صَالِحٌ، هَذَا يَوْمٌ نَجَّى اللَّهُ بَنِي إِسْرَائِيلَ مِنْ عَدُوِّهِمْ، فَصَامَهُ مُوسَى\u200F.\u200F قَالَ \u200F\"\u200F فَأَنَا أَحَقُّ بِمُوسَى مِنْكُمْ \u200F\"\u200F\u200F.\u200F فَصَامَهُ وَأَمَرَ بِصِيَامِهِ",
        "Narrated Ibn `Abbas: The Prophet (ﷺ) came to Medina and saw the Jews fasting on the day of Ashura. He asked them about that. They replied, \"This is a good day, the day on which Allah rescued Bani Israel from their enemy. So, Moses fasted this day.\" The Prophet (ﷺ) said, \"We have more claim over Moses than you.\" So, the Prophet fasted on that day and ordered (the Muslims) to fast (on that day).",
        Translator.MUHSIN_KHAN, Grade.AGREED,
    )

    /** Bukhari 38 · Muslim 760a (Abu Hurayrah). */
    private val ramadanFast = Evidence(
        listOf(Source(Book.BUKHARI, 38), Source(Book.MUSLIM, 760, "a")),
        "عن أبي هريرة رضي الله عنه، عن النبي ﷺ",
        "مَنْ صَامَ رَمَضَانَ إِيمَانًا وَاحْتِسَابًا غُفِرَ لَهُ مَا تَقَدَّمَ مِنْ ذَنْبِهِ",
        "Narrated Abu Huraira: Allah's Messenger (ﷺ) said, \"Whoever observes fasts during the month of Ramadan out of sincere faith, and hoping to attain Allah's rewards, then all his past sins will be forgiven.\"",
        Translator.MUHSIN_KHAN, Grade.AGREED,
    )

    /** Bukhari 1909 (Abu Hurayrah): the month begins with the crescent's sighting. Agreed upon (Muslim 1081). */
    private val crescent = Evidence(
        listOf(Source(Book.BUKHARI, 1909)),
        "عن أبي هريرة رضي الله عنه، عن النبي ﷺ",
        "صُومُوا لِرُؤْيَتِهِ، وَأَفْطِرُوا لِرُؤْيَتِهِ، فَإِنْ غُبِّيَ عَلَيْكُمْ فَأَكْمِلُوا عِدَّةَ شَعْبَانَ ثَلاَثِينَ",
        "Narrated Abu Huraira: The Prophet (ﷺ) or Abul-Qasim said, \"Start fasting on seeing the crescent (of Ramadan), and give up fasting on seeing the crescent (of Shawwal), and if the sky is overcast (and you cannot see it), complete thirty days of Sha'ban.\"",
        Translator.MUHSIN_KHAN, Grade.AGREED,
    )

    /** Bukhari 2024 · Muslim 1174 ('A'ishah): how the Prophet ﷺ spent the last ten nights. */
    private val lastTen = Evidence(
        listOf(Source(Book.BUKHARI, 2024), Source(Book.MUSLIM, 1174)),
        "عن عائشة رضي الله عنها",
        "كَانَ النَّبِيُّ صلى الله عليه وسلم إِذَا دَخَلَ الْعَشْرُ شَدَّ مِئْزَرَهُ، وَأَحْيَا لَيْلَهُ، وَأَيْقَظَ أَهْلَهُ",
        "Narrated Aisha: With the start of the last ten days of Ramadan, the Prophet (ﷺ) used to tighten his waist belt (i.e. work hard) and used to pray all the night, and used to keep his family awake for the prayers.",
        Translator.MUHSIN_KHAN, Grade.AGREED,
    )

    /** Abu Dawud 1134 (Anas): the two Eids in place of the days of the Jahiliyyah, the Prophet's ﷺ words. */
    private val twoEids = Evidence(
        listOf(Source(Book.ABU_DAWUD, 1134)),
        "عن أنس بن مالك رضي الله عنه، عن النبي ﷺ",
        "إِنَّ اللَّهَ قَدْ أَبْدَلَكُمْ بِهِمَا خَيْرًا مِنْهُمَا يَوْمَ الأَضْحَى وَيَوْمَ الْفِطْرِ",
        "The Messenger of Allah (ﷺ) said: Allah has substituted for them something better than them, the day of sacrifice and the day of the breaking of the fast.",
        Translator.AHMAD_HASAN, Grade.SAHIH_ALBANI, excerpt = true,
    )

    /** Bukhari 1503 (Ibn 'Umar): Zakat al-Fitr, paid before the prayer. */
    private val zakatFitr = Evidence(
        listOf(Source(Book.BUKHARI, 1503)),
        "عن ابن عمر رضي الله عنهما",
        "فَرَضَ رَسُولُ اللَّهِ صلى الله عليه وسلم زَكَاةَ الْفِطْرِ صَاعًا مِنْ تَمْرٍ، أَوْ صَاعًا مِنْ شَعِيرٍ عَلَى الْعَبْدِ وَالْحُرِّ، وَالذَّكَرِ وَالأُنْثَى، وَالصَّغِيرِ وَالْكَبِيرِ مِنَ الْمُسْلِمِينَ، وَأَمَرَ بِهَا أَنْ تُؤَدَّى قَبْلَ خُرُوجِ النَّاسِ إِلَى الصَّلاَةِ",
        "Narrated Ibn `Umar: Allah's Messenger (ﷺ) enjoined the payment of one Sa' of dates or one Sa' of barley as Zakat-ul-Fitr on every Muslim slave or free, male or female, young or old, and he ordered that it be paid before the people went out to offer the `Id prayer. (One Sa' = 3 Kilograms approx.)",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI,
    )

    /** Bukhari 953 (Anas): dates before going out on the day of al-Fitr. */
    private val dates = Evidence(
        listOf(Source(Book.BUKHARI, 953)),
        "عن أنس بن مالك رضي الله عنه",
        "كَانَ رَسُولُ اللَّهِ صلى الله عليه وسلم لاَ يَغْدُو يَوْمَ الْفِطْرِ حَتَّى يَأْكُلَ تَمَرَاتٍ\u200F.\u200F وَقَالَ مُرَجَّى بْنُ رَجَاءٍ حَدَّثَنِي عُبَيْدُ اللَّهِ قَالَ حَدَّثَنِي أَنَسٌ عَنِ النَّبِيِّ صلى الله عليه وسلم وَيَأْكُلُهُنَّ وِتْرًا",
        "Narrated Anas bin Malik: Allah's Messenger (ﷺ) never proceeded (for the prayer) on the Day of `Id-ul-Fitr unless he had eaten some dates. Anas also narrated: The Prophet (ﷺ) used to eat odd number of dates.",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI,
    )

    /** Bukhari 1990 · Muslim 1137 ('Umar): no fasting on the two Eids. Al-Bukhari's own note after it is left out. */
    private val noFastOnEid = Evidence(
        listOf(Source(Book.BUKHARI, 1990), Source(Book.MUSLIM, 1137)),
        "عن عمر بن الخطاب رضي الله عنه",
        "هَذَانِ يَوْمَانِ نَهَى رَسُولُ اللَّهِ صلى الله عليه وسلم عَنْ صِيَامِهِمَا يَوْمُ فِطْرِكُمْ مِنْ صِيَامِكُمْ، وَالْيَوْمُ الآخَرُ تَأْكُلُونَ فِيهِ مِنْ نُسُكِكُمْ",
        "Narrated Abu `Ubaid: (the slave of Ibn Azhar) I witnessed the `Id with `Umar bin Al-Khattab who said, Allah's Messenger (ﷺ) has forbidden people to fast on the day on which you break fasting (the fasts of Ramadan) and the day on which you eat the meat of your sacrifices (the first day of `Id ul Fitr and `Id ul-Adha).",
        Translator.MUHSIN_KHAN, Grade.AGREED, trails = true, englishTrails = false,
    )

    /** Abu Dawud 2438 · Tirmidhi 757 (Ibn 'Abbas): no days in which good deeds are more beloved to Allah. */
    private val tenDays = Evidence(
        listOf(Source(Book.ABU_DAWUD, 2438), Source(Book.TIRMIDHI, 757)),
        "عن ابن عباس رضي الله عنهما، عن النبي ﷺ",
        "مَا مِنْ أَيَّامٍ الْعَمَلُ الصَّالِحُ فِيهَا أَحَبُّ إِلَى اللَّهِ مِنْ هَذِهِ الأَيَّامِ \u200F\"\u200F \u200F.\u200F يَعْنِي أَيَّامَ الْعَشْرِ \u200F.\u200F قَالُوا يَا رَسُولَ اللَّهِ وَلاَ الْجِهَادُ فِي سَبِيلِ اللَّهِ قَالَ \u200F\"\u200F وَلاَ الْجِهَادُ فِي سَبِيلِ اللَّهِ إِلاَّ رَجُلٌ خَرَجَ بِنَفْسِهِ وَمَالِهِ فَلَمْ يَرْجِعْ مِنْ ذَلِكَ بِشَىْءٍ",
        "Narrated Ibn 'Abbas: The Messenger of Allah (ﷺ) as saying: There is no virtue more to the liking of Allah in any day than in these days, that is, the first ten days of Dhu al-Hijjah. They (the Companions) asked: Messenger of Allah, not even the struggle in the path of Allah (Jihad) ? He said: (Yes), not even the struggle in the path of Allah, except a man who goes out (in the path of Allah) with his life and property, and does not return with any of them.",
        Translator.AHMAD_HASAN, Grade.SAHIH_ALBANI,
    )

    /** Muslim 1977c (Umm Salamah): the one who will sacrifice takes nothing of his hair or skin. Sufyan's note after it is left out. */
    private val hair = Evidence(
        listOf(Source(Book.MUSLIM, 1977, "c")),
        "عن أم سلمة رضي الله عنها، عن النبي ﷺ",
        "إِذَا دَخَلَتِ الْعَشْرُ وَأَرَادَ أَحَدُكُمْ أَنْ يُضَحِّيَ فَلاَ يَمَسَّ مِنْ شَعَرِهِ وَبَشَرِهِ شَيْئًا",
        "Umm Salama reported Allah's Messenger (ﷺ) having said this: When any one of you intending to sacrifice the animal enters in the month (of Dhu'l-Hijja) he should not get his hair or nails touched (cut).",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, trails = true,
    )

    /** Muslim 1162a (Abu Qatadah), the part on Arafah. */
    private val arafahFast = Evidence(
        listOf(Source(Book.MUSLIM, 1162, "a")),
        "عن أبي قتادة رضي الله عنه، عن النبي ﷺ",
        "صِيَامُ يَوْمِ عَرَفَةَ أَحْتَسِبُ عَلَى اللَّهِ أَنْ يُكَفِّرَ السَّنَةَ الَّتِي قَبْلَهُ وَالسَّنَةَ الَّتِي بَعْدَهُ",
        "I seek from Allah that fasting on the day of 'Arafa may atone for the sins of the preceding and the coming years",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, excerpt = true, trails = true,
    )

    /** Muslim 1348 ('A'ishah): no day on which Allah frees more from the Fire. */
    private val arafahFreed = Evidence(
        listOf(Source(Book.MUSLIM, 1348)),
        "عن عائشة رضي الله عنها، عن النبي ﷺ",
        "مَا مِنْ يَوْمٍ أَكْثَرَ مِنْ أَنْ يُعْتِقَ اللَّهُ فِيهِ عَبْدًا مِنَ النَّارِ مِنْ يَوْمِ عَرَفَةَ وَإِنَّهُ لَيَدْنُو ثُمَّ يُبَاهِي بِهِمُ الْمَلاَئِكَةَ فَيَقُولُ مَا أَرَادَ هَؤُلاَءِ",
        "A'isha (Allah be pleased with her) reported Allah's Messenger (ﷺ) as saying: There is no day when God sets free more servants from Hell than the Day of 'Arafa. He draws near, then praises them to the angels, saying: What do these want?",
        Translator.SIDDIQUI, Grade.IN_MUSLIM,
    )

    /** Bukhari 951 (al-Bara'): first the prayer, then the sacrifice. */
    private val prayThenSacrifice = Evidence(
        listOf(Source(Book.BUKHARI, 951)),
        "عن البراء بن عازب رضي الله عنهما، عن النبي ﷺ",
        "إِنَّ أَوَّلَ مَا نَبْدَأُ مِنْ يَوْمِنَا هَذَا أَنْ نُصَلِّيَ، ثُمَّ نَرْجِعَ فَنَنْحَرَ، فَمَنْ فَعَلَ فَقَدْ أَصَابَ سُنَّتَنَا",
        "Narrated Al-Bara': I heard the Prophet (ﷺ) delivering a Khutba saying, \"The first thing to be done on this day (first day of `Id ul Adha) is to pray; and after returning from the prayer we slaughter our sacrifices (in the name of Allah) and whoever does so, he acted according to our Sunna (traditions).\"",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI, excerpt = true, englishExcerpt = false,
    )

    /** Muslim 1141a (Nubayshah al-Hudhali). */
    private val tashreeq = Evidence(
        listOf(Source(Book.MUSLIM, 1141, "a")),
        "عن نبيشة الهذلي رضي الله عنه، عن النبي ﷺ",
        "أَيَّامُ التَّشْرِيقِ أَيَّامُ أَكْلٍ وَشُرْبٍ",
        "Nubaisha al-Hudhali reported Allah's Messenger (ﷺ) as saying: The days of Tashriq are the days of eating and drinking.",
        Translator.SIDDIQUI, Grade.IN_MUSLIM,
    )

    /** Muslim 1141b: the same, with «and remembering Allah». */
    private val tashreeqDhikr = Evidence(
        listOf(Source(Book.MUSLIM, 1141, "b")),
        "وفي رواية لمسلم",
        "وَزَادَ فِيهِ \u200F \"\u200F وَذِكْرٍ لِلَّهِ",
        "a hadith like one (narrated above) with this addition: \"And remembrance of Allah.\"",
        Translator.SIDDIQUI, Grade.IN_MUSLIM, Role.WORDING, excerpt = true,
    )

    /** Bukhari 1997 ('A'ishah and Ibn 'Umar): no fasting on them, but for the pilgrim without a sacrifice. */
    private val tashreeqNoFast = Evidence(
        listOf(Source(Book.BUKHARI, 1997)),
        "عن عائشة وابن عمر رضي الله عنهم",
        "لَمْ يُرَخَّصْ فِي أَيَّامِ التَّشْرِيقِ أَنْ يُصَمْنَ، إِلاَّ لِمَنْ لَمْ يَجِدِ الْهَدْىَ",
        "Narrated `Aisha and Ibn `Umar: Nobody was allowed to fast on the days of Tashriq except those who could not afford the Hadi (Sacrifice).",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI,
    )

    /** Tirmidhi 761 (Abu Dharr): the 13th, 14th and 15th. At-Tirmidhi's notes after it are left out. */
    private val whiteDays = Evidence(
        listOf(Source(Book.TIRMIDHI, 761)),
        "عن أبي ذر رضي الله عنه، عن النبي ﷺ",
        "يَا أَبَا ذَرٍّ إِذَا صُمْتَ مِنَ الشَّهْرِ ثَلاَثَةَ أَيَّامٍ فَصُمْ ثَلاَثَ عَشْرَةَ وَأَرْبَعَ عَشْرَةَ وَخَمْسَ عَشْرَةَ",
        "Abu Dharr narrated that: the Messenger of Allah said: \"O Abu Dharr! When you fast three days out of a month, then fast the thirteenth, fourteenth, and fifteenth.\"",
        Translator.DARUSSALAM, Grade.HASAN_SAHIH_ALBANI, trails = true, englishTrails = false,
    )

    /** Bukhari 1981 (Abu Hurayrah): three days of every month (under al-Bukhari's chapter on the 13th, 14th and 15th). */
    private val threeDays = Evidence(
        listOf(Source(Book.BUKHARI, 1981)),
        "عن أبي هريرة رضي الله عنه",
        "أَوْصَانِي خَلِيلِي صلى الله عليه وسلم بِثَلاَثٍ صِيَامِ ثَلاَثَةِ أَيَّامٍ مِنْ كُلِّ شَهْرٍ، وَرَكْعَتَىِ الضُّحَى، وَأَنْ أُوتِرَ قَبْلَ أَنْ أَنَامَ",
        "Narrated Abu Huraira: My friend (the Prophet (ﷺ) ) advised me to observe three things: (1) to fast three days a month; (2) to pray two rak`at of Duha prayer (forenoon prayer); and (3) to pray witr before sleeping.",
        Translator.MUHSIN_KHAN, Grade.IN_BUKHARI,
    )

    /** Every text shown for [e], the evidence itself first. */
    fun of(e: IslamicEvent): List<Evidence> = when (e) {
        IslamicEvent.TASUA -> listOf(ninth)
        IslamicEvent.ASHURA -> listOf(ashuraFast, ashuraMoses)
        IslamicEvent.RAMADAN -> listOf(ramadanFast, crescent)
        // The texts the times of du'a show for these nights (Bukhari 2017, Tirmidhi 3513), after the Prophet's ﷺ practice.
        IslamicEvent.LAST_TEN_NIGHTS -> listOf(lastTen) + DuaItem.LAST_TEN.evidence
        IslamicEvent.EID_AL_FITR -> listOf(twoEids, zakatFitr, dates, noFastOnEid)
        IslamicEvent.FIRST_TEN_DHUL_HIJJAH -> listOf(tenDays, hair)
        // And the du'a of the day (Tirmidhi 3585), as the times of du'a show it.
        IslamicEvent.DAY_OF_ARAFAH -> listOf(arafahFast, arafahFreed) + DuaItem.ARAFAH.evidence
        IslamicEvent.EID_AL_ADHA -> listOf(twoEids, prayThenSacrifice, noFastOnEid)
        IslamicEvent.DAYS_OF_TASHREEQ -> listOf(tashreeq, tashreeqDhikr, tashreeqNoFast)
        IslamicEvent.WHITE_DAYS -> listOf(whiteDays, threeDays)
    }
}

/** (0.30) The texts the app shows for this day: [IslamicDays.of]. */
val IslamicEvent.evidence: List<Evidence> get() = IslamicDays.of(this)
