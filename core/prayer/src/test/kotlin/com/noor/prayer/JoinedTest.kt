package com.noor.prayer

import com.noor.prayer.text.Joined
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class JoinedTest {
    private val nb = "\u00A0"; private val left = "\u200E"; private val right = "\u200F"

    @Test fun aMarkOfTheWordsOwnDirectionBeforeTheWord() {
        assertEquals("آج 5:14$nb${right}صبح پر", Joined.of("آج 5:14${nb}صبح پر"))
        assertEquals("٢٤ মহররম ١٤٤٨$nb${left}হিজরি", Joined.of("٢٤ মহররম ١٤٤٨${nb}হিজরি"))
        assertEquals("٣${left}টি বিষয়", Joined.of("٣টি বিষয়"))
        assertEquals("۱۵$nb${left}মিনিট আগে", Joined.of("۱۵${nb}মিনিট আগে"))
        assertEquals("٥:١٤$nb${left}Uhr", Joined.of("٥:١٤${nb}Uhr"))
        // A sign between them: the day of the month in German.
        assertEquals("٢٤.$nb${left}Rabi’ al-awwal", Joined.of("٢٤.${nb}Rabi’ al-awwal"))
        // Two in one text.
        assertEquals("5$nb${right}د و 6$nb${right}ث", Joined.of("5${nb}د و 6${nb}ث"))
    }

    /** Where both read the same way, or a plain space stands between, the text itself comes back. */
    @Test fun nothingWhereNothingIsWrong() {
        for (t in listOf("", "5", "صبح", "Today at 5:14${nb}AM", "3rd", "٥:١٤${nb}ص", "٢٤ محرم ١٤٤٨ هـ", "24 محرم 1448 هـ", "আজ 5:14${nb}ভোর-এ", "٢٤ মহররম", "৫:১৪${nb}ভোর", "25°", "−1:10:34", "${nb}صبح", "٢٤. Rabi’", "٢٤ - محرم", "التاريخ: 24", "٢٥°", "الفجر${nb}5:14"))
            assertSame(t, Joined.of(t), t)
    }

    /** What has its mark gets no second one. */
    @Test fun onceIsEnough() {
        for (t in listOf("آج 5:14${nb}صبح پر", "٣টি বিষয়")) assertEquals(Joined.of(t), Joined.of(Joined.of(t)))
    }
}
