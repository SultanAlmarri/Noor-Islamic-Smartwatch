#!/usr/bin/env python3
"""python tools/geo/test_names.py: the rules of names.py on the names they were made for, and on names they must leave alone;
and what the two tools that use them make of a place."""
import contextlib, io, os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_gazetteer
import mend_names
import names as N


class Names(unittest.TestCase):
    def first(self, old, new, arabic=''):
        self.assertEqual((new, arabic), N.first_name(old), old)

    def arabic(self, old, new, country=''):
        self.assertEqual(new, N.arabic_name(old, country), old)

    def test_a_note_is_no_place(self):
        self.first('Redford DUPLICATE OF https://www.geonames.org/5006917/redford.html', None)

    def shortened(self, *names):
        return N.shortened([('HK', 'Region', n) for n in names])

    def test_an_office_note_goes(self):
        self.assertEqual(['City of Milford', 'South Horizons', 'Lower Wong Tai Sin Estate', 'V.S.K.Valasai'],
                         self.shortened('City of Milford (balance)', 'South Horizons (Estate)', 'Lower Wong Tai Sin Estate (I & II)', 'V.S.K.Valasai (Dindigul-Dist.)'))

    def test_a_note_that_tells_two_rows_apart_stays(self):
        self.assertEqual(['South Horizons', 'South Horizons (Estate)'], self.shortened('South Horizons', 'South Horizons (Estate)'))
        self.assertEqual(['Choi Wan (I)', 'Choi Wan (II)'], self.shortened('Choi Wan (I)', 'Choi Wan (II)'))
        self.assertEqual(['سان خوسيه، أوكسيدينتال', 'سان خوسيه، ميندورو'], self.shortened('سان خوسيه، أوكسيدينتال', 'سان خوسيه، ميندورو'))
        self.assertEqual(['سان خوسيه', 'سان خوسيه، ميندورو'], self.shortened('سان خوسيه', 'سان خوسيه، ميندورو'))
        # (Another region under the name tells them apart.)
        self.assertEqual(['Milford', 'Milford'], N.shortened([('US', 'Connecticut', 'Milford (balance)'), ('US', 'Ohio', 'Milford')]))

    def test_what_stands_behind_a_comma_goes(self):
        self.assertEqual(['سان فرانسيسكو', 'مورريتا', 'هايلاند', 'سان خوان'],
                         self.shortened('سان فرانسيسكو، قرطبة', 'مورريتا، ريفيرسيدي، كاليفورنيا', 'هايلاند ،مقاطعة ليك', 'سان خوان، الأرجنتين'))
        self.assertEqual(['Mianzhu', 'Misato'], N.shortened([('CN', 'Sichuan', 'Mianzhu, Deyang, Sichuan'), ('JP', 'Saitama', 'Misato, Saitama')]))
        # (Not the name's own comma, and not a district's own name behind its town's.)
        for region, n in (('Catalonia', 'Sant Pere, Santa Caterina i La Ribera'), ('Schaffhausen', 'Thayngen, Altdorf')):
            self.assertEqual([n], N.shortened([('XX', region, n)]))

    def test_a_region_without_its_country(self):
        self.assertEqual('سانت جيمس', N.region_name('سانت جيمس، بربادوس'))
        self.assertEqual('شان', N.region_name('شان ، ليختنشتاين'))
        self.assertEqual('مقاطعة جليل آباد', N.region_name('مقاطعة جليل\u200c آباد'))
        for n in ('سبانش، ويلز', 'بوينس آيرس', ''):   # (one name with a comma in it: not ours to mend)
            self.assertEqual(n, N.region_name(n))

    def test_what_tells_two_places_apart_stays(self):
        for n in ('Zürich (Kreis 9)', 'Zürich (Kreis 9) / Altstetten', 'Frankfurt (Oder)', 'Kempten (Allgäu)', 'Dainava (Kaunas)', 'Miguel Alemán (La Doce)',
                  'Benzdorp (Monte Hermon)', 'Mianzhu, Deyang, Sichuan', 'Al Qusais 1', 'Khuzām', 'Ar Ra’s al Akhḑar', 'Wuriz̲h̲ō Nāw', 'Hawai‘i'):
            self.first(n, n)
            self.assertEqual([n], self.shortened(n))

    def test_one_script(self):
        self.first('Sidi Senoussi سيدي سنوسي', 'Sidi Senoussi', 'سيدي سنوسي')
        self.first('Al-Medy Village, قرية المدي', 'Al-Medy Village', 'قرية المدي')
        self.first('Sha\'biyyat Mil\u0435\u0304hah', 'Sha\'biyyat Mil\u0113hah')
        self.first('\u0650Al bathnah', 'Al bathnah')
        for n in ('Черёмушки', 'Присно-2', 'Горно Јаболчиште'):   # (their Latin names are in GeoNames' files, not in the list)
            self.first(n, n)

    def test_other_languages_are_no_arabic(self):
        for n in ('غۇلجا', 'شىخەنزە', 'زومارە عەبدوڵڵا', 'بێجى', 'زړه شرن', 'امرڪوٽ', 'ٺٽو', 'لوستن\u200cآئو', 'شهر البرتس\u200cلاند', 'ديديمبو، انګولا', 'هو٬ غنا', 'لور، آلمان',
                  'استن، فرانسه', 'سوتل، لس آنجلس', 'استه، ونتو', 'حارة', 'عين'):
            self.arabic(n, '')
        self.arabic('بندر تاسيق ڤوتري', '', 'MY')

    def test_arabic_stays(self):
        for n in ('دبي', 'رَأْس ٱلْخَيْمَة', 'غَـيَـاثِي', 'حي ٧ نيسان', 'قطاع ٢٨ - ٣٠', 'إسكالديس-إنجورداني', 'موڤار', 'بئر مشارڨة', 'عين زارة', 'قرية رقم ٦', 'لوخان، مقاطعة بوينس آيرس',
                  'قرطاجنة، كولومبيا', 'ام'):
            self.arabic(n, n)

    def test_a_letter_or_a_note_of_another_hand(self):
        self.arabic('ٲبو عريش', 'أبو عريش')
        self.arabic('إلٰه\u200cآباد', 'إلٰه آباد')
        self.arabic('ناصر-بوش سابقا', 'ناصر')

    def test_the_old_name_is_kept_behind(self):
        self.assertEqual('أبو عريش|ٲبو عريش', N.keep_old('أبو عريش', 'ٲبو عريش'))
        self.assertEqual('|حارة', N.keep_old('', 'حارة'))
        self.assertEqual('سيدي سنوسي', N.keep_old('سيدي سنوسي', ''))
        self.assertEqual('دبي', N.keep_old('دبي', 'دبي'))


class Tools(unittest.TestCase):
    def test_a_new_list(self):
        """build_gazetteer.load on GeoNames' files of a few places: (id, name, plain name, other names, "ar" name, country)."""
        places = [
            (1, 'Redford DUPLICATE OF https://www.geonames.org/5006917/redford.html', 'Redford', '', '', 'US'),
            (2, 'City of Milford (balance)', 'City of Milford (balance)', '', '', 'US'),
            (3, 'Черёмушки', 'Cheremushki', '', '', 'BY'),
            (4, 'Sidi Senoussi سيدي سنوسي', 'Sidi Senoussi', '', '', 'DZ'),
            (5, 'Marl', 'Marl', 'Marl,مارل', 'مارل، آلمان', 'DE'),
            (6, 'Bandar Tasik Puteri', 'Bandar Tasik Puteri', '', 'بندر تاسيق ڤوتري', 'MY'),
            (7, 'Dubai', 'Dubai', '', 'دبي', 'AE'),
        ]
        with tempfile.TemporaryDirectory() as d:
            def put(name, lines):
                p = os.path.join(d, name)
                with open(p, 'w', encoding='utf-8', newline='\n') as f:
                    f.write('\n'.join(lines) + '\n')
                return p
            all_countries = put('all.txt', ['\t'.join([str(i), n, plain, others, '1', '2', 'P', 'PPL', cc, '', '01', '', '', '', '20000', '', '5', 'Etc/UTC', '2026-01-01'])
                                            for i, n, plain, others, _, cc in places])
            alternates = put('alternates.txt', [f'{100 + i}\t{i}\tar\t{ar}\t\t\t\t' for i, _, _, _, ar, _ in places if ar])
            admin1 = put('admin1.txt', ['AE.01\tDubai\tDubai\t50'])
            with contextlib.redirect_stderr(io.StringIO()):
                _, _, got = build_gazetteer.load(all_countries, alternates, admin1)
        self.assertEqual([(2, 'City of Milford (balance)', ''), (3, 'Cheremushki|Черёмушки', ''),
                          (4, 'Sidi Senoussi|Sidi Senoussi سيدي سنوسي', 'سيدي سنوسي'), (5, 'Marl', 'مارل'), (6, 'Bandar Tasik Puteri', ''), (7, 'Dubai', 'دبي')],
                         [(r[0], N.keep_old(r[1], r[12]), N.keep_old(r[2], r[13])) for r in got])

    def test_the_list_there_is(self):
        """mend_names: only the names change, a row that is no place goes, and mending twice changes nothing more."""
        def row(name, ar, cc):
            return ['', name, ar, '100', '200', cc, '01', 'Region', '5000', 'Etc/UTC', '3', '0', 'منطقة']
        self.assertIsNone(mend_names.mend(row('Redford DUPLICATE OF https://www.geonames.org/5006917/redford.html', '', 'US')))
        for old, new in ((('Marl', 'مارل، آلمان', 'DE'), ('Marl', '|مارل، آلمان', 'DE')),
                         (('Sidi Senoussi سيدي سنوسي', '', 'DZ'), ('Sidi Senoussi|Sidi Senoussi سيدي سنوسي', 'سيدي سنوسي', 'DZ')),
                         (('Abū ‘Arīsh', 'ٲبو عريش', 'SA'), ('Abū ‘Arīsh', 'أبو عريش|ٲبو عريش', 'SA')),
                         (('Dubai', 'دبي', 'AE'), ('Dubai', 'دبي', 'AE'))):
            self.assertEqual(row(*new), mend_names.mend(row(*old)))
            self.assertEqual(row(*new), mend_names.mend(row(*new)))
        rows = [row('South Horizons', '', 'HK'), row('South Horizons (Estate)', '', 'HK'), row('Choi Wan Estate (I & II)', '', 'HK'), row('San Francisco', 'سان فرانسيسكو، قرطبة', 'AR')]
        for _ in range(2):
            mend_names.shorten(rows)
            self.assertEqual(['South Horizons', 'South Horizons (Estate)', 'Choi Wan Estate|Choi Wan Estate (I & II)', 'San Francisco'], [r[1] for r in rows])
            self.assertEqual(['', '', '', 'سان فرانسيسكو|سان فرانسيسكو، قرطبة'], [r[2] for r in rows])
        self.assertEqual('سانت جيمس', mend_names.mend(['', 'Holetown', 'هولتاون', '1', '2', 'BB', '04', 'Saint James', '5', 'Z', '3', '0', 'سانت جيمس، بربادوس'])[12])


if __name__ == '__main__':
    unittest.main()
