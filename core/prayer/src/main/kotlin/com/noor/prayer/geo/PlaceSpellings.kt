package com.noor.prayer.geo

/**
 * (25 December 2026) Other usual spellings of well-known places, in English and Arabic, for the offline search: the
 * gazetteer has one of each ("Makkah", so "Mecca" found nothing). Only a way to find a place that is already in the
 * list: its name, its point and its country are the gazetteer's and are shown as before.
 */
object PlaceSpellings {
    /** Country, the gazetteer's own name (accents may be left out), and the other spellings. */
    private const val LIST = """
SA|Makkah|Mecca,Mekka,Makkah al Mukarramah
SA|Madinah|Medina,Medinah,Al Madinah,Madinah al Munawwarah,Al Madinah al Munawwarah,المدينة المنورة
SA|Jeddah|Jidda,Jiddah
SA|Riyadh|Ar Riyadh,Al Riyadh
SA|Ta'if|At Taif
SA|Al Hufuf|Hofuf,Al Hofuf,Al Ahsa,الأحساء
SA|Al Jubayl|Jubail,Al Jubail
SA|Khobar|Al Khobar
SA|Dammam|Ad Dammam,Al Dammam
SA|Buraydah|Buraidah
SA|Unaizah|Unayzah,عنيزة
SA|Hafar Al-Batin|Hafr al Batin,حفر الباطن
SA|Khamis Mushait|Khamis Mushayt
SA|Jizan|Jazan,Gizan,جيزان
AE|Abu Dhabi|Abudhabi,أبو ظبي
AE|Al Ain City|Al Ain
AE|Sharjah|Al Sharjah,Ash Shariqah
AE|Ras Al Khaimah|Ras Al Khaymah
AE|Fujairah|Al Fujairah
AE|Khawr Fakkan|Khor Fakkan,Khorfakkan,خورفكان
AE|Kalba|كلباء
QA|Doha|Ad Dawhah
QA|Ar Rayyan|Al Rayyan
BH|Manama|Al Manamah
BH|Al Muharraq|المحرق
KW|Hawalli|Hawally
KW|As Salimiyah|Salmiya
OM|Seeb|As Sib
YE|Al Hudaydah|Hodeidah,Hodeida,Al Hodeidah
YE|Taiz|Taizz
YE|Mukalla|Al Mukalla
YE|Sa'dah|Saada
IQ|Basrah|Al Basrah,البصرة
IQ|Najaf|An Najaf,Al Najaf
IQ|Karbala|Kerbala
IQ|Erbil|Arbil,Irbil
IQ|Mosul|Al Mawsil,Al Mosul
IQ|Dihok|Duhok,Dohuk
IQ|Zaxo|Zakho
IQ|Sulaymaniyah|Sulaimaniyah
IQ|Nasiriyah|An Nasiriyah
IQ|Al Hillah|Hilla
SY|Damascus|Dimashq
SY|Aleppo|Halab
SY|Latakia|Lattakia,Al Ladhiqiyah,اللاذقية
SY|Deir ez-Zor|Deir Ezzor,Dayr az Zawr
SY|Dar'a|Daraa,Deraa
SY|Tartus|Tartous
JO|Zarqa|Az Zarqa,Al Zarqa,الزرقاء
LB|Beirut|Beyrouth,Bayrut
LB|Tripoli|Tarabulus
LB|Sidon|Saida
LB|Tyre|Sour,صور
IL|Jerusalem|Al Quds,Quds,القدس الشريف
PS|East Jerusalem|Al Quds,Quds,القدس الشريف
PS|Gaza|Gaza City,Ghazzah,مدينة غزة
PS|Hebron|Al Khalil,El Khalil
PS|Khan Yunis|Khan Younis,خانيونس
PS|Jabalya|Jabalia,Jabaliya
PS|Dayr al Balah|Deir al Balah
PS|Tulkarm|Tulkarem
PS|Bethlehem|Bayt Lahm,Beit Lahm
PS|Jericho|Ariha
PS|Janin|Jenin
EG|Cairo|Al Qahirah,Al Qahira
EG|Alexandria|Al Iskandariyah
EG|Giza|Al Jizah,El Giza
EG|Suez|As Suways,السويس
EG|Port Said|Bur Said,بور سعيد
EG|Al Mansurah|Mansoura,Mansourah,El Mansoura,المنصورة
EG|Al Mahallah al Kubra|Mahalla,El Mahalla El Kubra
EG|Al Fayyum|Fayoum,Faiyum
EG|Assiut|Asyut
EG|Bani Suwayf|Beni Suef
EG|Minya|Al Minya,El Minya
EG|Sharm el-Sheikh|Sharm Al Sheikh
LY|Tripoli|Tarabulus
LY|Benghazi|Banghazi
TN|Kairouan|Al Qayrawan
DZ|Algiers|Alger,Al Jazair,الجزائر العاصمة
MA|Marrakesh|Marrakech
MA|Fes|Fez
MA|Tangier|Tanger,Tangiers
MA|Rabat|الرباط
MA|Agadir|أغادير
SD|Khartoum|Al Khartum,الخرطوم
SD|Omdurman|Umm Durman
SD|Port Sudan|Bur Sudan,بور سودان
SD|El Obeid|Al Ubayyid,الأبيض
SD|El Fasher|Al Fashir
SO|Mogadishu|Muqdisho,Mogadiscio
SO|Hargeysa|Hargeisa,هرجيسا
TR|Istanbul|استانبول
TR|Gaziantep|غازي عنتاب
TR|Mersin|مرسين
IR|Tehran|Teheran
IR|Isfahan|Esfahan
IR|Mashhad|Mashad,Meshed
IR|Qom|Qum
IR|Orumiyeh|Urmia
IR|Ahvaz|Ahwaz,Al Ahwaz
AF|Kabul|كابول
AF|Kandahar|Qandahar
AF|Mazar-e Sharif|Mazar i Sharif
AF|Herat|هرات
PK|Peshawar|بشاور
IN|Mumbai|Bombay,بومباي
IN|Kolkata|Calcutta
IN|Chennai|Madras
IN|Bengaluru|Bangalore
IN|New Delhi|نيودلهي
IN|Hyderabad|حيدر أباد
IN|Kozhikode|Calicut
IN|Thiruvananthapuram|Trivandrum
IN|Varanasi|Benares,Banaras
IN|Vadodara|Baroda
IN|Prayagraj|Allahabad
IN|Kochi|Cochin
BD|Dhaka|Dacca,داكا
BD|Chattogram|Chittagong
BD|Comilla|Cumilla
BD|Barishal|Barisal
ID|Jakarta|Djakarta,جاكرتا
ID|Yogyakarta|Jogjakarta,Jogja
ID|Surakarta|Solo
MY|Kuala Lumpur|كوالا لمبور
MY|Johor Bahru|Johor Baru
MY|George Town|Penang
MY|Malacca|Melaka
KZ|Astana|Nur Sultan,Nursultan,أستانا
KZ|Almaty|Alma Ata
UZ|Tashkent|Toshkent
UZ|Samarkand|Samarqand
UZ|Bukhara|Buxoro,Bukhoro
UZ|Andijon|Andijan
TM|Ashgabat|Ashkhabad
XK|Pristina|Prishtina
RU|Moscow|Moskva
RU|Saint Petersburg|St Petersburg,St. Petersburg,سان بطرسبرغ
UA|Kyiv|Kiev
UA|Odesa|Odessa
UA|Kharkiv|Kharkov
US|New York City|NYC
US|Washington|Washington DC,Washington D.C.
DE|Koln|Cologne,كولونيا
DE|Munich|Munchen,ميونيخ
NL|The Hague|Den Haag
AT|Vienna|Wien
CH|Geneva|Geneve
BE|Brussels|Bruxelles
IT|Rome|Roma
IT|Milan|Milano
PT|Lisbon|Lisboa
CN|Beijing|Peking
HK|Hong Kong|Hongkong
MM|Yangon|Rangoon
VN|Ho Chi Minh City|Saigon
"""

    /** One place of the gazetteer and its other spellings, all as [searchKey] writes them. */
    internal class Entry(val countryCode: String, val name: String, val spellings: List<String>)

    internal val entries: List<Entry> by lazy {
        LIST.trim().lines().map { line ->
            val (cc, name, others) = line.split('|')
            Entry(cc, searchKey(name), others.split(',').map(::searchKey))
        }
    }

    /** The other spellings of the place the gazetteer calls [name] in [countryCode], as [searchKey] writes them. */
    fun of(countryCode: String, name: String): List<String> {
        val key = searchKey(name)
        return entries.firstOrNull { it.countryCode == countryCode && it.name == key }?.spellings.orEmpty()
    }

    /** A name as the place searches compare it: [WorldPlaces.fold], a hyphen as a space, and no apostrophes. */
    fun searchKey(s: String): String = WorldPlaces.fold(s).replace('-', ' ').replace("'", "").trim()
}
