"""What GeoNames keeps in its name fields that is no part of a place's name (26 December 2026), and what is made of it.

For build_gazetteer.py (a new list from GeoNames' files) and mend_names.py (the list Minhad ships, without a new one):
  - an editor's note ("Redford DUPLICATE OF https://...") is no place: the row is left out;
  - an office's note in brackets goes ("City of Milford (balance)"), unless the place would then read as another one of
    the list does, line for line ("South Horizons (Estate)" beside "South Horizons"); a city's own numbers ("Zürich
    (Kreis 9)") and a river or region that tells two towns apart ("Frankfurt (Oder)") stay;
  - the region or the country behind a comma goes too («سان فرانسيسكو، قرطبة», "Mianzhu, Deyang, Sichuan"): it stands under
    the name wherever a place is chosen. By the same measure: where two rows would then read the same, the comma stays;
  - a first name in two scripts keeps its Latin one ("Sidi Senoussi سيدي سنوسي"), and its Arabic one is the Arabic name
    where the place has none;
  - an "Arabic" name in another language of the same script (Uyghur, Kurdish, Pashto, Sindhi, Persian, Malay) is none: the
    screens then show the English one, as for every place without an Arabic name. Known by its letters, by the joiner that
    only the others write, or by a country's name in Persian behind it. A Persian name with none of these cannot be told
    from an Arabic one by a rule, and is left ("Hamme" «ام»);
  - a word that only says what the place is («حارة», "quarter") is none either.

Nothing is translated, transliterated or guessed. A name that is changed is kept behind a '|' in the same field: it is
never shown, the search still finds the place by it, and a place saved under it is known again.
"""
import collections, re, unicodedata

ARABIC = re.compile(r'^[؀-ۿ\s\-‌‍\'’ـ]+$')
# Letters no Arabic word is written with: Persian, Urdu, Uyghur, Kurdish, Pashto, Sindhi, Kashmiri. (ڤ and ڨ stand for v
# and for g in Arabic itself, in Tunisia and Algeria above all.)
NOT_ARABIC_LETTERS = set('پچژگیکٹڈڑںھہےۀې' + 'ەۇۆۈۋێڭڵړږډګټڼځڅښ' + 'ٺٽٿڀڃڄڇڌڍڏڙڦڪڳڱڻ')
# A country (CLDR's names) or a region in Persian behind the comma: the name before it is Persian's too.
PERSIAN_TAILS = {'آلمان', 'فرانسه', 'ارمنستان', 'غنا', 'ایتالیا', 'انگلستان', 'لس آنجلس', 'ونتو'}
MALAY_WRITTEN = {'MY', 'BN', 'SG', 'ID', 'TH'}   # there ڤ is the p of Malay in Arabic letters
ONLY_ARABIC = set('إأؤةيك')                       # letters Persian does not write (it has ی and ک of its own)
KINDS = {'حارة', 'قرية', 'مدينة', 'بلدة', 'حي', 'محلة', 'عين'}
COMMA = re.compile(r'\s*[،,٬]\s*')
# The countries GeoNames writes behind the Arabic names of regions of theirs.
COUNTRY_TAILS = {'أنتيغوا وبربودا', 'بربادوس', 'باربادوس', 'الكاميرون', 'دومينيكا', 'فيجي', 'جامايكا', 'ليختنشتاين', 'رواندا', 'سيشيل'}
OFFICE = re.compile(r'\s*\((?:balance|Estate|[IVX]+(?:\s*&\s*[IVX]+)*|[^()]*\bDist\.?)\)$')
EDITOR = re.compile(r'\bDUPLICATE\b|https?:|www\.')
LOOKALIKE = str.maketrans('АВЕКМНОРСТУХаеорсухіјѕ', 'ABEKMHOPCTYXaeopcyxijs')


def script(ch):
    n = unicodedata.name(ch, '').split(' ')[0]
    return {'MODIFIER': None}.get(n, n) if ch.isalpha() else None


def scripts(s):
    return {x for x in map(script, s) if x}


def first_name(name):
    """GeoNames' own name -> (the Latin name, the Arabic one written behind it or ''); (None, '') where it is no place."""
    if EDITOR.search(name):
        return None, ''
    s, behind = name, ''
    if s and unicodedata.category(s[0]) == 'Mn':        # a mark with no letter to stand on
        s = s.lstrip(''.join({c for c in s if unicodedata.category(c) == 'Mn'}))
    if scripts(s) == {'LATIN', 'ARABIC'}:
        m = re.match(r'^([^؀-ۿ]+?)[\s,،(\-]*([؀-ۿ][؀-ۿ\s]*)\)?$', s)
        if m:
            s, behind = m.group(1).strip(), m.group(2).strip()
    if scripts(s) == {'LATIN', 'CYRILLIC'}:             # one letter of the other alphabet that looks the same
        t = s.translate(LOOKALIKE)
        if scripts(t) == {'LATIN'}:
            s = unicodedata.normalize('NFC', t)
    return s, behind


def shortened(rows):
    """[rows]: (country, region, name) of every place of a list, as a row of a search shows them in one language. -> the names,
    without the offices' notes and what stands behind a comma, where the row then still reads as no other does."""
    short = [without_area(OFFICE.sub('', n), region, country) for country, region, n in rows]
    return told_apart(rows, {i: s for i, s in enumerate(short) if s != rows[i][2]})


def without_area(n, region, country):
    """A name without the region, the country or the district behind its comma, by which GeoNames tells two of one name apart.
    In a Latin name only the region itself: else the comma is the name's own ("Sant Pere, Santa Caterina i La Ribera")."""
    head, *tail = COMMA.split(n)
    return head if tail and (tail[-1] == region or is_arabic(head, country)) else n


def region_name(n):
    """A region's Arabic name without the country behind it, and without the joiner of other languages."""
    head, *tail = COMMA.split(' '.join(n.replace('\u200c', ' ').split()))
    return head if tail and tail[-1] in COUNTRY_TAILS else ' '.join(n.replace('\u200c', ' ').split())


def told_apart(rows, shorter):
    """The names of [rows], with the [shorter] ones (by index) where no other row then reads the same."""
    after = collections.Counter((c, region, shorter.get(i, n)) for i, (c, region, n) in enumerate(rows))
    return [shorter[i] if i in shorter and after[(c, region, shorter[i])] == 1 else n for i, (c, region, n) in enumerate(rows)]


def is_arabic(n, country=''):
    """True for a name in Arabic, as far as its letters tell."""
    if not n or ARABIC.match(n) is None or set(n) & NOT_ARABIC_LETTERS or not any('ء' <= ch <= 'ي' for ch in n):
        return False
    if '\u200c' in n and not set(n) & ONLY_ARABIC:
        return False
    if 'ڤ' in n and country in MALAY_WRITTEN:
        return False
    parts = COMMA.split(n)
    return not (len(parts) > 1 and parts[-1] in PERSIAN_TAILS) and n not in KINDS


def arabic_name(n, country=''):
    """The Arabic name as it is shown: '' where [n] is none, else [n] in Arabic's own letters and without an office's note."""
    if not is_arabic(n, country):
        return ''
    n = ' '.join(n.replace('ٲ', 'أ').replace('\u200c', ' ').split())
    m = re.match(r'^(.+?)-(.+) سابقا$', n)               # "Nasser, formerly Bush"
    return m.group(1) if m else n


def keep_old(new, old):
    """The field of the list: the name shown, and behind it the one it replaces."""
    return new if new == old or not old else new + '|' + old
