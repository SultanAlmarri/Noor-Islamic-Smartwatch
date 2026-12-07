# Glossary: Turkish (`tr`, Türkçe), 0.34

Made by AI (translation helper t1, 7 December 2026), before the strings were translated, and followed by them.
**Not yet read by a native speaker**: the language ships marked "Beta". Confidence: ✔ read at the authority's own
page in this session; ● well established, from memory; ? uncertain (alternatives given).

Authority: Diyanet İşleri Başkanlığı (namazvakitleri.diyanet.gov.tr) for the timetable and the Hijri months. Tone:
formal ("siz"; imperatives in "-in/-ın": "Tekrar deneyin", as Turkish Android and iOS). Clock: 24 h; AM/PM when
shown: **ÖÖ / ÖS** (CLDR). ":" as the separator. Apostrophe: the typographic ’ (U+2019) before suffixes on proper
names ("Minhad’ın"), never a bare ' (Android needs it escaped).

## Prayers and times

| English (app) | Turkish (timetable) | The prayer itself | Conf. | Note |
|---|---|---|---|---|
| Fajr | İmsak | sabah namazı | ✔ | Diyanet's timetable, read 7 Dec 2026: "İmsak, Güneş, Öğle, İkindi, Akşam, Yatsı". The app's first time is the start of Fajr, which Diyanet labels İmsak; the prayer and its Adhan are "sabah" ("Sabah ezanı", "sabah namazı vakti"). Reviewer to confirm. |
| Shuruq | Güneş | — | ✔ | "Güneş vakti"; in a sentence "güneş doğuşu". |
| Dhuhr | Öğle | öğle namazı | ✔ | |
| Asr | İkindi | ikindi namazı | ✔ | |
| Maghrib | Akşam | akşam namazı | ✔ | |
| Isha | Yatsı | yatsı namazı | ✔ | |
| Jumu'ah | Cuma | Cuma namazı | ● | |

**Grammar (the hard part).** A suffix on a prayer's name depends on its vowels (İkindi’den, Akşam’dan, Öğle’den).
The resource frames never put a suffix on an inserted name: they add the fixed noun **vakti** ("time") and suffix that
instead: "%1$s vaktine %2$s kaldı" (Asr in 15 min), "%2$s vaktinden %1$s önce" (15 min before Asr), "%1$s vakti
%2$s önce girdi" (Asr began 15 min ago), "%1$s vakti" (Time for Asr). The same trick for watches ("%1$s
cihazında") and times ("Bitiş: %s" instead of "%s’e kadar"). The forms a code-built sentence needs, should one be
wanted: ablative İmsak’tan, Güneş’ten, Öğle’den, İkindi’den, Akşam’dan, Yatsı’dan, Cuma’dan; dative İmsak’a,
Güneş’e, Öğle’ye, İkindi’ye, Akşam’a, Yatsı’ya, Cuma’ya. Capitals: "İKİNDİ" (dotted İ): `uppercase()` must be given
the Turkish locale (plan 1.4).

## Religious words

| English | Turkish | Conf. | Note |
|---|---|---|---|
| prayer (the act) | namaz | ● | |
| prayer times | namaz vakitleri | ✔ | Diyanet's site title. |
| Adhan | ezan | ● | |
| Iqamah | kamet | ● | |
| Qibla | kıble | ● | "Kıble" capitalised as a title. |
| Kaaba | Kâbe | ● | |
| Masjid al-Haram | Mescid-i Haram | ● | |
| Makkah, Madinah, Al-Quds | Mekke, Medine, Kudüs | ● | Turkish names, used for the Adhan voices too. |
| du'a | dua | ● | |
| dhikr | zikir | ● | |
| tasbih | tesbih | ● | the counter is "zikirmatik" in speech; the app's tool is "Tesbih". |
| Suhoor / Iftar | sahur / iftar | ● | |
| fasting | oruç | ● | |
| obligatory prayer | farz namaz | ● | |
| prostration | secde | ● | |
| hadith | hadis | ● | |
| Sunnah | Sünnet | ● | |
| Zakat al-Fitr | fitre (sadaka-i fıtır) | ● | "fitre". |
| sacrifice | kurban | ● | |
| night prayer | gece namazı | ● | |
| preferred time | müstehap vakit | ? | fiqh term; reviewer to confirm (alternative "vakt-i muhtar"). |
| the hour on Friday (when du'a is answered) | Cuma günü icabet saati | ? | "icabet saati" is the established Turkish name of that hour; the English is literal ("the hour on Friday"). |
| Hanafi, Shafi'i, Maliki, Hanbali | Hanefi, Şafii, Maliki, Hanbeli | ● | Diyanet writes Hanefî, Şâfiî... with circumflexes; plain letters chosen (the font and the screens). |
| "May Allah accept it" | Allah kabul etsin | ● | |
| Allah | Allah | ✔ | never translated. |
| the prophet Dawud | Hz. Davud | ● | |

## Islamic days the app names

| English | Turkish | Conf. |
|---|---|---|
| Ramadan | Ramazan | ● |
| Eid al-Fitr | Ramazan Bayramı | ● |
| Eid al-Adha | Kurban Bayramı | ● |
| Day of Arafah | Arefe Günü | ● |
| Ashura / Tasu'a | Aşure Günü / Tasua | ● |
| Days of Tashreeq | Teşrik günleri | ● |
| White Days | Eyyâm-ı Bîz (everyday: "beyaz günler") | ? |
| Laylat al-Qadr | Kadir Gecesi | ● |
| The last ten nights | Son on gece | ● |

## Hijri months (Diyanet)

Full: Muharrem, Safer, Rebiülevvel, Rebiülahir, Cemaziyelevvel, Cemaziyelahir, Recep, Şaban, Ramazan, Şevval,
Zilkade, Zilhicce (✔ for Cemaziyelahir: Diyanet's page showed "28 Cemaziyelahir 1448" on 7 Dec 2026; ● for the
rest). Short (proposed, ?): Muh., Saf., Reb. I, Reb. II, Cem. I, Cem. II, Rec., Şab., Ram., Şev., Zilk., Zilh.
Year mark: Diyanet writes the year bare ("1448"); where a mark is needed: **H.** ("1448 H.").

## Calendar

- Gregorian months: Ocak, Şubat, Mart, Nisan, Mayıs, Haziran, Temmuz, Ağustos, Eylül, Ekim, Kasım, Aralık;
  short Oca, Şub, Mar, Nis, May, Haz, Tem, Ağu, Eyl, Eki, Kas, Ara.
- Weekdays: Pazar, Pazartesi, Salı, Çarşamba, Perşembe, Cuma, Cumartesi; short Paz, Pzt, Sal, Çar, Per, Cum, Cmt.
- Date: "4 Kasım 2026 Çarşamba" (the weekday last, as the OS writes it).
- Ordinals: a dot after the number ("Ramazan’ın 27. gecesi").
- Units: saat (sa), dakika (dk), saniye (sn), gün, km. A noun after a number stays singular ("5 dakika"), so the
  plurals' one and other are the same.

## The app's own words

| English | Turkish |
|---|---|
| Minhad, Minhad Studio, Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Play Store, Wear OS | unchanged (suffixes after ’: Minhad’ın, Google Play’den) |
| Settings | Ayarlar |
| watch | saat (akıllı saat); "saatiniz" for "your watch" |
| phone | telefon |
| watch face | saat kadranı |
| widget | widget |
| alarm | alarm |
| notification | bildirim |
| countdown | geri sayım |
| scenery | manzara |
| update | güncelle |
| Done | Bitti |
| Do Not Disturb | Rahatsız Etmeyin |
| Alarms & reminders | Alarmlar ve hatırlatıcılar |
| Developer options | Geliştirici seçenekleri |
| Snooze | Ertele |

## Strings left out (religious source texts, rule 7)

**None**, for the same reason as Indonesian (`docs/glossary/in.md`): the hadith texts, their translations, the
du'a wording and the dhikr meanings are in code, not in these resource files. `adhan_source` and the watch's
`source_watch` are interface labels and were translated. The Class C wording (`dua_*`, `day030_do_*`, alert
sentences) is translated and is for the reviewer first.

## Words written from code (`shared/.../values-tr/strings_core.xml`)

Prayers İmsak, Güneş, Öğle, İkindi, Akşam, Yatsı (so every alert frame reads "İkindi vakti", "Öğle vaktinden 15 dk
önce"); weekdays Monday first; compass letters K, D, G, B (kuzey, doğu, güney, batı); decimal mark ","; percent
"%48" (Turkish puts the sign first); spans "1 sa 23 dk", "1 sa 23 dk sonra"; seconds "sn"; dates "4 Kasım 2026",
"4 Kasım 2026 Çarşamba"; Hijri era "H."; AM/PM "ÖÖ"/"ÖS"; Ramadan begins = "Ramazan Başlangıcı" (Diyanet's list of
religious days); White Days = "Eyyâm-ı Bîz"; heart-rate unit "bpm" (?: "atım/dk" is also seen); Palestine =
"Filistin".

## Pass 2 (7 December 2026)

Every frame with an inserted name was re-read for suffixes: none falls on a placeholder (prayer names take "vakti",
watches "cihazında", times "bitiş"/":", sizes "sınırını aşıyor"). Back-translated 40 strings; corrections: "kısa
sürümü çalındı" → "kısa sürüm çalındı", "Seçiminiz gibi" → "Seçtiğiniz gibi", "kısa geçişler eklendi" (wrong sense
for "short fades") → "başı ve sonu kısaca yumuşatıldı", "İmsakiye" (reads as Ramadan's timetable) → "Vakit
çizelgesi" / "Aylık vakitler", "Akrep ve yelkovan" → "İbreler", one Cyrillic letter typed by mistake removed. For the
reviewer first: İmsak vs Sabah for the first time and for "Fajr" in sentences (`a027_at_fajr` "İmsak’ta",
`a026_fajr_adhan` "Sabah ezanı", `noor_remind_title_sunrise`), `dua_friday` ("Cuma günü icabet saati": the
established Turkish name, which says "answered" where the English does not), `dua_midnight_note` ("müstehap vakit"),
the `day030_do_*` lines, and the Samsung menu names in the install guide (from memory).
