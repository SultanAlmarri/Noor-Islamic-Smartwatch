package com.noor.prayer

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A bundled place for manual selection and offline region detection. */
data class City(
    val id: String, val nameEn: String, val nameAr: String,
    val point: GeoPoint, val zoneId: String, val countryCode: String, val region: String? = null,
    /** Its names in the languages other than English and Arabic, by tag (only published ones: [Places.URDU], [Places.OTHERS]). */
    val names: Map<String, String> = emptyMap(),
) {
    /**
     * (21 December 2026) Its name in [lang]: its own name in the language where one is published, else (Urdu) the Arabic
     * one, else the English one; as [WatchConfig.place] names the place once chosen.
     */
    fun nameIn(lang: com.noor.prayer.text.Lang): String = when (lang) {
        com.noor.prayer.text.Langs.EN -> nameEn
        com.noor.prayer.text.Langs.AR -> nameAr
        else -> names[lang.tag] ?: if (com.noor.prayer.geo.PlaceNaming.arabicStandsIn(lang)) nameAr else nameEn
    }
}

object Places {
    private fun c(id: String, en: String, ar: String, lat: Double, lon: Double, elev: Double, zone: String, cc: String, region: String? = null) =
        City(id, en, ar, GeoPoint(lat, lon, elev), zone, cc, region, (OTHERS[id] ?: emptyMap()) + (URDU[id]?.let { mapOf("ur" to it) } ?: emptyMap()))

    /**
     * (21 December 2026) The places' names in the other languages with a script or spelling of their own (German,
     * Spanish, French, Indonesian, Malay, Russian, Turkish, Bengali): Wikidata's labels in each language ("Kairo",
     * "La Mecque", "Мекка", "মক্কা"). A district: the label of the district where it has one, after its city's name as
     * the English does ("Dubai - Deira"), and none where the label is the English name; where a language has no label
     * the English name is shown (Hatta has none in any).
     */
    private val OTHERS: Map<String, Map<String, String>> = mapOf(
        "dxb" to mapOf("de" to "Dubai", "es" to "Dubái", "fr" to "Dubaï", "in" to "Dubai", "ms" to "Dubai", "ru" to "Дубай", "tr" to "Dubai", "bn" to "দুবাই"),
        "dxbd" to mapOf("de" to "Dubai - Deira", "es" to "Dubái - Deira", "fr" to "Dubaï - Deira", "ru" to "Дубай - Дейра", "tr" to "Dubai - Deyra"),
        "dxbc" to mapOf("es" to "Centro Dubái", "ru" to "Даунтаун Дубай"),
        "dxbm" to mapOf("fr" to "Dubaï Marina", "ru" to "Дубай Марина"),
        "dxbs" to mapOf("ru" to "Дубайский силиконовый оазис"),
        "dxbj" to mapOf("de" to "Dubai - Dschabal Ali", "es" to "Dubái - Jebel Ali", "fr" to "Dubaï - Jebel Ali", "in" to "Dubai - Jebel Ali", "ru" to "Дубай - Джабаль-Али", "tr" to "Dubai - Cebel Ali", "bn" to "দুবাই - জেবেল আলী"),
        "auh" to mapOf("de" to "Abu Dhabi", "es" to "Abu Dhabi", "fr" to "Abou Dabi", "in" to "Abu Dhabi", "ms" to "Abu Dhabi", "ru" to "Абу-Даби", "tr" to "Abu Dabi", "bn" to "আবুধাবি"),
        "ain" to mapOf("de" to "Al-Ain", "es" to "Al Ain", "fr" to "Al-Aïn", "in" to "Al Ain", "ms" to "Al Ain", "ru" to "Эль-Айн", "tr" to "Al Ain", "bn" to "আল আইন"),
        "shj" to mapOf("de" to "Schardscha", "es" to "Sarja", "fr" to "Charjah", "in" to "Sharjah", "ms" to "Sharjah", "ru" to "Шарджа", "tr" to "Şarika", "bn" to "শারজাহ"),
        "ajm" to mapOf("de" to "Adschman", "es" to "Ajman", "fr" to "Ajman", "in" to "Ajmān", "ms" to "Ajman", "ru" to "Аджман", "tr" to "Ajman", "bn" to "আজমান"),
        "uaq" to mapOf("de" to "Umm al-Qaiwain", "es" to "Um el Kaiwain", "fr" to "Oumm al Qaïwaïn", "ms" to "Umm al-Qaiwain", "ru" to "Умм-эль-Кайвайн", "tr" to "Ümmülkayveyn", "bn" to "উম্ম আল কোয়াইন"),
        "rak" to mapOf("de" to "Ra’s al-Chaima", "es" to "Ras al-Khaimah", "fr" to "Ras el Khaïmah", "in" to "Ras al-Khaimah", "ms" to "Ras al-Khaimah", "ru" to "Рас-эль-Хайма", "tr" to "Resülhayme", "bn" to "রাস আল খাইমাহ"),
        "fuj" to mapOf("de" to "Fudschaira", "es" to "Fuyaira", "fr" to "Fujaïrah", "in" to "Fujairah", "ms" to "Fujairah", "ru" to "Эль-Фуджайра", "tr" to "Füceyre", "bn" to "ফুজাইরাহ"),
        "ruh" to mapOf("de" to "Riad", "es" to "Riad", "fr" to "Riyad", "in" to "Riyadh", "ms" to "Riyadh", "ru" to "Эр-Рияд", "tr" to "Riyad", "bn" to "রিয়াদ"),
        "jed" to mapOf("de" to "Dschidda", "es" to "Yeda", "fr" to "Djeddah", "in" to "Jeddah", "ms" to "Jeddah", "ru" to "Джидда", "tr" to "Cidde", "bn" to "জেদ্দা"),
        "mak" to mapOf("de" to "Mekka", "es" to "La Meca", "fr" to "La Mecque", "in" to "Makkah", "ms" to "Makkah", "ru" to "Мекка", "tr" to "Mekke", "bn" to "মক্কা"),
        "med" to mapOf("de" to "Medina", "es" to "Medina", "fr" to "Médine", "in" to "Madinah", "ms" to "Madinah al-Munawwarah", "ru" to "Медина", "tr" to "Medine", "bn" to "মদিনা"),
        "dmm" to mapOf("de" to "Dammam", "es" to "Dammam", "fr" to "Dammam", "in" to "Dammam", "ms" to "Dammam", "ru" to "Эд-Даммам", "tr" to "Ad Dammam", "bn" to "দামাম"),
        "doh" to mapOf("de" to "Doha", "es" to "Doha", "fr" to "Doha", "in" to "Doha", "ms" to "Doha", "ru" to "Доха", "tr" to "Doha", "bn" to "দোহা"),
        "kwi" to mapOf("de" to "Kuweit-Stadt", "es" to "Ciudad de Kuwait", "fr" to "Koweït", "in" to "Kota Kuwait", "ms" to "Bandar Kuwait", "ru" to "Эль-Кувейт", "tr" to "Kuveyt", "bn" to "কুয়েত সিটি"),
        "bah" to mapOf("de" to "Manama", "es" to "Manama", "fr" to "Manama", "in" to "Al-Manamah", "ms" to "Manama", "ru" to "Манама", "tr" to "Mename", "bn" to "মানামা"),
        "mct" to mapOf("de" to "Maskat", "es" to "Mascate", "fr" to "Mascate", "in" to "Muskat", "ms" to "Muscat", "ru" to "Маскат", "tr" to "Maskat", "bn" to "মাস্কাট"),
        "cai" to mapOf("de" to "Kairo", "es" to "El Cairo", "fr" to "Le Caire", "in" to "Kairo", "ms" to "Kaherah", "ru" to "Каир", "tr" to "Kahire", "bn" to "কায়রো"),
        "amm" to mapOf("de" to "Amman", "es" to "Amán", "fr" to "Amman", "in" to "Amman", "ms" to "Amman", "ru" to "Амман", "tr" to "Amman", "bn" to "আম্মান"),
        "ist" to mapOf("de" to "Istanbul", "es" to "Estambul", "fr" to "Istanbul", "in" to "Istanbul", "ms" to "Istanbul", "ru" to "Стамбул", "tr" to "İstanbul", "bn" to "ইস্তাম্বুল"),
        "thr" to mapOf("de" to "Teheran", "es" to "Teherán", "fr" to "Téhéran", "in" to "Teheran", "ms" to "Tehran", "ru" to "Тегеран", "tr" to "Tahran", "bn" to "তেহরান"),
        "khi" to mapOf("de" to "Karatschi", "es" to "Karachi", "fr" to "Karachi", "in" to "Karachi", "ms" to "Karachi", "ru" to "Карачи", "tr" to "Karaçi", "bn" to "করাচি"),
        "lhe" to mapOf("de" to "Lahore", "es" to "Lahore", "fr" to "Lahore", "in" to "Lahore", "ms" to "Lahore", "ru" to "Лахор", "tr" to "Lahor", "bn" to "লাহোর"),
        "del" to mapOf("de" to "Neu-Delhi", "es" to "Nueva Delhi", "fr" to "New Delhi", "in" to "New Delhi", "ms" to "New Delhi", "ru" to "Нью-Дели", "tr" to "Yeni Delhi", "bn" to "নয়াদিল্লি"),
        "bom" to mapOf("de" to "Mumbai", "es" to "Bombay", "fr" to "Bombay", "in" to "Mumbai", "ms" to "Mumbai", "ru" to "Мумбаи", "tr" to "Mumbai", "bn" to "মুম্বই"),
        "dac" to mapOf("de" to "Dhaka", "es" to "Daca", "fr" to "Dacca", "in" to "Dhaka", "ms" to "Dhaka", "ru" to "Дакка", "tr" to "Dakka", "bn" to "ঢাকা"),
        "kul" to mapOf("de" to "Kuala Lumpur", "es" to "Kuala Lumpur", "fr" to "Kuala Lumpur", "in" to "Kuala Lumpur", "ms" to "Kuala Lumpur", "ru" to "Куала-Лумпур", "tr" to "Kuala Lumpur", "bn" to "কুয়ালালামপুর"),
        "sin" to mapOf("de" to "Singapur", "es" to "Singapur", "fr" to "Singapour", "in" to "Singapura", "ms" to "Singapura", "ru" to "Сингапур", "tr" to "Singapur", "bn" to "সিঙ্গাপুর"),
        "jkt" to mapOf("de" to "Jakarta", "es" to "Yakarta", "fr" to "Jakarta", "in" to "Jakarta", "ms" to "Jakarta", "ru" to "Джакарта", "tr" to "Cakarta", "bn" to "জাকার্তা"),
        "lon" to mapOf("de" to "London", "es" to "Londres", "fr" to "Londres", "in" to "London", "ms" to "London", "ru" to "Лондон", "tr" to "Londra", "bn" to "লন্ডন"),
        "par" to mapOf("de" to "Paris", "es" to "París", "fr" to "Paris", "in" to "Paris", "ms" to "Paris", "ru" to "Париж", "tr" to "Paris", "bn" to "প্যারিস"),
        "nyc" to mapOf("de" to "New York City", "es" to "Nueva York", "fr" to "New York", "in" to "Kota New York", "ms" to "Bandar Raya New York", "ru" to "Нью-Йорк", "tr" to "New York", "bn" to "নিউ ইয়র্ক সিটি"),
        "tor" to mapOf("de" to "Toronto", "es" to "Toronto", "fr" to "Toronto", "in" to "Toronto", "ms" to "Toronto", "ru" to "Торонто", "tr" to "Toronto", "bn" to "টরন্টো"),
    )

    /**
     * (21 December 2026) The places' Urdu names: Urdu Wikipedia's own titles (through Wikidata's Urdu labels and urwiki
     * links), so Urdu shows «دبئی», never the Arabic «دبي» in its place. A district is its city's name, " - ", and the
     * district's Urdu title (Deira «دیرہ»; Dubai Marina «دبئی لنگر گاہ»; Jebel Ali «جبل علی»). Downtown Dubai and Dubai
     * Silicon Oasis have no Urdu title: the city in Urdu, the district as in Arabic (the Arabic stands in for Urdu, as
     * [com.noor.prayer.geo.PlaceNaming.arabicStandsIn]); Hatta has none either, and «حتا» is written alike in both.
     */
    private val URDU: Map<String, String> = mapOf(
        "dxb" to "دبئی", "dxbd" to "دبئی - دیرہ", "dxbc" to "دبئی - وسط المدينة", "dxbm" to "دبئی - لنگر گاہ",
        "dxbs" to "دبئی - واحة السيليكون", "dxbj" to "دبئی - جبل علی", "hat" to "حتا",
        "auh" to "ابوظہبی", "ain" to "العین", "shj" to "شارجہ", "ajm" to "عجمان", "uaq" to "ام القیوین",
        "rak" to "راس الخیمہ", "fuj" to "فجیرہ",
        "ruh" to "ریاض", "jed" to "جدہ", "mak" to "مکہ", "med" to "مدینہ منورہ", "dmm" to "دمام",
        "doh" to "دوحہ", "kwi" to "کویت شہر", "bah" to "منامہ", "mct" to "مسقط", "cai" to "قاہرہ", "amm" to "عمان",
        "ist" to "استنبول", "thr" to "تہران", "khi" to "کراچی", "lhe" to "لاہور", "del" to "نئی دہلی", "bom" to "ممبئی",
        "dac" to "ڈھاکہ", "kul" to "کوالا لمپور", "sin" to "سنگاپور", "jkt" to "جکارتا", "lon" to "لندن", "par" to "پیرس",
        "nyc" to "نیویارک شہر", "tor" to "ٹورانٹو",
    )

    /** Region code for Dubai emirate (IACAD jurisdiction). */
    const val DUBAI = "AE-DU"

    val ALL: List<City> = listOf(
        c("dxb", "Dubai", "دبي", 25.2048, 55.2708, 5.0, "Asia/Dubai", "AE", DUBAI),
        c("dxbd", "Dubai - Deira", "دبي - ديرة", 25.2697, 55.3095, 5.0, "Asia/Dubai", "AE", DUBAI),
        c("dxbc", "Dubai - Downtown", "دبي - وسط المدينة", 25.1972, 55.2744, 5.0, "Asia/Dubai", "AE", DUBAI),
        c("dxbm", "Dubai - Marina", "دبي - المرسى", 25.0805, 55.1403, 5.0, "Asia/Dubai", "AE", DUBAI),
        c("dxbs", "Dubai - Silicon Oasis", "دبي - واحة السيليكون", 25.1185, 55.3895, 20.0, "Asia/Dubai", "AE", DUBAI),
        c("dxbj", "Dubai - Jebel Ali", "دبي - جبل علي", 25.0118, 55.1100, 10.0, "Asia/Dubai", "AE", DUBAI),
        c("hat", "Hatta", "حتا", 24.7969, 56.1180, 380.0, "Asia/Dubai", "AE", DUBAI),
        c("auh", "Abu Dhabi", "أبوظبي", 24.4539, 54.3773, 5.0, "Asia/Dubai", "AE", "AE-AZ"),
        c("ain", "Al Ain", "العين", 24.2075, 55.7447, 290.0, "Asia/Dubai", "AE", "AE-AZ"),
        c("shj", "Sharjah", "الشارقة", 25.3463, 55.4209, 5.0, "Asia/Dubai", "AE", "AE-SH"),
        c("ajm", "Ajman", "عجمان", 25.4052, 55.5136, 5.0, "Asia/Dubai", "AE", "AE-AJ"),
        c("uaq", "Umm Al Quwain", "أم القيوين", 25.5647, 55.5552, 5.0, "Asia/Dubai", "AE", "AE-UQ"),
        c("rak", "Ras Al Khaimah", "رأس الخيمة", 25.8007, 55.9762, 5.0, "Asia/Dubai", "AE", "AE-RK"),
        c("fuj", "Fujairah", "الفجيرة", 25.1288, 56.3265, 5.0, "Asia/Dubai", "AE", "AE-FU"),
        c("ruh", "Riyadh", "الرياض", 24.7136, 46.6753, 612.0, "Asia/Riyadh", "SA"),
        c("jed", "Jeddah", "جدة", 21.4858, 39.1925, 12.0, "Asia/Riyadh", "SA"),
        c("mak", "Makkah", "مكة المكرمة", 21.4225, 39.8262, 277.0, "Asia/Riyadh", "SA"),
        c("med", "Madinah", "المدينة المنورة", 24.4686, 39.6142, 608.0, "Asia/Riyadh", "SA"),
        c("dmm", "Dammam", "الدمام", 26.4207, 50.0888, 10.0, "Asia/Riyadh", "SA"),
        c("doh", "Doha", "الدوحة", 25.2854, 51.5310, 10.0, "Asia/Qatar", "QA"),
        c("kwi", "Kuwait City", "الكويت", 29.3759, 47.9774, 10.0, "Asia/Kuwait", "KW"),
        c("bah", "Manama", "المنامة", 26.2235, 50.5876, 5.0, "Asia/Bahrain", "BH"),
        c("mct", "Muscat", "مسقط", 23.5880, 58.3829, 15.0, "Asia/Muscat", "OM"),
        c("cai", "Cairo", "القاهرة", 30.0444, 31.2357, 23.0, "Africa/Cairo", "EG"),
        c("amm", "Amman", "عمّان", 31.9454, 35.9284, 800.0, "Asia/Amman", "JO"),
        c("ist", "Istanbul", "إسطنبول", 41.0082, 28.9784, 40.0, "Europe/Istanbul", "TR"),
        c("thr", "Tehran", "طهران", 35.6892, 51.3890, 1190.0, "Asia/Tehran", "IR"),
        c("khi", "Karachi", "كراتشي", 24.8607, 67.0011, 10.0, "Asia/Karachi", "PK"),
        c("lhe", "Lahore", "لاهور", 31.5204, 74.3587, 217.0, "Asia/Karachi", "PK"),
        c("del", "New Delhi", "نيودلهي", 28.6139, 77.2090, 216.0, "Asia/Kolkata", "IN"),
        c("bom", "Mumbai", "مومباي", 19.0760, 72.8777, 14.0, "Asia/Kolkata", "IN"),
        c("dac", "Dhaka", "دكا", 23.8103, 90.4125, 4.0, "Asia/Dhaka", "BD"),
        c("kul", "Kuala Lumpur", "كوالالمبور", 3.1390, 101.6869, 60.0, "Asia/Kuala_Lumpur", "MY"),
        c("sin", "Singapore", "سنغافورة", 1.3521, 103.8198, 15.0, "Asia/Singapore", "SG"),
        c("jkt", "Jakarta", "جاكرتا", -6.2088, 106.8456, 8.0, "Asia/Jakarta", "ID"),
        c("lon", "London", "لندن", 51.5074, -0.1278, 11.0, "Europe/London", "GB"),
        c("par", "Paris", "باريس", 48.8566, 2.3522, 35.0, "Europe/Paris", "FR"),
        c("nyc", "New York", "نيويورك", 40.7128, -74.0060, 10.0, "America/New_York", "US"),
        c("tor", "Toronto", "تورونتو", 43.6532, -79.3832, 76.0, "America/Toronto", "CA"),
    )

    fun byId(id: String): City? = ALL.firstOrNull { it.id == id }

    /**
     * (21 December 2026) [text] (an Arabic name: an authority's) with each bundled place's Arabic name in it, as a whole
     * word, replaced by its name in [lang] where it has one: "دائرة الشؤون الإسلامية — دبي" in Urdu says «دبئی». Without
     * Urdu's "شہر" (city): in an authority's name «الكويت» is the country ("الكويت — وزارة الأوقاف": «کویت»).
     */
    fun placeWordsIn(text: String, lang: com.noor.prayer.text.Lang): String {
        var t = text
        for (c in ALL.sortedByDescending { it.nameAr.length }) {
            val own = c.names[lang.tag]?.removeSuffix(" شہر") ?: continue
            t = Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(c.nameAr) + "(?![\\p{L}\\p{M}])").replace(t, Regex.escapeReplacement(own))
        }
        return t
    }

    /**
     * (22 December 2026) An authority's or a method's name in [lang]: Arabic in Arabic; in Urdu (an Arabic-script language
     * with no name of its own for it) its Arabic name with the places in Urdu ([placeWordsIn]); English in the others.
     * The phone's screens and the watch's name it alike (the watch wrote the English name on an Urdu watch).
     */
    fun authorityName(en: String, ar: String, lang: com.noor.prayer.text.Lang): String = when {
        lang == com.noor.prayer.text.Langs.AR -> ar
        com.noor.prayer.geo.PlaceNaming.arabicStandsIn(lang) -> placeWordsIn(ar, lang)
        else -> en
    }

    /**
     * (21 December 2026) The names, by tag, of the bundled city named [nameEn] in [countryCode] (a place found by GPS or
     * picked from the worldwide list that is one of these cities: "Dubai" in AE), else none.
     */
    fun namesFor(nameEn: String?, countryCode: String?): Map<String, String> {
        if (nameEn == null) return emptyMap()
        val f = com.noor.prayer.geo.WorldPlaces.fold(nameEn)
        return ALL.firstOrNull { (countryCode == null || it.countryCode == countryCode) && com.noor.prayer.geo.WorldPlaces.fold(it.nameEn) == f }?.names
            ?: emptyMap()
    }

    /** Great-circle distance in km. */
    fun distanceKm(a: GeoPoint, b: GeoPoint): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(h))
    }

    fun nearest(p: GeoPoint): City = ALL.minBy { distanceKm(it.point, p) }

    /** Delegates to [com.noor.prayer.authority.Authorities], the single place where authorities are chosen. */
    fun defaultProfileFor(point: GeoPoint, countryCode: String? = null, regionCode: String? = null): CalculationProfile {
        val near = nearest(point)
        return com.noor.prayer.authority.Authorities.forPlace(countryCode ?: near.countryCode, regionCode ?: near.region).profile
    }
}
