package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.calendar.IslamicCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs

/**
 * (26 December 2026) The line of the month's Islamic days, under the calendar: a day whose capsule the row's end would cut
 * shows its sign whole (at the other end its "i"), then goes softly, before its name, and nothing of it is left after that.
 * It was cut through its sign, with a thin line standing where it ended.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class MonthDaysLineEndsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun itEndsSoftly() {
        val today = LocalDate.of(2026, 12, 25)
        var case by mutableStateOf(Triple(ThemeMode.DARK, false, IslamicCalendar.gregorian(1448, 12, 9)!!))
        rule.setContent {
            key(case) {
                NoorTheme(case.first) {
                    CompositionLocalProvider(LocalLayoutDirection provides if (case.second) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) {
                            CalendarPicker(case.third, today, 0, Formatter(case.second, Numerals.WESTERN, TimeFormat.H12), {}, Modifier.padding(12.dp), startHijri = true)
                        }
                    }
                }
            }
        }
        val px = rule.density.density; val wrong = mutableListOf<String>(); var cutAtEnd = 0; var cutAtStart = 0
        for (theme in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) for (rtl in listOf(false, true)) for ((m, d) in listOf(12 to 1, 12 to 9, 12 to 10, 12 to 12, 9 to 1, 9 to 27, 1 to 10, 7 to 14)) {
            val day = IslamicCalendar.gregorian(if (m == 1) 1449 else 1448, m, d)!!
            case = Triple(theme, rtl, day)
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            val root = rule.activity.window.decorView
            val shot = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            val ground = (if (theme == ThemeMode.DARK) NightColors else DayColors).surface.toArgb()
            val row = rule.onNode(hasTestTag("month_days"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            /** How much stands in a column of the row, against its ground. */
            fun ink(x: Int) = (row.top.toInt() + 2 until row.bottom.toInt() - 2).maxOf { y -> shot.getPixel(x.coerceIn(0, shot.width - 1), y).let { p -> listOf(0, 8, 16).maxOf { abs((p shr it and 255) - (ground shr it and 255)) } } }
            for (n in rule.onAllNodes(hasTestTag("day_capsule"), useUnmergedTree = true).fetchSemanticsNodes()) {
                val left = n.positionInRoot.x; val right = left + n.size.width
                val overRight = right > row.right + 1; val overLeft = left < row.left - 1
                if (overRight == overLeft || right <= row.left || left >= row.right) continue
                // From its end that is in the row, outwards.
                val from = if (overRight) left else right; val step = if (overRight) 1 else -1; val room = if (overRight) row.right - left else right - row.left
                val atItsStart = overRight != rtl
                if (atItsStart) cutAtEnd++ else cutAtStart++
                val at = "$theme ${if (rtl) "rtl" else "ltr"} $d/$m, a day cut ${if (atItsStart) "after its sign" else "before its i"}"
                val clear = (if (atItsStart) 32 else 26) * px
                if (room > clear + 20 * px) {
                    val whole = (4 * px).toInt(); val fill = ink((from + step * whole).toInt())
                    for (i in whole..clear.toInt()) if (ink((from + step * i).toInt()) < fill - 4) { wrong += "$at: not whole at ${i / px} dp"; break }
                    val gone = (((clear + 16 * px).toInt())..(room.toInt() - 1)).firstOrNull { ink((from + step * it).toInt()) > 1 }
                    if (gone != null) wrong += "$at: something is left at ${gone / px} dp (${ink((from + step * gone).toInt())})"
                }
                val inks = (0 until room.toInt() - 1).map { ink((from + step * it).toInt()) }
                // (The thin line: the last column that is seen at all stood far brighter than the ones before it. A narrow remainder
                // goes from its sign's full colour to nothing over all of its width: its last two columns may show that slope.)
                val last = inks.indexOfLast { it > 1 }
                val slope = if (room > clear + 20 * px) 0f else 5f * inks.max() / room
                if (last >= 0 && inks[last] > 5 + slope) wrong += "$at: it ends hard, or in a line, at ${last / px} dp of ${room / px} (${inks[last]})"
            }
        }
        assertTrue("days cut at the row's end $cutAtEnd, at its start $cutAtStart", cutAtEnd >= 4 && cutAtStart >= 4)
        assertEquals("", wrong.joinToString("\n"))
    }
}
