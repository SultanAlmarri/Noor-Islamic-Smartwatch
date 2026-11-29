#!/usr/bin/env python3
"""
(0.30) Checks the hadith texts a Kotlin evidence file holds against two open datasets that copy sunnah.com:
fawazahmed0/hadith-api (check 1) and AhmedBaset/hadith-json v1.2.0 (check 2). For every `Evidence(...)` it reports
whether its Arabic is, character for character (vowels and right-to-left marks included, in Unicode's canonical
order), part of a hadith of its
first book in each dataset, and whether the letters of its English are, whole and in order, in that hadith's English
in each dataset. It reads only; it changes nothing. See docs/ISLAMIC_DAYS_030.md, section 2.

    python3 -I tools/hadith/check_texts.py core/prayer/src/main/kotlin/com/noor/prayer/calendar/IslamicDays.kt [data dir]
    (also core/prayer/src/main/kotlin/com/noor/prayer/dua/DuaEvidence.kt, the times of du'a)

The datasets (about 100 MB) are downloaded into the data dir (default: a folder under /tmp) the first time.
"""
import json, os, re, subprocess, sys, unicodedata

BOOKS = {'BUKHARI': 'bukhari', 'MUSLIM': 'muslim', 'ABU_DAWUD': 'abudawud', 'TIRMIDHI': 'tirmidhi', 'NASAI': 'nasai'}
FA = 'https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/{lang}-{book}.min.json'
HJ = 'https://raw.githubusercontent.com/AhmedBaset/hadith-json/v1.2.0/db/by_book/the_9_books/{book}.json'


def fetch(url, path):
    if not os.path.exists(path) or os.path.getsize(path) == 0:
        subprocess.run(['curl', '-sL', '--max-time', '300', '-A', 'scenery-tools/1.0', '-o', path, url], check=True)
    with open(path, encoding='utf-8') as fh:
        return json.load(fh)


def unescape(s):
    return re.sub(r'\\u([0-9A-Fa-f]{4})', lambda m: chr(int(m.group(1), 16)), s).replace('\\"', '"').replace('\\$', '$')


def letters(s):
    return re.sub(r'[^A-Za-z0-9]', '', s).lower()


def main():
    src = open(sys.argv[1], encoding='utf-8').read()
    data = sys.argv[2] if len(sys.argv) > 2 else '/tmp/minhad-hadith-data'
    os.makedirs(data, exist_ok=True)
    blocks = re.findall(r'private val (\w+) = Evidence\(\s*listOf\((.*?)\),\s*"(.*?)",\s*"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"', src, re.S)
    cache = {}

    def book(b):
        if b not in cache:
            cache[b] = (fetch(FA.format(lang='ara', book=b), f'{data}/fa-ara-{b}.json')['hadiths'],
                        fetch(FA.format(lang='eng', book=b), f'{data}/fa-eng-{b}.json')['hadiths'],
                        fetch(HJ.format(book=b), f'{data}/hj-{b}.json')['hadiths'])
        return cache[b]

    bad = 0
    for name, sources, _chain, ar, en in blocks:
        ar, en = unescape(ar), unescape(en)
        b = BOOKS.get(re.search(r'Book\.(\w+)', sources).group(1))
        if b is None:
            print(f'--  {name:20} not in the two datasets (al-Albani\'s Sahih al-Jami\'): not checked here')
            continue
        fa_ar, fa_en, hj = book(b)
        # Compared in Unicode's canonical order (NFC): the order in which a letter's marks are stored (a shadda before or
        # after its fatha) does not change the text, and editors store them differently.
        nfc = lambda x: unicodedata.normalize('NFC', x)
        one = [h for h in fa_ar if nfc(ar) in nfc(h['text'])]
        two = [h for h in hj if nfc(ar).replace(' ', '') in nfc(h['arabic']).replace('\n', '').replace(' ', '')]
        exact = any(ar in h['text'] for h in one)
        en1 = [e['text'] for h in one for e in fa_en if e['hadithnumber'] == h['hadithnumber']]
        en2 = [h['english']['narrator'] + ' ' + h['english']['text'] for h in two]
        le = letters(en.replace('…', ''))
        # The second dataset writes "(p.b.u.h)" for "(ﷺ)" in places.
        ok1 = any(le in letters(x) for x in en1)
        ok2 = any(le in letters(x.replace('(p.b.u.h)', '')) for x in en2)
        ok = bool(one) and bool(two) and ok1 and ok2
        bad += not ok
        print(f"{'ok ' if ok else 'BAD'} {name:20} {b:9} Arabic: check 1 {bool(one)}{' (byte for byte)' if exact else ''}, check 2 {bool(two)}; English: check 1 {ok1}, check 2 {ok2}")
    print(f'{len(blocks)} texts, {bad} not confirmed')
    sys.exit(1 if bad else 0)


if __name__ == '__main__':
    main()
