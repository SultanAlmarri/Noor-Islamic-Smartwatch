# 0.34: the independent design review of the nine languages (7 December 2026)

A helper with no part in the work looked at every phone screen (01–17), widget and notification render, and the three
watch screens, in Indonesian, Malay, Turkish, French, German, Spanish, Russian, Urdu and Bengali (Robolectric renders
of `feature/034-lang-wire`, not a device). Its findings and what was done (`feature/034-review-fixes`):

## Must-fix (all fixed)

1. **Kilometres with the English thousands comma** ("1,633 km" reads 1.6 km in de/fr/es/ru/tr/in). Fixed: the
   language's own thousands mark (`core_group_mark`: "." de/tr/in/es, U+202F fr, U+00A0 ru, "," ms/ur/bn) and its
   decimal mark for degrees ("259,39°"), in the nine with Western digits only (`Formatter.kilometres`/`degrees`,
   `TextFormat.grouped`/`degrees`, `Words.groupMark`). English, Arabic and Arabic-Indic digits as 0.33.
   `LanguageMarksTest`.
2. **Urdu weekday chips in Latin letters** (Java has no Urdu narrow day names: "S M T W T F S"). Fixed: a language
   without its own one-letter days (`hasLetters`) shows the short names, smaller, in the chips, and says the days in
   words in the alarm list where seven letters stood.
3. **The English privacy policy laid out right to left in Urdu.** Fixed: the policy is laid out in its own
   direction, under a line in the reader's language saying it is in English only (`privacy_english_only`, all eleven).
4. **German "Sonnenaufgang" cut in the alarm's wheel.** Fixed: the wheel takes the short names. (On the way: a
   short name equal to English's, German "Shuruq", was taken for a missing translation; every language now writes its
   short names, and they are read as given.)

## Should-fix

1. Turkish "öö/ös" in the time columns against "ÖÖ/ÖS" elsewhere: checked in fresh renders: they are capitals
   ("ÖÖ/ÖS", no code lowercases them); Plex's capital Ö is round, and at 12 sp it stands exactly as tall as English "AM".
2. Urdu AM/PM order differs between the header ("3:14 PM") and the rows ("PM 5:09"): kept. The rows put the marker
   on the leading side as Arabic's rows do ("ص 5:09"); a change would touch Arabic's look too.
3. Spanish home date leaving "2026" alone on a line: fixed (the short form where the long one does not fit, the nine
   only).
4. The watch calendar's era alone on a line: fixed (a no-break space between year and era in the nine; the
   notification's era trimming accepts it).
5. The privacy policy English in the nine without a word: fixed (3 above).
6. Spanish date widget without the occasion's name: fixed ("Inicio del Ramadán", short enough for its column).
7. Urdu "X از Y" (Persian): fixed, "12/33" (no spaces, so the numbers keep their order in a right-to-left line).
8. German "Sonnenaufgang" squeezed in the Today widget: fixed by the short names.

## Nits (fixed)

The watch's Hijri calendar titles (fr "Calendrier hégirien", es "Calendario islámico", ru "Хиджра"); German
"Gebetserinnerungen" for "Gebetshinweise"; Russian numbers kept with their units (no-break space in the plurals);
Spanish "Horarios de oración para"; French "Vibrer" in both places.

## Found fine

Turkish dotted İ in capitals; the Russian genitive after "до"; Urdu mirrored everywhere except the sky (as intended);
Bengali's joined letters and bold weights; Spanish "a. m./p. m."; Malay and Indonesian terms consistent across app and
widgets; the compass letters in all nine; no English left on translated screens apart from the accepted items.
