package com.noor.app.ui.watch

import com.noor.app.ui.watch.studio.OUTLINE_GAP
import com.noor.app.ui.watch.studio.hasDigitalTime
import com.noor.app.ui.watch.studio.makingRoomForDigitalTime
import com.noor.app.ui.watch.studio.makingRoomAtEdge
import com.noor.app.ui.watch.studio.roomForNumbers
import com.noor.app.ui.watch.studio.outlineBase
import com.noor.app.ui.watch.studio.outlineBoxes
import com.noor.app.ui.watch.studio.withHands
import com.noor.app.ui.watch.studio.withMarks
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Hands
import com.noor.prayer.face.Marks
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.33's review round, Minhad Studio (plain JVM, no screen):
 * - the places' outlines on the watch never overlap and keep room round what they hold (the review: "the outlines of
 *   the date, Hijri date and time slots overlap each other, and the Hijri text touches its outline");
 * - hands and a time in numbers are alternatives: choosing one takes the other off (the review: Classic hands over
 *   "3:03" on Horizon), and nothing else about the face changes.
 */
class StudioOutlineTest {
    private val designs: List<FaceDesign> = FaceTemplates.all + listOf(
        FaceTemplates.DIAL, FaceTemplates.SUN, FaceTemplates.KUFI, FaceTemplates.DAY,
        // An empty face (every free place shown), a wide time with free sides, an extra-large time, the timetable tall.
        FaceDesign(),
        FaceDesign(slots = mapOf(Slot.CENTER to Placement(Element.TIME, ElementSize.XL))),
        FaceTemplates.HORIZON.with(Slot.LEFT, Placement(Element.BATTERY)).with(Slot.RIGHT, Placement(Element.QIBLA)),
    )

    @Test fun outlinesNeverOverlapAndKeepRoom() {
        val problems = mutableListOf<String>()
        for (d in designs) {
            val boxes = outlineBoxes(d)
            val list = boxes.entries.toList()
            for (i in list.indices) for (j in i + 1 until list.size) {
                val (sa, a) = list[i]; val (sb, b) = list[j]
                val gapX = maxOf(b.left - a.right, a.left - b.right)
                val gapY = maxOf(b.top - a.bottom, a.top - b.bottom)
                if (maxOf(gapX, gapY) < OUTLINE_GAP - 1e-4f) problems += "${d.id} $sa and $sb are ${maxOf(gapX, gapY)} apart (at least $OUTLINE_GAP)"
            }
            for ((s, b) in boxes) {
                val e = outlineBase(s, d, boxes.keys)
                // Room at the sides of what it holds (a narrow middle between two side places shares the space between
                // them: never more than a sliver inside what it holds), and most of its height kept.
                val sided = s == Slot.CENTER && (Slot.LEFT in boxes || Slot.RIGHT in boxes)
                val room = if (sided) -0.03f else 0.03f
                if (!s.small && (b.left > e.left - room || b.right < e.right + room)) problems += "${d.id} $s: no room at the sides ($b round $e)"
                if (b.hh < e.hh * 0.8f) problems += "${d.id} $s: squeezed to ${b.hh} of ${e.hh}"
            }
        }
        // A free face: seven places, seven outlines, none across another (the middle narrow between the sides).
        val empty = outlineBoxes(FaceDesign())
        assertEquals(Slot.entries.toSet(), empty.keys)
        assertTrue("the free middle runs across the sides: ${empty[Slot.CENTER]}", empty.getValue(Slot.CENTER).hw < 0.35f)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** 0.37: "Minhad" at the left of Horizon stood past its ring's right edge and not in its middle: the ring was moved, not the word. */
    @Test fun aSidePlacesRingIsRoundItsMiddleAndHoldsIt() {
        val problems = mutableListOf<String>()
        val horizon = FaceTemplates.HORIZON
        val sides = listOf(horizon.with(Slot.LEFT, Placement(Element.LABEL)), horizon.with(Slot.RIGHT, Placement(Element.WEEKDAY)),
            horizon.with(Slot.LEFT, Placement(Element.LABEL)).with(Slot.RIGHT, Placement(Element.LABEL)).with(Slot.BOTTOM, null))
        for (d in designs + sides) for ((s, b) in outlineBoxes(d)) if (s.small) {
            val place = FaceGeometry.box(s, d)
            if (kotlin.math.abs(b.cx - place.cx) > 1e-4f || kotlin.math.abs(b.cy - place.cy) > 1e-4f) problems += "${d.id} $s: the ring's middle is ${b.cx}, ${b.cy}, the place's ${place.cx}, ${place.cy}"
            // (The words beside the middle are at most 0.36 wide, a dial's ring as high.)
            if (b.hw < 0.18f || b.hh < 0.18f - 1e-4f) problems += "${d.id} $s: the ring, ${b.hw} by ${b.hh}, does not hold what the place shows"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun handsAndATimeInNumbersAreAlternatives() {
        // Hands on Horizon: the time in numbers comes off; the rest of the face stays.
        val h = FaceTemplates.HORIZON
        assertTrue(h.hasDigitalTime)
        val analogue = h.withHands(Hands.CLASSIC)
        assertEquals(Hands.CLASSIC, analogue.hands)
        assertFalse(analogue.hasDigitalTime)
        for (s in Slot.entries) if (h.at(s)?.element != Element.TIME) assertEquals("$s kept", h.at(s), analogue.at(s))
        assertEquals(h.theme, analogue.theme); assertEquals(h.edge, analogue.edge); assertEquals(h.ambient, analogue.ambient)
        // "None" takes nothing off.
        assertEquals(h, h.withHands(Hands.NONE))
        // Hour numbers need the edge: on Horizon (a date at the Top, a countdown at the Bottom) they are not offered.
        assertFalse(h.roomForNumbers); assertEquals(h, h.withMarks(Marks.NUMERALS))
        for (m in listOf(Marks.NONE, Marks.DOTS, Marks.MINUTES)) assertEquals(h.copy(marks = m), h.withMarks(m))
        // With the edge free, numbers on a digital face bring hands, the digits come off, and what is just above and
        // below the middle is set small (as on Classic), so 10 and 2, 4 and 8 stay clear of it.
        val free = h.with(Slot.UPPER, null).with(Slot.LOWER, null)
        assertTrue(free.roomForNumbers)
        free.withMarks(Marks.NUMERALS).let {
            assertEquals(Marks.NUMERALS, it.marks); assertEquals(Hands.CLASSIC, it.hands); assertFalse(it.hasDigitalTime)
            assertEquals(ElementSize.S, it.at(Slot.TOP)!!.size); assertEquals(ElementSize.S, it.at(Slot.BOTTOM)!!.size)
            assertEquals(free.at(Slot.TOP)!!.element, it.at(Slot.TOP)!!.element)
        }
        // Something put at the Top or Bottom while numbers stand round the edge: they become lines.
        assertEquals(Marks.MINUTES, FaceTemplates.CLASSIC.makingRoomAtEdge(Slot.UPPER).marks)
        assertEquals(FaceTemplates.CLASSIC, FaceTemplates.CLASSIC.makingRoomAtEdge(Slot.LEFT))
        // Every preset with numbers has their room.
        for (d in FaceTemplates.all + FaceTemplates.retired) if (d.marks.numbers) assertTrue(d.id, d.roomForNumbers)
        // On an analogue face numbers are numbers, and the hands stay as they are.
        val classic = FaceTemplates.CLASSIC
        assertEquals(classic.copy(marks = Marks.DOTS), classic.withMarks(Marks.DOTS))
        assertEquals(classic.copy(hands = Hands.SLIM), classic.withHands(Hands.SLIM))
        // The time in numbers put on Classic: the hands give way, and hour numbers become lines.
        classic.makingRoomForDigitalTime().let { assertEquals(Hands.NONE, it.hands); assertEquals(Marks.MINUTES, it.marks); assertEquals(classic.slots, it.slots) }
        // A face without hands or numbers is left as it is.
        assertEquals(h, h.makingRoomForDigitalTime())
    }
}
