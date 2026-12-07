# Translation brief (0.34), for each translation helper

Minhad is an Islamic prayer-time app (phone + Wear OS watch). It ships in English (default, `values/`) and Arabic
(`values-ar/`). Release 0.34 adds nine languages, marked "Beta" in the app until a native speaker confirms them. Read
`/home/user/Noor-Islamic-Smartwatch/CLAUDE.md` (rules 6, 7, 9 especially) and `docs/LANGUAGES_PLAN.md` in your worktree
(sections 1.4–1.6: scripts, digits, plurals, and the TABLES of prayer names and religious/calendar words per language
with the authority each follows; 4: religious content; 5: the translation process).

Your worktree is a checkout of `release/034`. DO NOT RUN GRADLE (the machine's build lock is busy with the code
work; you don't need it). You write resource files only:
- phone: `app/src/main/res/values-<tag>/` — one file per English file: strings.xml, strings_face.xml, strings_moon.xml,
  strings_studio032.xml, strings_studio033.xml, strings_support.xml, strings_watch032.xml (same file names);
- watch: `wear/src/main/res/values-<tag>/` — strings.xml, strings_face.xml, strings_health.xml;
- alerts: `alerts/src/main/res/values-<tag>/strings.xml`.
Android tags: Indonesian `in` (the legacy tag Android still resolves), Malay `ms`, Turkish `tr`, French `fr`, German
`de`, Spanish `es`, Russian `ru`, Urdu `ur`, Bengali `bn`.

## Rules
1. **Glossary first** (`docs/glossary/<tag>.md`): the five prayers, Shuruq/sunrise, Jumu'ah, Adhan, Iqamah if used,
   Qibla, Hijri months (full + short as the app uses them), weekdays, Islamic days/events the app names (Ramadan,
   Eid al-Fitr, Eid al-Adha, Arafah, Ashura, Tashreeq, the white days, the last ten nights…), du'a, dhikr, tasbih, AM/PM
   conventions, the app's own terms (Minhad Studio stays "Minhad Studio"; "Minhad" never translated; "Galaxy Watch",
   "Samsung Health", "Google Play" never translated). Follow the plan's tables and the named authority (Diyanet, Kemenag,
   JAKIM, etc.); where communities differ or you are unsure, write the alternatives and why you chose one — do not guess
   silently.
2. **Translate every `<string>`, `<plurals>` and `<string-array>`** in those English files, except: anything marked
   `translatable="false"` (skip); and **religious source texts** — hadith texts, their translations, du'a wording,
   narrator chains, book references and anything in the du'a-times/Islamic-days evidence (strings whose names contain
   `evidence`, `hadith`, `narr`, `source`, `dua_text`, `dhikr_meaning`, or whose English value is a quoted hadith) —
   leave them OUT of your file entirely so Android falls back to the English published translation (rule 7: no
   translation of hadith may be written by us). List every string you left out for that reason in the glossary file.
3. Keep every placeholder exactly (`%1$s`, `%2$d`, `%%`), every escape (`\'`, `\"`, `\n`, `&#160;`, `&amp;`), every
   XML entity, and markup (`<b>`, `<xliff:g>`). Reorder placeholders freely (that is why they are numbered). Apostrophes
   must be escaped (`\'`) or the build fails.
4. **Plurals** use the language's own CLDR categories (Russian: one/few/many/other; Arabic is not yours; Indonesian,
   Malay, Turkish: other only (+ one if CLDR has it: Turkish has one/other), French/Spanish one/many/other where
   CLDR 42+ defines many; German one/other; Urdu one/other; Bengali one/other).
5. **Length**: the app's layouts are tight (buttons, chips, the notification, widgets, watch screens). Prefer the
   shortest natural wording; where the English is a short label, keep it short. Write a `<!-- long -->` comment next to
   any translation more than 40% longer than the English, so the lead checks it on screen.
6. **Tone**: calm, plain, respectful; the app speaks like Apple's own apps do in that language (formal vs informal:
   use the convention of the OS in that language — e.g. German "Sie", French "vous", Spanish "tú" is common in iOS
   Spanish, Russian "вы", Turkish formal; Indonesian/Malay neutral). Religious terms per the glossary.
7. **Do not** add strings, change English or Arabic files, or touch code.

## Process (two passes)
- Pass 1: translate.
- Pass 2: re-read each file AS A NATIVE READER would, string by string against the English: meaning, grammar
  (agreement with numbers, case endings around placeholders — e.g. Russian/Turkish when a prayer name is inserted:
  if a sentence cannot be grammatical with an inserted name, choose a construction that works, e.g. "Prayer: %1$s"),
  terminology against the glossary, length. Back-translate into English the 40 hardest strings and compare.
- Validate the XML: `python3 -c "import xml.dom.minidom,sys; [xml.dom.minidom.parse(f) for f in sys.argv[1:]]" <files>`
  and check every placeholder set equals the English one's (write a small Python checker; run it on all your files).

## Deliver
Commit (named files; message ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and
`Claude-Session: https://claude.ai/code/session_013HPdtgteqdPAJD1cFxW8W7`) and push your branch. Report: strings
translated per language, strings left out (religious), the uncertain terms with your choice, and the `<!-- long -->`
count.
